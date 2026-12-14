package com.teledrive.app.telegram

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.teledrive.app.storage.DeviceStorageManager
import com.teledrive.app.storage.TransferManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import org.drinkless.tdlib.Client
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.coroutines.resume

sealed class TelegramAuthState {
    object Initial : TelegramAuthState()
    object Initializing : TelegramAuthState()
    object EnterPhoneNumber : TelegramAuthState()
    data class EnterCode(val isEmail: Boolean = false) : TelegramAuthState()
    object EnterPassword : TelegramAuthState()
    data class Authenticated(val user: TdApi.User?, val fallbackPhone: String = "") : TelegramAuthState()
    data class Error(val message: String) : TelegramAuthState()
}

class TelegramManager(private val context: Context) : Client.ResultHandler {

    companion object {
        private const val TAG = "TeleDrive-TDLib"
        // Injected at build time (local.properties or CI secrets) - never committed to git.
        val API_ID = com.teledrive.app.BuildConfig.TELEGRAM_API_ID
        val API_HASH = com.teledrive.app.BuildConfig.TELEGRAM_API_HASH
        // Telegram's own per-file limits: 2 GB for free accounts, 4 GB with Premium.
        const val FREE_TIER_UPLOAD_LIMIT_BYTES = 2_000_000_000L
        const val PREMIUM_UPLOAD_LIMIT_BYTES = 4_000_000_000L
        private const val UPLOAD_LIMIT_SAFETY_MARGIN_BYTES = 10_000_000L

        @Volatile
        private var instance: TelegramManager? = null

        fun getInstance(context: Context): TelegramManager {
            return instance ?: synchronized(this) {
                instance ?: TelegramManager(context.applicationContext).also {
                    instance = it
                }
            }
        }

        init {
            try {
                System.loadLibrary("tdjni")
                Log.d(TAG, "TDLib JNI loaded successfully")
            } catch (e: UnsatisfiedLinkError) {
                Log.e(TAG, "Failed to load tdjni: ${e.message}")
            }
        }
    }

    private val prefs = context.getSharedPreferences("teledrive_secure_prefs", Context.MODE_PRIVATE)
    private var client: Client? = null
    private var myUserId: Long = prefs.getLong("my_user_id", 0L)
    @Volatile
    private var currentRawAuthStateConstructor: Int = 0

    private val _authState = MutableStateFlow<TelegramAuthState>(TelegramAuthState.Initial)
    val authState: StateFlow<TelegramAuthState> = _authState.asStateFlow()

    private val _vaultStatusMessage = MutableStateFlow<String?>(null)
    val vaultStatusMessage: StateFlow<String?> = _vaultStatusMessage.asStateFlow()

    fun consumeVaultStatusMessage() {
        _vaultStatusMessage.value = null
    }

    private val _savedMessagesChatId = MutableStateFlow<Long?>(null)
    val savedMessagesChatId: StateFlow<Long?> = _savedMessagesChatId.asStateFlow()

    private val uploadProgressListeners = ConcurrentHashMap<String, (Float) -> Unit>()
    private val downloadProgressListeners = ConcurrentHashMap<Int, (Float) -> Unit>()
    private val downloadCompletionListeners = ConcurrentHashMap<Int, (Boolean, String?) -> Unit>()
    private val poolRoundRobinIndex = java.util.concurrent.atomic.AtomicInteger(0)

    /**
     * #6 Multi-Channel / Bot Pool Load Balancing (Round-Robin across extra channel IDs)
     */
    fun getBalancedChannelPoolCsv(): String =
        prefs.getString("balanced_channel_pool_csv", "") ?: ""

    fun setBalancedChannelPoolCsv(csv: String) {
        prefs.edit().putString("balanced_channel_pool_csv", csv.trim()).apply()
    }

    fun pickLoadBalancedChatId(defaultChatId: Long): Long {
        val extras = getBalancedChannelPoolCsv()
            .split(',', ';', ' ', '\n')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it != 0L }
        if (extras.isEmpty()) return defaultChatId
        val pool = (listOf(defaultChatId) + extras).distinct()
        val idx = (poolRoundRobinIndex.getAndIncrement() and Int.MAX_VALUE) % pool.size
        return pool[idx]
    }

    /**
     * #2 Real Cloud Message Delete (revokes message in Telegram Vault by fileName)
     */
    fun deleteCloudMessageByName(fileName: String, onComplete: (Boolean) -> Unit = {}) {
        val currentClient = client ?: run { onComplete(false); return }
        val vaultId = prefs.getLong("teledrive_master_vault_id", 0L).takeIf { it != 0L }
            ?: (_savedMessagesChatId.value ?: myUserId)
        if (vaultId == 0L) {
            onComplete(false)
            return
        }
        val cleanName = fileName.substringAfterLast('/').trim()
        val searchReq = TdApi.SearchChatMessages().apply {
            chatId = vaultId
            query = cleanName
            fromMessageId = 0L
            offset = 0
            limit = 20
        }
        currentClient.send(searchReq) { res ->
            val msgs = (res as? TdApi.FoundChatMessages)?.messages ?: emptyArray()
            val matchIds = msgs.filter { m ->
                val docName = (m.content as? TdApi.MessageDocument)?.document?.fileName ?: ""
                docName.contains(cleanName, ignoreCase = true)
            }.map { it.id }.toLongArray()
            if (matchIds.isEmpty()) {
                onComplete(false)
            } else {
                currentClient.send(TdApi.DeleteMessages(vaultId, matchIds, true)) { delRes ->
                    onComplete(delRes !is TdApi.Error)
                }
            }
        }
    }

    fun initialize() {
        if (client != null) {
            // Already initialized; if in Initial/Initializing state, resolve to EnterPhoneNumber or Authenticated
            if (_authState.value is TelegramAuthState.Initial || _authState.value is TelegramAuthState.Initializing) {
                if (currentRawAuthStateConstructor == TdApi.AuthorizationStateReady.CONSTRUCTOR || myUserId != 0L) {
                    reconnectSession()
                } else {
                    _authState.value = TelegramAuthState.EnterPhoneNumber
                }
            }
            return
        }

        _authState.value = TelegramAuthState.Initializing

        try {
            Client.execute(TdApi.SetLogVerbosityLevel(1))
            client = Client.create(this, null, null)
            Log.d(TAG, "TDLib Client created successfully")
            // Proactively dispatch parameters immediately
            sendTdlibParameters()
        } catch (e: Exception) {
            Log.e(TAG, "Error initializing TDLib client", e)
            _authState.value = TelegramAuthState.Error("Failed to start TDLib: ${e.message}")
        }

        // Automatic safety fallback: Ensure UI is NEVER locked on Initializing for more than 1 second
        CoroutineScope(Dispatchers.Main).launch {
            delay(1000)
            if (_authState.value is TelegramAuthState.Initializing) {
                if (currentRawAuthStateConstructor == TdApi.AuthorizationStateReady.CONSTRUCTOR || myUserId != 0L) {
                    reconnectSession()
                } else {
                    _authState.value = TelegramAuthState.EnterPhoneNumber
                }
            }
        }
    }

    override fun onResult(obj: TdApi.Object?) {
        if (obj == null) return

        when (obj.constructor) {
            TdApi.UpdateAuthorizationState.CONSTRUCTOR -> {
                val update = obj as TdApi.UpdateAuthorizationState
                handleAuthState(update.authorizationState)
            }
            TdApi.UpdateUser.CONSTRUCTOR -> {
                val updateUser = obj as TdApi.UpdateUser
                if (myUserId != 0L && updateUser.user.id == myUserId) {
                    val current = _authState.value
                    val fallback = prefs.getString("my_phone", "") ?: ""
                    if (current is TelegramAuthState.Authenticated) {
                        _authState.value = TelegramAuthState.Authenticated(updateUser.user, fallback)
                    }
                }
            }
            TdApi.UpdateFile.CONSTRUCTOR -> {
                val updateFile = obj as TdApi.UpdateFile
                val file = updateFile.file
                val path = file.local?.path
                if (!path.isNullOrBlank() && file.remote != null && file.expectedSize > 0 &&
                    (file.remote.isUploadingActive || file.remote.uploadedSize > 0)
                ) {
                    val progress = (file.remote.uploadedSize.toFloat() / file.expectedSize.toFloat()).coerceIn(0.01f, 0.99f)
                    uploadProgressListeners[path]?.invoke(progress)
                }
                if (file.local != null) {
                    if (file.local.isDownloadingCompleted && !file.local.path.isNullOrBlank()) {
                        downloadProgressListeners.remove(file.id)?.invoke(1.0f)
                        downloadCompletionListeners.remove(file.id)?.invoke(true, file.local.path)
                    } else if (file.local.isDownloadingActive && file.expectedSize > 0) {
                        val dlProgress = (file.local.downloadedSize.toFloat() / file.expectedSize.toFloat()).coerceIn(0.01f, 0.99f)
                        downloadProgressListeners[file.id]?.invoke(dlProgress)
                    }
                }
            }
        }
    }

    private fun sendTdlibParameters(onApplied: (() -> Unit)? = null) {
        val dbDir = File(context.filesDir, "tdlib").apply { mkdirs() }
        val filesDir = File(context.filesDir, "tdlib_files").apply { mkdirs() }

        val params = TdApi.SetTdlibParameters().apply {
            useTestDc = false
            databaseDirectory = dbDir.absolutePath
            filesDirectory = filesDir.absolutePath
            databaseEncryptionKey = ByteArray(0)
            useFileDatabase = true
            useChatInfoDatabase = true
            useMessageDatabase = true
            useSecretChats = false
            apiId = API_ID
            apiHash = API_HASH
            systemLanguageCode = "en"
            deviceModel = "Android"
            systemVersion = "Android"
            applicationVersion = "1.0"
        }
        client?.send(params) { obj ->
            if (obj is TdApi.Error) {
                val msg = obj.message ?: ""
                Log.e(TAG, "SetTdlibParameters error: $msg")
                if (msg.contains("encryption key", ignoreCase = true) ||
                    msg.contains("database", ignoreCase = true) ||
                    msg.contains("corrupt", ignoreCase = true)) {
                    Log.w(TAG, "Database encryption key or corruption detected. Wiping directory and retrying...")
                    try {
                        dbDir.deleteRecursively()
                        filesDir.deleteRecursively()
                        dbDir.mkdirs()
                        filesDir.mkdirs()
                        client?.send(params) { retryObj ->
                            if (retryObj is TdApi.Error) {
                                _authState.value = TelegramAuthState.Error("Database error: ${retryObj.message}")
                            } else {
                                Log.d(TAG, "SetTdlibParameters applied successfully after db wipe")
                                if (_authState.value is TelegramAuthState.Initializing || _authState.value is TelegramAuthState.Initial) {
                                    _authState.value = TelegramAuthState.EnterPhoneNumber
                                }
                                onApplied?.invoke()
                            }
                        }
                    } catch (e: Exception) {
                        _authState.value = TelegramAuthState.Error("Failed to reset database: ${e.message}")
                    }
                } else {
                    _authState.value = TelegramAuthState.Error("Parameters error: $msg")
                }
            } else {
                Log.d(TAG, "SetTdlibParameters applied successfully")
                if (_authState.value is TelegramAuthState.Initializing || _authState.value is TelegramAuthState.Initial) {
                    _authState.value = TelegramAuthState.EnterPhoneNumber
                }
                onApplied?.invoke()
            }
        }
    }

    private fun handleAuthState(state: TdApi.AuthorizationState) {
        currentRawAuthStateConstructor = state.constructor
        Log.d(TAG, "handleAuthState: constructor=${state.constructor} class=${state.javaClass.simpleName}")

        when (state.constructor) {
            TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib State: AuthorizationStateWaitTdlibParameters -> sending parameters")
                sendTdlibParameters()
            }
            TdApi.AuthorizationStateWaitPhoneNumber.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib State: AuthorizationStateWaitPhoneNumber")
                _authState.value = TelegramAuthState.EnterPhoneNumber
            }
            TdApi.AuthorizationStateWaitCode.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib State: AuthorizationStateWaitCode")
                _authState.value = TelegramAuthState.EnterCode()
            }
            TdApi.AuthorizationStateWaitPassword.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib State: AuthorizationStateWaitPassword")
                _authState.value = TelegramAuthState.EnterPassword
            }
            TdApi.AuthorizationStateReady.CONSTRUCTOR -> {
                Log.d(TAG, "TDLib State: AuthorizationStateReady")
                client?.send(TdApi.GetMe()) { userObj ->
                    if (userObj is TdApi.User) {
                        myUserId = userObj.id
                        val phone = if (!userObj.phoneNumber.isNullOrBlank()) {
                            userObj.phoneNumber
                        } else {
                            prefs.getString("last_input_phone", "") ?: ""
                        }
                        val name = listOfNotNull(userObj.firstName, userObj.lastName).joinToString(" ")

                        prefs.edit()
                            .putLong("my_user_id", userObj.id)
                            .putString("my_phone", phone)
                            .putString("my_name", name)
                            .putBoolean("is_premium_account", userObj.isPremium)
                            .apply()

                        _authState.value = TelegramAuthState.Authenticated(userObj, phone)
                        provisionCloudVault()
                    } else {
                        val savedPhone = prefs.getString("my_phone", "") ?: ""
                        _authState.value = TelegramAuthState.Authenticated(null, savedPhone)
                        provisionCloudVault()
                    }
                }
                loadSavedMessages()
            }
            TdApi.AuthorizationStateLoggingOut.CONSTRUCTOR -> {
                _authState.value = TelegramAuthState.Initial
            }
            TdApi.AuthorizationStateClosed.CONSTRUCTOR -> {
                client = null
                currentRawAuthStateConstructor = 0
                _authState.value = TelegramAuthState.Initial
            }
        }
    }

    fun submitPhoneNumber(phoneNumber: String) {
        var cleanPhone = phoneNumber.trim().replace(" ", "").replace("-", "")
        if (!cleanPhone.startsWith("+")) {
            cleanPhone = "+$cleanPhone"
        }
        prefs.edit().putString("last_input_phone", cleanPhone).apply()

        if (client == null) {
            initialize()
        }

        fun doSendPhone() {
            client?.send(TdApi.SetAuthenticationPhoneNumber(cleanPhone, null)) { obj ->
                if (obj is TdApi.Error) {
                    val msg = obj.message ?: ""
                    Log.e(TAG, "SetAuthenticationPhoneNumber error: $msg")
                    if (msg.contains("setTdlibParameters", ignoreCase = true) || msg.contains("Initialization parameters", ignoreCase = true)) {
                        Log.w(TAG, "Parameters needed, calling sendTdlibParameters...")
                        sendTdlibParameters {
                            client?.send(TdApi.SetAuthenticationPhoneNumber(cleanPhone, null)) { retryObj ->
                                if (retryObj is TdApi.Error) {
                                    val rMsg = retryObj.message ?: ""
                                    _authState.value = TelegramAuthState.Error(mapErrorMessage(rMsg))
                                } else {
                                    _authState.value = TelegramAuthState.EnterCode()
                                }
                            }
                        }
                    } else {
                        _authState.value = TelegramAuthState.Error(mapErrorMessage(msg))
                    }
                } else {
                    Log.d(TAG, "SetAuthenticationPhoneNumber succeeded, waiting for code")
                    _authState.value = TelegramAuthState.EnterCode()
                }
            }
        }

        if (currentRawAuthStateConstructor == TdApi.AuthorizationStateWaitTdlibParameters.CONSTRUCTOR) {
            sendTdlibParameters {
                doSendPhone()
            }
        } else {
            doSendPhone()
        }
    }

    fun submitCode(code: String) {
        val cleanCode = code.trim().replace(" ", "")
        client?.send(TdApi.CheckAuthenticationCode(cleanCode)) { obj ->
            if (obj is TdApi.Error) {
                val msg = obj.message ?: ""
                Log.e(TAG, "CheckAuthenticationCode error: $msg")
                _authState.value = TelegramAuthState.Error(mapErrorMessage(msg))
            } else {
                Log.d(TAG, "CheckAuthenticationCode succeeded")
            }
        }
    }

    fun submitPassword(password: String) {
        client?.send(TdApi.CheckAuthenticationPassword(password)) { obj ->
            if (obj is TdApi.Error) {
                val msg = obj.message ?: ""
                Log.e(TAG, "CheckAuthenticationPassword error: $msg")
                _authState.value = TelegramAuthState.Error(mapErrorMessage(msg))
            }
        }
    }

    fun cancelLoginAndReturnToPhone() {
        _authState.value = TelegramAuthState.EnterPhoneNumber
    }

    private fun mapErrorMessage(raw: String): String {
        return when {
            raw.contains("PHONE_NUMBER_INVALID", ignoreCase = true) -> "ফোন নম্বরটি সঠিক নয়। দেশের কোড সহ লিখুন (যেমন +88017...)"
            raw.contains("FLOOD_WAIT", ignoreCase = true) -> "অতিরিক্ত অনুরোধের কারণে সাময়িক বিরতি প্রয়োজন। কিছুক্ষণ পর চেষ্টা করুন।"
            raw.contains("PHONE_NUMBER_UNREGISTERED", ignoreCase = true) -> "এই নম্বরে কোনো টেলিগ্রাম অ্যাকাউন্ট পাওয়া যায়নি।"
            raw.contains("PHONE_CODE_INVALID", ignoreCase = true) || raw.contains("CODE_INVALID", ignoreCase = true) -> "ভেরিফিকেশন কোডটি সঠিক নয়। পুনরায় লিখুন।"
            raw.contains("PHONE_CODE_EXPIRED", ignoreCase = true) || raw.contains("CODE_EXPIRED", ignoreCase = true) -> "কোডের মেয়াদ শেষ হয়ে গেছে। পুনরায় কোড পাঠান।"
            raw.contains("PASSWORD_HASH_INVALID", ignoreCase = true) -> "টু-স্টেপ ভেরিফিকেশন (2FA) পাসওয়ার্ড সঠিক নয়।"
            raw.contains("CONNECTION", ignoreCase = true) || raw.contains("NETWORK", ignoreCase = true) -> "টেলিগ্রাম নেটওয়ার্কে সংযোগ করা যাচ্ছে না। ইন্টারনেট চেক করুন।"
            else -> raw
        }
    }

    /**
     * Complete wipe of local TDLib SQLite database and clean reconnect
     */
    fun resetAndCleanDatabase() {
        try {
            client?.send(TdApi.Close()) {}
            client = null
            currentRawAuthStateConstructor = 0
            
            val dbDir = File(context.filesDir, "tdlib")
            if (dbDir.exists()) dbDir.deleteRecursively()
            val filesDir = File(context.filesDir, "tdlib_files")
            if (filesDir.exists()) filesDir.deleteRecursively()
            
            _authState.value = TelegramAuthState.EnterPhoneNumber
            initialize()
        } catch (e: Exception) {
            Log.e(TAG, "resetAndCleanDatabase failed", e)
            _authState.value = TelegramAuthState.EnterPhoneNumber
        }
    }

    /**
     * Resets TDLib state and restarts connection from scratch
     */
    fun resetAndReconnect() {
        resetAndCleanDatabase()
    }

    /**
     * Auto-reconnect Telegram session safely only when already authenticated
     */
    fun reconnectSession() {
        try {
            if (client == null) {
                initialize()
                return
            }
            if (currentRawAuthStateConstructor == TdApi.AuthorizationStateReady.CONSTRUCTOR || myUserId != 0L) {
                client?.send(TdApi.GetMe()) { obj ->
                    if (obj is TdApi.User) {
                        myUserId = obj.id
                        prefs.edit().putBoolean("is_premium_account", obj.isPremium).apply()
                        val fallback = prefs.getString("my_phone", "") ?: ""
                        _authState.value = TelegramAuthState.Authenticated(obj, fallback)
                    } else if (obj is TdApi.Error) {
                        Log.w(TAG, "GetMe error during reconnect: ${obj.message}")
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Reconnection failed: ${e.message}")
        }
    }

    fun logOut() {
        myUserId = 0L
        prefs.edit()
            .remove("my_user_id")
            .remove("my_phone")
            .remove("my_name")
            .remove("last_input_phone")
            .remove("teledrive_master_vault_id")
            .remove("saved_messages_chat_id")
            .apply()

        client?.send(TdApi.LogOut()) {
            _authState.value = TelegramAuthState.EnterPhoneNumber
        }
    }

    fun loadSavedMessages(onReady: ((Long) -> Unit)? = null) {
        val currentId = _savedMessagesChatId.value ?: prefs.getLong("saved_messages_chat_id", 0L)
        if (currentId != 0L) {
            _savedMessagesChatId.value = currentId
            onReady?.invoke(currentId)
            return
        }

        val myId = if (myUserId != 0L) myUserId else prefs.getLong("my_user_id", 0L)
        if (myId != 0L) {
            client?.send(TdApi.CreatePrivateChat(myId, true)) { chatObj ->
                val finalId = if (chatObj is TdApi.Chat) chatObj.id else myId
                prefs.edit().putLong("saved_messages_chat_id", finalId).apply()
                _savedMessagesChatId.value = finalId
                onReady?.invoke(finalId)
            }
        } else {
            client?.send(TdApi.GetMe()) { obj ->
                if (obj is TdApi.User) {
                    myUserId = obj.id
                    prefs.edit().putLong("my_user_id", obj.id).putBoolean("is_premium_account", obj.isPremium).apply()
                    client?.send(TdApi.CreatePrivateChat(obj.id, true)) { chatObj ->
                        val finalId = if (chatObj is TdApi.Chat) chatObj.id else obj.id
                        prefs.edit().putLong("saved_messages_chat_id", finalId).apply()
                        _savedMessagesChatId.value = finalId
                        onReady?.invoke(finalId)
                    }
                } else {
                    onReady?.invoke(0L)
                }
            }
        }
    }

    fun categorizeFolder(folderName: String): String {
        val trimmed = folderName.trim()
        if (trimmed.contains("/")) {
            return trimmed.ifBlank { "General" }
        }
        val lower = trimmed.lowercase()
        return when {
            lower.contains("camera") || lower.contains("dcim") -> "Camera"
            lower.contains("screenshot") -> "Screenshots"
            lower.contains("whatsapp") -> "WhatsApp"
            lower.contains("telegram") -> "Telegram"
            lower.contains("download") -> "Downloads"
            lower.contains("document") || lower.contains("doc") -> "Documents"
            lower.contains("video") -> "Videos"
            lower.contains("music") || lower.contains("audio") -> "Audio"
            else -> trimmed.ifBlank { "General" }
        }
    }

    fun provisionCloudVault(onReady: ((Long) -> Unit)? = null) {
        if (_authState.value !is TelegramAuthState.Authenticated && myUserId == 0L) {
            Log.d(TAG, "provisionCloudVault: skipped because user is not authenticated yet")
            onReady?.invoke(0L)
            return
        }
        val savedVaultId = prefs.getLong("teledrive_master_vault_id", 0L)
        if (savedVaultId != 0L) {
            if (client == null) {
                initialize()
            }
            client?.send(TdApi.GetChat(savedVaultId)) { chatObj ->
                if (chatObj is TdApi.Chat) {
                    Log.d(TAG, "Verified existing TeleDrive master vault: ${chatObj.id}")
                    addChannelToTeleDriveFolder(chatObj.id)
                    onReady?.invoke(chatObj.id)
                } else {
                    Log.w(TAG, "Saved vault ID $savedVaultId was invalid. Re-creating...")
                    prefs.edit().remove("teledrive_master_vault_id").apply()
                    createMasterVaultChannel(onReady)
                }
            }
            return
        }
        createMasterVaultChannel(onReady)
    }

    private fun createMasterVaultChannel(onReady: ((Long) -> Unit)?) {
        val req = TdApi.CreateNewSupergroupChat(
            "TeleDrive • Cloud Vault",
            true, // isChannel = true
            false,
            "Official TeleDrive Cloud Storage Vault. Unlimited lifetime encrypted storage.",
            null,
            0,
            false
        )

        client?.send(req) { result ->
            if (result is TdApi.Chat) {
                val vaultId = result.id
                prefs.edit().putLong("teledrive_master_vault_id", vaultId).apply()
                sendInitialVaultMessage(vaultId)
                addChannelToTeleDriveFolder(vaultId)
                _vaultStatusMessage.value = "☁️ Cloud Vault গ্রুপ তৈরি হয়েছে • সব ব্যাকআপ এখানেই সংরক্ষিত হবে"
                onReady?.invoke(vaultId)
            } else {
                val groupReq = TdApi.CreateNewSupergroupChat(
                    "TeleDrive • Cloud Vault",
                    false, // isChannel = false
                    false,
                    "Official TeleDrive Cloud Storage Vault",
                    null,
                    0,
                    false
                )
                client?.send(groupReq) { groupResult ->
                    if (groupResult is TdApi.Chat) {
                        val vaultId = groupResult.id
                        prefs.edit().putLong("teledrive_master_vault_id", vaultId).apply()
                        sendInitialVaultMessage(vaultId)
                        addChannelToTeleDriveFolder(vaultId)
                        _vaultStatusMessage.value = "☁️ Cloud Vault সুপারগ্রুপ তৈরি হয়েছে • সব ব্যাকআপ এখানেই সংরক্ষিত হবে"
                        onReady?.invoke(vaultId)
                    } else {
                        loadSavedMessages { savedId ->
                            if (savedId != 0L) {
                                sendInitialVaultMessage(savedId)
                                addChannelToTeleDriveFolder(savedId)
                                _vaultStatusMessage.value = "☁️ Vault গ্রুপ তৈরি করা যায়নি • ব্যাকআপ Saved Messages-এ চলবে"
                            }
                            onReady?.invoke(savedId)
                        }
                    }
                }
            }
        }
    }

    private fun sendInitialVaultMessage(chatId: Long) {
        val welcomeText = "☁️ TeleDrive Cloud Vault সক্রিয় হয়েছে!\n\nআপনার সমস্ত ফটো, ভিডিও এবং ডকুমেন্টস এখানে নিরাপদে সংরক্ষিত থাকবে।\n∞ আনলিমিটেড ক্লাউড স্টোরেজ।"
        val inputMsg = TdApi.InputMessageText().apply {
            this.text = TdApi.FormattedText(welcomeText, emptyArray())
        }
        val sendMessage = TdApi.SendMessage().apply {
            this.chatId = chatId
            this.inputMessageContent = inputMsg
        }
        client?.send(sendMessage) { res ->
            Log.d(TAG, "Initial vault welcome message sent: $res")
        }
    }

    fun getMasterVaultChatId(onReady: (Long) -> Unit) {
        provisionCloudVault(onReady)
    }

    fun isSeparateVaultsEnabled(): Boolean = prefs.getBoolean("use_separate_vaults", false)

    val masterVaultChatId: Long get() = prefs.getLong("teledrive_master_vault_id", 0L)

    fun setSeparateVaultsEnabled(enabled: Boolean) {
        prefs.edit().putBoolean("use_separate_vaults", enabled).apply()
    }

    fun getOrCreateChannelForFolder(folderName: String, onReady: (Long) -> Unit) {
        if (!isSeparateVaultsEnabled() || client == null) {
            getMasterVaultChatId(onReady)
            return
        }
        val cat = categorizeFolder(folderName)
        val key = "teledrive_vault_cat_${cat.lowercase()}"
        val savedId = prefs.getLong(key, 0L)
        if (savedId != 0L) {
            onReady(savedId)
            return
        }
        val title = "TeleDrive • $cat"
        val req = TdApi.CreateNewSupergroupChat(title, false, false, "TeleDrive $cat Vault", null, 0, false)
        client?.send(req) { res ->
            if (res is TdApi.Chat) {
                prefs.edit().putLong(key, res.id).apply()
                addChannelToTeleDriveFolder(res.id)
                onReady(res.id)
            } else {
                getMasterVaultChatId(onReady)
            }
        }
    }

    private fun addChannelToTeleDriveFolder(newChatId: Long) {
        val savedIds = prefs.getStringSet("teledrive_folder_chats", emptySet())?.mapNotNull { it.toLongOrNull() }?.toMutableList() ?: mutableListOf()
        if (!savedIds.contains(newChatId)) {
            savedIds.add(newChatId)
            prefs.edit().putStringSet("teledrive_folder_chats", savedIds.map { it.toString() }.toSet()).apply()
        }

        val folder = TdApi.ChatFolder().apply {
            name = TdApi.ChatFolderName(TdApi.FormattedText("TeleDrive", emptyArray()), false)
            icon = TdApi.ChatFolderIcon().apply { name = "Folder" }
            includedChatIds = savedIds.toLongArray()
            pinnedChatIds = savedIds.toLongArray()
        }

        client?.send(TdApi.CreateChatFolder().apply { this.folder = folder }) {
            Log.d(TAG, "TeleDrive chat folder synced in Telegram: $it")
        }
    }

    fun resolveFileToCache(pathOrUri: String, fallbackName: String = ""): Pair<File, String>? {
        return try {
            val uploadDir = File(context.cacheDir, "teledrive_upload").apply { mkdirs() }
            if (pathOrUri.startsWith("content://")) {
                val uri = Uri.parse(pathOrUri)
                var displayName = fallbackName.ifBlank { "file_${System.currentTimeMillis()}" }
                try {
                    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                        if (cursor.moveToFirst()) {
                            val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                            if (nameIdx != -1) {
                                val n = cursor.getString(nameIdx)
                                if (!n.isNullOrBlank()) displayName = n
                            }
                        }
                    }
                } catch (e: Exception) { Log.w("TelegramManager", "Ignored exception: ${e.message}", e) }

                val cleanName = displayName.replace(Regex("^up_[0-9]+_"), "")
                val outFile = File(uploadDir, cleanName)
                context.contentResolver.openInputStream(uri)?.use { input ->
                    outFile.outputStream().use { output ->
                        input.copyTo(output)
                    }
                }
                if (outFile.exists() && outFile.length() > 0) Pair(outFile, cleanName) else null
            } else {
                val f = File(pathOrUri)
                if (f.exists() && f.canRead() && f.length() > 0) {
                    val cleanName = f.name.replace(Regex("^up_[0-9]+_"), "")
                    // Zero-copy fast path: read directly from disk instead of duplicating GBs to cache
                    Pair(f, cleanName)
                } else {
                    val uri = Uri.parse(pathOrUri)
                    val rawName = f.name.ifBlank { fallbackName.ifBlank { "file_${System.currentTimeMillis()}" } }
                    val cleanName = rawName.replace(Regex("^up_[0-9]+_"), "")
                    val outFile = File(uploadDir, cleanName)
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        outFile.outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (outFile.exists() && outFile.length() > 0) Pair(outFile, cleanName) else null
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "resolveFileToCache failed for $pathOrUri: ${e.message}")
            null
        }
    }

    fun syncBackedUpFilesFromTelegram(context: Context, onComplete: ((Int) -> Unit)? = null) {
        if (client == null) {
            onComplete?.invoke(0)
            return
        }
        // Uploads may live in the master vault, in per-category vaults (separate vaults mode)
        // or in Saved Messages (upload fallback) - scan all of them.
        val chatIds = LinkedHashSet<Long>()
        prefs.getLong("teledrive_master_vault_id", 0L).takeIf { it != 0L }?.let { chatIds.add(it) }
        prefs.all.forEach { (key, value) ->
            if (key.startsWith("teledrive_vault_cat_") && value is Long && value != 0L) chatIds.add(value)
        }
        getBalancedChannelPoolCsv().split(',', ';', ' ', '\n')
            .mapNotNull { it.trim().toLongOrNull() }
            .filter { it != 0L }
            .forEach { chatIds.add(it) }
        (_savedMessagesChatId.value ?: 0L).takeIf { it != 0L }?.let { chatIds.add(it) }
        if (chatIds.isEmpty()) {
            onComplete?.invoke(0)
            return
        }

        val allUploadedNames = mutableSetOf<String>()
        // name -> (sizeBytes, type) so files that exist only in the vault can still be listed in the gallery
        val allUploadedMeta = mutableMapOf<String, Pair<Long, com.teledrive.app.model.FileType>>()
        fun recordVaultFile(name: String, sizeBytes: Long, type: com.teledrive.app.model.FileType) {
            if (name.isBlank()) return
            allUploadedNames.add(name)
            allUploadedMeta.putIfAbsent(name, sizeBytes to type)
        }
        val pendingChats = ArrayDeque(chatIds)
        fun fetchNextChat() {
            val chatId = pendingChats.removeFirstOrNull()
            if (chatId == null) {
                finishSync(context, allUploadedNames, allUploadedMeta, onComplete)
                return
            }
            fun fetchBatch(fromMsgId: Long) {
                client?.send(TdApi.GetChatHistory(chatId, fromMsgId, 0, 100, false)) { res ->
                if (res is TdApi.Messages && res.messages.isNotEmpty()) {
                    for (msg in res.messages) {
                        when (val content = msg.content) {
                            is TdApi.MessageDocument -> {
                                val fn = content.document.fileName
                                if (!fn.isNullOrBlank()) {
                                    val clean = fn.replace(Regex("^up_[0-9]+_"), "").replace(Regex("\\.tdpart[0-9]+$"), "").trim()
                                    recordVaultFile(clean, content.document.document.size, DeviceStorageManager.detectFileType(clean))
                                }
                            }
                            is TdApi.MessagePhoto -> {
                                val caption = content.caption?.text ?: ""
                                val lines = caption.split("\n")
                                lines.firstOrNull { it.contains("📄") }?.let { line ->
                                    val clean = line.replace("📄", "").replace(Regex("^up_[0-9]+_"), "").trim()
                                    recordVaultFile(clean, content.photo.sizes.lastOrNull()?.photo?.size ?: 0L, com.teledrive.app.model.FileType.IMAGE)
                                }
                            }
                            is TdApi.MessageVideo -> {
                                val fn = content.video.fileName
                                if (!fn.isNullOrBlank()) {
                                    val clean = fn.replace(Regex("^up_[0-9]+_"), "").replace(Regex("\\.tdpart[0-9]+$"), "").trim()
                                    recordVaultFile(clean, content.video.video.size, com.teledrive.app.model.FileType.VIDEO)
                                }
                            }
                            is TdApi.MessageAudio -> {
                                val fn = content.audio.fileName
                                if (!fn.isNullOrBlank()) {
                                    val clean = fn.replace(Regex("^up_[0-9]+_"), "").trim()
                                    recordVaultFile(clean, content.audio.audio.size, com.teledrive.app.model.FileType.AUDIO)
                                }
                            }
                        }
                    }

                    // TDLib may return fewer messages than requested even when more exist,
                    // so keep paging until a page comes back empty or stops making progress.
                    val lastId = res.messages.last().id
                    if (fromMsgId == 0L || lastId < fromMsgId) {
                        fetchBatch(lastId)
                    } else {
                        fetchNextChat()
                    }
                } else {
                    fetchNextChat()
                }
            }
            }
        }
        fetchNextChat()
    }

    private fun finishSync(
        context: Context,
        uploadedNames: Set<String>,
        uploadedMeta: Map<String, Pair<Long, com.teledrive.app.model.FileType>>,
        onComplete: ((Int) -> Unit)?
    ) {
        val allLocal = DeviceStorageManager.getTimelinePhotos(context).values.flatten()
        val allVideos = DeviceStorageManager.getVideos(context)
        val allDocs = try {
            val docRoot = com.teledrive.app.storage.CamScannerEngine.getScannerRootDir(context)
            docRoot.walkTopDown().filter { it.isFile && (it.extension.equals("pdf", ignoreCase = true) || it.extension.equals("jpg", ignoreCase = true)) }.toList()
        } catch (_: Exception) {
            emptyList<File>()
        }

        val matchedUrisAndPaths = mutableSetOf<String>()

        for (item in allLocal + allVideos) {
            val cleanItemName = item.name.replace(Regex("^up_[0-9]+_"), "").trim()
            val isMatched = uploadedNames.contains(cleanItemName) ||
                    uploadedNames.any { it.equals(cleanItemName, ignoreCase = true) || it.endsWith(cleanItemName) || cleanItemName.endsWith(it) }

            if (isMatched) {
                if (item.uriString.isNotBlank()) matchedUrisAndPaths.add(item.uriString)
                if (item.path.isNotBlank()) matchedUrisAndPaths.add(item.path)
            }
        }

        for (doc in allDocs) {
            val cleanDocName = doc.name.replace(Regex("^up_[0-9]+_"), "").trim()
            if (uploadedNames.contains(cleanDocName) || uploadedNames.any { it.equals(cleanDocName, ignoreCase = true) }) {
                matchedUrisAndPaths.add(doc.absolutePath)
            }
        }

        // Also match files inside Downloads (e.g., Download/SealPlus, PDFs, APKs, Docs)
        try {
            val downloadsDir = android.os.Environment.getExternalStoragePublicDirectory(android.os.Environment.DIRECTORY_DOWNLOADS)
            if (downloadsDir != null && downloadsDir.exists()) {
                downloadsDir.walkTopDown().maxDepth(4).forEach { f ->
                    if (f.isFile && !f.name.startsWith(".")) {
                        val cleanName = f.name.replace(Regex("^up_[0-9]+_"), "").trim()
                        if (uploadedNames.contains(cleanName) || uploadedNames.any { it.equals(cleanName, ignoreCase = true) }) {
                            matchedUrisAndPaths.add(f.absolutePath)
                        }
                    }
                }
            }
        } catch (e: Exception) { Log.w("TelegramManager", "Ignored exception: ${e.message}", e) }

        val p = context.getSharedPreferences("teledrive_backed_up_files", Context.MODE_PRIVATE)
        val existing = p.getStringSet("backed_up_set", emptySet()) ?: emptySet()
        val merged = existing.toMutableSet().apply { addAll(matchedUrisAndPaths) }

        p.edit()
            .putStringSet("backed_up_set", merged)
            .putInt("backed_up_db_ver", 3)
            .apply()

        // Name matching alone misses renamed/compressed files - merge the SQLite index too.
        val reconciled = DeviceStorageManager.reconcileBackedUpRecords(context)
        val finalCount = reconciled?.size ?: merged.size

        // Files that exist only in the vault (offloaded / after reinstall) must still show in Cloud Gallery.
        try {
            val localNames = (allLocal + allVideos).map {
                it.name.replace(Regex("^up_[0-9]+_"), "").trim().lowercase()
            }.toHashSet()
            val cloudOnly = uploadedMeta.entries
                .filter { it.key.lowercase() !in localNames }
                .map {
                    com.teledrive.app.storage.CloudFolderManager.CloudOnlyEntry(
                        name = it.key,
                        sizeBytes = it.value.first,
                        type = it.value.second
                    )
                }
            val added = com.teledrive.app.storage.CloudFolderManager.addCloudOnlyEntries(context, cloudOnly)
            if (added > 0) Log.d(TAG, "Added $added vault-only files to the cloud gallery index")
        } catch (e: Exception) {
            Log.w(TAG, "Vault-only gallery index failed: ${e.message}")
        }

        TransferManager.init(context)
        Log.d(TAG, "Synced from Telegram vault: ${uploadedNames.size} telegram files matched. Total backed up: $finalCount")
        onComplete?.invoke(finalCount)
    }

    /** True when the signed-in Telegram account has Premium (higher upload limits). */
    fun isPremiumAccount(): Boolean = prefs.getBoolean("is_premium_account", false)

    /** Largest single file part we will send: 2 GB free, 4 GB Premium, minus a safety margin. */
    fun maxSingleUploadBytes(): Long {
        val limit = if (isPremiumAccount()) PREMIUM_UPLOAD_LIMIT_BYTES else FREE_TIER_UPLOAD_LIMIT_BYTES
        return limit - UPLOAD_LIMIT_SAFETY_MARGIN_BYTES
    }

    fun uploadFileToFolder(
        filePath: String,
        folderName: String,
        onProgress: (Float) -> Unit,
        onComplete: (Boolean, String) -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            val resolved = resolveFileToCache(filePath)
            if (resolved == null) {
                Log.e(TAG, "File resolution failed for $filePath")
                onComplete(false, "ফাইলটি পাওয়া যায়নি বা পড়া যায়নি")
                return@launch
            }
            val (uploadFile, fileName) = resolved

            val hasPhone = prefs.getString("my_phone", "")?.isNotBlank() == true
            if (client == null) {
                initialize()
            }
            if (_authState.value !is TelegramAuthState.Authenticated && hasPhone) {
                reconnectSession()
                var waitCount = 0
                while (_authState.value !is TelegramAuthState.Authenticated && waitCount < 15) {
                    delay(400)
                    waitCount++
                }
            }

            val currentClient = client
            if (currentClient == null || _authState.value !is TelegramAuthState.Authenticated) {
                Log.w(TAG, "Telegram client not authenticated")
                onComplete(false, "টেলিগ্রাম কানেক্টেড নেই! Settings এ গিয়ে লগইন নিশ্চিত করুন।")
                return@launch
            }

            val category = categorizeFolder(folderName)

            fun buildInputThumbnail(localFile: File): Pair<TdApi.InputThumbnail?, File?> {
                return try {
                    val ext = localFile.extension.lowercase()
                    val bmp: android.graphics.Bitmap? = when {
                        ext in listOf("mp4", "mkv", "avi", "mov", "webm", "flv", "3gp", "ts", "m2ts", "m4v", "ogv", "mpg", "mpeg", "wmv") -> {
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                android.media.ThumbnailUtils.createVideoThumbnail(localFile, android.util.Size(320, 320), null)
                            } else {
                                @Suppress("DEPRECATION")
                                android.media.ThumbnailUtils.createVideoThumbnail(localFile.absolutePath, android.provider.MediaStore.Video.Thumbnails.MINI_KIND)
                            }
                        }
                        ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif") -> {
                            val opts = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                            android.graphics.BitmapFactory.decodeFile(localFile.absolutePath, opts)
                            var sample = 1
                            while (opts.outWidth / sample > 320 || opts.outHeight / sample > 320) sample *= 2
                            android.graphics.BitmapFactory.decodeFile(
                                localFile.absolutePath,
                                android.graphics.BitmapFactory.Options().apply { inSampleSize = sample }
                            )
                        }
                        else -> null
                    }
                    if (bmp != null) {
                        val thumbDir = File(context.cacheDir, "teledrive_thumbs").apply { mkdirs() }
                        val thumbFile = File(thumbDir, "th_${System.nanoTime()}.jpg")
                        FileOutputStream(thumbFile).use { fos ->
                            bmp.compress(android.graphics.Bitmap.CompressFormat.JPEG, 78, fos)
                        }
                        TdApi.InputThumbnail(TdApi.InputFileLocal(thumbFile.absolutePath), bmp.width, bmp.height) to thumbFile
                    } else null to null
                } catch (_: Exception) {
                    null to null
                }
            }

            fun sendLocalFileToChat(
                localFile: File,
                captionText: String,
                targetChatId: Long,
                isFallback: Boolean = false,
                onPartProgress: (Float) -> Unit,
                onPartComplete: (Boolean, String) -> Unit
            ) {
                uploadProgressListeners[localFile.absolutePath] = onPartProgress
                val (inputThumb, tempThumbFile) = buildInputThumbnail(localFile)
                val inputDoc = TdApi.InputDocument(TdApi.InputFileLocal(localFile.absolutePath), inputThumb, false)
                val inputContent = TdApi.InputMessageDocument(
                    inputDoc,
                    TdApi.FormattedText(captionText, emptyArray())
                )
                val sendMessage = TdApi.SendMessage().apply {
                    this.chatId = targetChatId
                    this.topicId = null
                    this.inputMessageContent = inputContent
                }
                currentClient.send(sendMessage) { result ->
                    uploadProgressListeners.remove(localFile.absolutePath)
                    try { tempThumbFile?.delete() } catch (e: Exception) { Log.w("TelegramManager", "Ignored exception: ${e.message}", e) }
                    if (result is TdApi.Message) {
                        val chatTitle = if (isFallback || targetChatId == (_savedMessagesChatId.value ?: myUserId)) "Saved Messages" else "TeleDrive • $category"
                        onPartComplete(true, chatTitle)
                    } else {
                        // #3 Smart FLOOD_WAIT_X Auto-Cooldown & Recovery
                        val errMsg = (result as? TdApi.Error)?.message ?: result.toString()
                        val floodWaitSec = Regex("(?:FLOOD_WAIT_|retry after )(\\d+)", RegexOption.IGNORE_CASE)
                            .find(errMsg)?.groupValues?.getOrNull(1)?.toLongOrNull()
                        if (floodWaitSec != null && floodWaitSec in 1L..60L && !isFallback) {
                            CoroutineScope(Dispatchers.IO).launch {
                                Log.w(TAG, "FLOOD_WAIT detected ($floodWaitSec s) — cooling down automatically")
                                delay(floodWaitSec * 1000L + 500L)
                                sendLocalFileToChat(localFile, captionText, targetChatId, isFallback = true, onPartProgress, onPartComplete)
                            }
                        } else if (!isFallback) {
                            prefs.edit().remove("teledrive_master_vault_id").apply()
                            loadSavedMessages { savedChatId ->
                                if (savedChatId != 0L && savedChatId != targetChatId) {
                                    sendLocalFileToChat(localFile, captionText, savedChatId, isFallback = true, onPartProgress, onPartComplete)
                                } else {
                                    onPartComplete(false, "আপলোড ব্যর্থ হয়েছে: $result")
                                }
                            }
                        } else {
                            onPartComplete(false, "আপলোড ব্যর্থ হয়েছে: $result")
                        }
                    }
                }
            }

            fun resolveTargetChat(onChatReady: (Long) -> Unit) {
                val effectiveFolder = if (com.teledrive.app.storage.DeviceProfileManager.isStrictIsolationEnabled(context)) {
                    "${com.teledrive.app.storage.DeviceProfileManager.getProfileName(context)}_$folderName"
                } else {
                    folderName
                }
                getOrCreateChannelForFolder(effectiveFolder) { targetChatId ->
                    if (targetChatId != 0L) {
                        onChatReady(targetChatId)
                    } else {
                        loadSavedMessages { savedChatId ->
                            onChatReady(savedChatId)
                        }
                    }
                }
            }

            resolveTargetChat { resolvedChatId ->
                val targetChatId = pickLoadBalancedChatId(resolvedChatId)
                if (targetChatId == 0L) {
                    onComplete(false, "টেলিগ্রাম ক্লাউড ভল্ট পাওয়া যায়নি")
                    return@resolveTargetChat
                }

                val profileTag = com.teledrive.app.storage.DeviceProfileManager.getSanitizedProfileTag(context)
                val smartTag = com.teledrive.app.storage.DeviceProfileManager.inferSmartTag(fileName)
                val fileLen = uploadFile.length()
                val maxPartBytes = maxSingleUploadBytes()
                if (fileLen <= maxPartBytes) {
                    val caption = "📁 TeleDrive • #$category • #Profile_$profileTag • #$smartTag\n📄 $fileName"
                    sendLocalFileToChat(uploadFile, caption, targetChatId, false, onProgress, onComplete)
                } else {
                    // Auto-Split Upload for files above the Telegram part limit (streams 1 part at a time)
                    CoroutineScope(Dispatchers.IO).launch {
                        val splitDir = File(context.cacheDir, "teledrive_split_${System.currentTimeMillis()}").apply { mkdirs() }
                        val totalParts = ((fileLen + maxPartBytes - 1L) / maxPartBytes).toInt()
                        val buf = ByteArray(262144)
                        var lastTitle = "TeleDrive • $category"
                        var allOk = true
                        var errMsg = ""

                        try {
                            FileInputStream(uploadFile).use { fis ->
                                for (partIdx in 0 until totalParts) {
                                    val partNum = String.format("%03d", partIdx + 1)
                                    val partFile = File(splitDir, "$fileName.tdpart$partNum")
                                    var remaining = maxPartBytes
                                    FileOutputStream(partFile).use { fos ->
                                        while (remaining > 0L) {
                                            val toRead = minOf(buf.size.toLong(), remaining).toInt()
                                            val read = fis.read(buf, 0, toRead)
                                            if (read == -1) break
                                            fos.write(buf, 0, read)
                                            remaining -= read
                                        }
                                    }

                                    val partCaption = "📁 TeleDrive • #$category • Part ${partIdx + 1}/$totalParts\n📄 $fileName.tdpart$partNum"
                                    val (ok, msg) = suspendCancellableCoroutine<Pair<Boolean, String>> { cont ->
                                        sendLocalFileToChat(
                                            localFile = partFile,
                                            captionText = partCaption,
                                            targetChatId = targetChatId,
                                            isFallback = false,
                                            onPartProgress = { partProg ->
                                                val overall = ((partIdx + partProg) / totalParts.toFloat()).coerceIn(0.01f, 0.99f)
                                                onProgress(overall)
                                            },
                                            onPartComplete = { success, chatTitle ->
                                                if (cont.isActive) cont.resume(success to chatTitle)
                                            }
                                        )
                                    }
                                    partFile.delete()
                                    if (!ok) {
                                        allOk = false
                                        errMsg = msg
                                        break
                                    }
                                    lastTitle = msg
                                }
                            }
                        } catch (e: Exception) {
                            allOk = false
                            errMsg = e.message ?: "Split upload error"
                        } finally {
                            splitDir.deleteRecursively()
                        }

                        if (allOk) {
                            onProgress(1.0f)
                            onComplete(true, "$lastTitle ($totalParts Parts)")
                        } else {
                            onComplete(false, errMsg)
                        }
                    }
                }
            }
        }
    }

    /**
     * High-priority TDLib file download (priority = 32) from Cloud Vault or Saved Messages,
     * with local fallback copy if the file is already available on disk.
     */
    fun downloadCloudFile(
        fileName: String,
        fallbackLocalPath: String? = null,
        destDir: File,
        onProgress: (Float) -> Unit,
        onComplete: (Boolean, File?, String?) -> Unit
    ) {
        CoroutineScope(Dispatchers.IO).launch {
            destDir.mkdirs()
            val cleanName = fileName.replace(Regex("^up_[0-9]+_"), "").trim()
            val targetOutFile = File(destDir, cleanName.ifBlank { "file_${System.currentTimeMillis()}" })

            fun tryFallbackLocal(): Boolean {
                if (!fallbackLocalPath.isNullOrBlank()) {
                    val src = File(fallbackLocalPath)
                    if (src.exists() && src.isFile && src.canRead() && src.length() > 0L) {
                        return try {
                            onProgress(0.25f)
                            val buf = ByteArray(262144)
                            var copied = 0L
                            val total = src.length().coerceAtLeast(1L)
                            src.inputStream().use { input ->
                                targetOutFile.outputStream().use { output ->
                                    var read: Int
                                    while (input.read(buf).also { read = it } != -1) {
                                        output.write(buf, 0, read)
                                        copied += read
                                        onProgress((copied.toFloat() / total.toFloat()).coerceIn(0.05f, 0.99f))
                                    }
                                }
                            }
                            onProgress(1.0f)
                            onComplete(true, targetOutFile, null)
                            true
                        } catch (e: Exception) {
                            Log.w(TAG, "Local fallback copy failed: ${e.message}")
                            false
                        }
                    }
                }
                return false
            }

            val currentClient = client
            val vaultId = prefs.getLong("teledrive_master_vault_id", 0L).let {
                if (it != 0L) it else (_savedMessagesChatId.value ?: 0L)
            }
            if (currentClient == null || _authState.value !is TelegramAuthState.Authenticated || vaultId == 0L) {
                if (!tryFallbackLocal()) {
                    onComplete(false, null, "টেলিগ্রাম কানেক্টেড নেই")
                }
                return@launch
            }

            fun extractMatchingFile(msg: TdApi.Message): TdApi.File? {
                return when (val content = msg.content) {
                    is TdApi.MessageDocument -> {
                        val fn = content.document.fileName?.replace(Regex("^up_[0-9]+_"), "")?.trim() ?: ""
                        if (fn.equals(cleanName, ignoreCase = true) || fn.contains(cleanName, ignoreCase = true)) {
                            content.document.document
                        } else null
                    }
                    is TdApi.MessageVideo -> {
                        val fn = content.video.fileName?.replace(Regex("^up_[0-9]+_"), "")?.trim() ?: ""
                        if (fn.equals(cleanName, ignoreCase = true) || fn.contains(cleanName, ignoreCase = true)) {
                            content.video.video
                        } else null
                    }
                    is TdApi.MessageAudio -> {
                        val fn = content.audio.fileName?.replace(Regex("^up_[0-9]+_"), "")?.trim() ?: ""
                        if (fn.equals(cleanName, ignoreCase = true) || fn.contains(cleanName, ignoreCase = true)) {
                            content.audio.audio
                        } else null
                    }
                    is TdApi.MessagePhoto -> {
                        val caption = content.caption?.text ?: ""
                        if (caption.contains(cleanName, ignoreCase = true)) {
                            content.photo.sizes.lastOrNull()?.photo
                        } else null
                    }
                    else -> null
                }
            }

            fun startTdDownload(tdFile: TdApi.File) {
                val localPath = tdFile.local?.path
                if (tdFile.local?.isDownloadingCompleted == true && !localPath.isNullOrBlank() && File(localPath).exists()) {
                    try {
                        File(localPath).inputStream().use { input ->
                            targetOutFile.outputStream().use { output ->
                                input.copyTo(output, 262144)
                            }
                        }
                        onProgress(1.0f)
                        onComplete(true, targetOutFile, null)
                    } catch (e: Exception) {
                        onComplete(false, null, e.message)
                    }
                    return
                }

                val finished = AtomicBoolean(false)
                downloadProgressListeners[tdFile.id] = onProgress
                downloadCompletionListeners[tdFile.id] = { ok, downloadedPath ->
                    if (finished.compareAndSet(false, true)) {
                        if (ok && !downloadedPath.isNullOrBlank() && File(downloadedPath).exists()) {
                            CoroutineScope(Dispatchers.IO).launch {
                                try {
                                    File(downloadedPath).inputStream().use { input ->
                                        targetOutFile.outputStream().use { output ->
                                            input.copyTo(output, 262144)
                                        }
                                    }
                                    onComplete(true, targetOutFile, null)
                                } catch (e: Exception) {
                                    onComplete(false, null, e.message)
                                }
                            }
                        } else if (!tryFallbackLocal()) {
                            onComplete(false, null, "ডাউনলোড ব্যর্থ হয়েছে")
                        }
                    }
                }

                val req = TdApi.DownloadFile().apply {
                    fileId = tdFile.id
                    priority = 32
                    offset = 0
                    limit = 0
                    synchronous = true
                }
                currentClient.send(req) { dlRes ->
                    if (dlRes is TdApi.File && dlRes.local?.isDownloadingCompleted == true && !dlRes.local.path.isNullOrBlank()) {
                        downloadProgressListeners.remove(tdFile.id)
                        downloadCompletionListeners.remove(tdFile.id)
                        if (finished.compareAndSet(false, true)) {
                            try {
                                File(dlRes.local.path).inputStream().use { input ->
                                    targetOutFile.outputStream().use { output ->
                                        input.copyTo(output, 262144)
                                    }
                                }
                                onProgress(1.0f)
                                onComplete(true, targetOutFile, null)
                            } catch (e: Exception) {
                                onComplete(false, null, e.message)
                            }
                        }
                    } else if (dlRes is TdApi.Error) {
                        downloadProgressListeners.remove(tdFile.id)
                        downloadCompletionListeners.remove(tdFile.id)
                        if (finished.compareAndSet(false, true) && !tryFallbackLocal()) {
                            onComplete(false, null, dlRes.message)
                        }
                    }
                }
            }

            val searchReq = TdApi.SearchChatMessages().apply {
                chatId = vaultId
                query = cleanName
                fromMessageId = 0L
                offset = 0
                limit = 50
            }
            currentClient.send(searchReq) { searchRes ->
                val messages = (searchRes as? TdApi.FoundChatMessages)?.messages ?: emptyArray()
                val splitParts = messages.mapNotNull { msg ->
                    val doc = (msg.content as? TdApi.MessageDocument)?.document
                    val docName = doc?.fileName?.replace(Regex("^up_[0-9]+_"), "")?.trim() ?: ""
                    if (doc != null && docName.startsWith("$cleanName.tdpart", ignoreCase = true)) {
                        docName to doc.document
                    } else null
                }.sortedBy { it.first }

                if (splitParts.isNotEmpty()) {
                    CoroutineScope(Dispatchers.IO).launch {
                        try {
                            val totalParts = splitParts.size
                            val buf = ByteArray(262144)
                            FileOutputStream(targetOutFile).use { fos ->
                                splitParts.forEachIndexed { idx, (_, partTdFile) ->
                                    val localPartPath: String? = suspendCancellableCoroutine { cont ->
                                        val existingPath = partTdFile.local?.path
                                        if (partTdFile.local?.isDownloadingCompleted == true && !existingPath.isNullOrBlank() && File(existingPath).exists()) {
                                            if (cont.isActive) cont.resume(existingPath)
                                        } else {
                                            val done = AtomicBoolean(false)
                                            downloadProgressListeners[partTdFile.id] = { p ->
                                                onProgress(((idx + p) / totalParts.toFloat()).coerceIn(0.01f, 0.99f))
                                            }
                                            downloadCompletionListeners[partTdFile.id] = { ok, path ->
                                                if (done.compareAndSet(false, true) && cont.isActive) cont.resume(if (ok) path else null)
                                            }
                                            val dlReq = TdApi.DownloadFile().apply {
                                                fileId = partTdFile.id
                                                priority = 32
                                                offset = 0
                                                limit = 0
                                                synchronous = true
                                            }
                                            currentClient.send(dlReq) { dlRes ->
                                                downloadProgressListeners.remove(partTdFile.id)
                                                downloadCompletionListeners.remove(partTdFile.id)
                                                if (done.compareAndSet(false, true) && cont.isActive) {
                                                    val p = (dlRes as? TdApi.File)?.local?.path
                                                    cont.resume(if (dlRes is TdApi.File && dlRes.local?.isDownloadingCompleted == true) p else null)
                                                }
                                            }
                                        }
                                    }
                                    if (localPartPath.isNullOrBlank() || !File(localPartPath).exists()) {
                                        throw Exception("স্প্লিট পার্ট ডাউনলোড ব্যর্থ হয়েছে (${idx + 1}/$totalParts)")
                                    }
                                    FileInputStream(localPartPath).use { fis ->
                                        var read: Int
                                        while (fis.read(buf).also { read = it } != -1) {
                                            fos.write(buf, 0, read)
                                        }
                                    }
                                }
                            }
                            onProgress(1.0f)
                            onComplete(true, targetOutFile, null)
                        } catch (e: Exception) {
                            if (!tryFallbackLocal()) {
                                onComplete(false, null, e.message)
                            }
                        }
                    }
                } else {
                    val matched = messages.firstNotNullOfOrNull { extractMatchingFile(it) }
                    if (matched != null) {
                        startTdDownload(matched)
                    } else if (!tryFallbackLocal()) {
                        onComplete(false, null, "টেলিগ্রাম ভল্টে ফাইলটি পাওয়া যায়নি")
                    }
                }
            }
        }
    }
}
