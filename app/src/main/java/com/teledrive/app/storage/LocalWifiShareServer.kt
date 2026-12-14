package com.teledrive.app.storage

import android.util.Log
import android.content.Context
import android.os.Environment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.OutputStream
import java.net.Inet4Address
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder

/**
 * LocalWifiShareServer (#19 Instant Local-to-PC / Web Share)
 *
 * Embedded zero-dependency HTTP server over local Wi-Fi:
 *  - GET /                -> Responsive dark UI listing phone files + upload form
 *  - GET /download?path=  -> Direct Gigabit-speed file download to PC/Mac browser
 *  - POST /upload         -> Multipart file upload from PC/Mac to Downloads/TeleDrive_Downloads
 */
object LocalWifiShareServer {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null

    private val _isRunning = MutableStateFlow(false)
    val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()

    private val _serverUrl = MutableStateFlow<String?>(null)
    val serverUrl: StateFlow<String?> = _serverUrl.asStateFlow()

    private val _lastActivity = MutableStateFlow("Server idle")
    val lastActivity: StateFlow<String> = _lastActivity.asStateFlow()

    fun getLocalIpAddress(): String {
        try {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return "127.0.0.1"
            for (intf in interfaces) {
                if (!intf.isUp || intf.isLoopback) continue
                val addrs = intf.inetAddresses
                for (addr in addrs) {
                    if (!addr.isLoopbackAddress && addr is Inet4Address) {
                        val ip = addr.hostAddress ?: continue
                        if (!ip.startsWith("127.")) return ip
                    }
                }
            }
        } catch (e: Exception) { Log.w("LocalWifiShareServer", "Ignored exception: ${e.message}", e) }
        return "127.0.0.1"
    }

    fun start(context: Context) {
        if (_isRunning.value) return
        val appCtx = context.applicationContext
        acceptJob = scope.launch {
            try {
                val sock = try {
                    ServerSocket(8080)
                } catch (_: Exception) {
                    ServerSocket(0)
                }
                serverSocket = sock
                val ip = getLocalIpAddress()
                _serverUrl.value = "http://$ip:${sock.localPort}"
                _isRunning.value = true
                _lastActivity.value = "Listening on ${_serverUrl.value}"

                while (isActive && !sock.isClosed) {
                    val client = try {
                        sock.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(appCtx, client) }
                }
            } catch (e: Exception) {
                _lastActivity.value = "Error: ${e.message}"
                stop()
            }
        }
    }

    fun stop() {
        _isRunning.value = false
        _serverUrl.value = null
        try { serverSocket?.close() } catch (e: Exception) { Log.w("LocalWifiShareServer", "Ignored exception: ${e.message}", e) }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        _lastActivity.value = "Server stopped"
    }

    private fun getShareFolders(): List<File> {
        val dirs = mutableListOf<File>()
        val dl = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
        val tdDl = File(dl, "TeleDrive_Downloads").apply { if (!exists()) mkdirs() }
        dirs.add(tdDl)
        if (dl.exists()) dirs.add(dl)
        val dcim = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DCIM), "Camera")
        if (dcim.exists()) dirs.add(dcim)
        return dirs
    }

    private fun handleClient(context: Context, socket: Socket) {
        socket.use { client ->
            try {
                val input = BufferedInputStream(client.getInputStream(), 64 * 1024)
                val output = client.getOutputStream()

                // Read HTTP headers up to \r\n\r\n
                val headerBytes = readUntilDoubleCrlf(input) ?: return
                val headerText = headerBytes.toString(Charsets.ISO_8859_1)
                val lines = headerText.split("\r\n")
                if (lines.isEmpty()) return

                val requestLine = lines[0].split(" ")
                if (requestLine.size < 2) return
                val method = requestLine[0].uppercase()
                val rawTarget = requestLine[1]

                val headers = mutableMapOf<String, String>()
                for (i in 1 until lines.size) {
                    val colon = lines[i].indexOf(':')
                    if (colon > 0) {
                        headers[lines[i].substring(0, colon).trim().lowercase()] =
                            lines[i].substring(colon + 1).trim()
                    }
                }

                when {
                    method == "GET" && rawTarget.startsWith("/download") -> {
                        val query = rawTarget.substringAfter("path=", "")
                        val decodedPath = URLDecoder.decode(query.substringBefore("&"), "UTF-8")
                        val file = File(decodedPath)
                        val rootPath = Environment.getExternalStorageDirectory().absolutePath
                        if (file.exists() && file.isFile && (file.absolutePath.startsWith(rootPath) || file.absolutePath.startsWith(context.filesDir.absolutePath))) {
                            _lastActivity.value = "PC Downloaded: ${file.name}"
                            sendFileResponse(output, file)
                        } else {
                            sendTextResponse(output, 404, "text/plain", "File not found")
                        }
                    }

                    method == "POST" && rawTarget.startsWith("/upload") -> {
                        val contentLen = headers["content-length"]?.toIntOrNull() ?: 0
                        val contentType = headers["content-type"] ?: ""
                        val boundary = contentType.substringAfter("boundary=", "").trim()
                        if (contentLen > 0 && boundary.isNotBlank() && contentLen <= 256 * 1024 * 1024) {
                            val body = readExactBytes(input, contentLen)
                            val savedName = saveMultipartFile(body, boundary)
                            if (savedName != null) {
                                _lastActivity.value = "Uploaded from PC: $savedName"
                                sendRedirect(output, "/?uploaded=${URLEncoder.encode(savedName, "UTF-8")}")
                            } else {
                                sendTextResponse(output, 400, "text/plain", "Invalid upload payload")
                            }
                        } else {
                            sendTextResponse(output, 400, "text/plain", "Empty or unsupported upload")
                        }
                    }

                    else -> {
                        val uploaded = if (rawTarget.contains("uploaded=")) {
                            URLDecoder.decode(rawTarget.substringAfter("uploaded=").substringBefore("&"), "UTF-8")
                        } else null
                        sendTextResponse(output, 200, "text/html; charset=utf-8", buildHtmlPage(uploaded))
                    }
                }
            } catch (e: Exception) { Log.w("LocalWifiShareServer", "Ignored exception: ${e.message}", e) }
        }
    }

    private fun readUntilDoubleCrlf(input: BufferedInputStream): ByteArray? {
        val baos = ByteArrayOutputStream()
        var state = 0
        while (baos.size() < 32768) {
            val b = input.read()
            if (b == -1) return if (baos.size() == 0) null else baos.toByteArray()
            baos.write(b)
            state = when (state) {
                0 -> if (b == '\r'.code) 1 else 0
                1 -> if (b == '\n'.code) 2 else if (b == '\r'.code) 1 else 0
                2 -> if (b == '\r'.code) 3 else 0
                3 -> if (b == '\n'.code) return baos.toByteArray() else 0
                else -> 0
            }
        }
        return baos.toByteArray()
    }

    private fun readExactBytes(input: BufferedInputStream, len: Int): ByteArray {
        val buf = ByteArray(len)
        var offset = 0
        while (offset < len) {
            val read = input.read(buf, offset, len - offset)
            if (read <= 0) break
            offset += read
        }
        return if (offset == len) buf else buf.copyOf(offset)
    }

    private fun saveMultipartFile(body: ByteArray, boundary: String): String? {
        val marker = "--$boundary".toByteArray(Charsets.ISO_8859_1)
        val startIdx = indexOfBytes(body, marker, 0)
        if (startIdx < 0) return null
        val headerEndSeq = "\r\n\r\n".toByteArray(Charsets.ISO_8859_1)
        val headerEnd = indexOfBytes(body, headerEndSeq, startIdx + marker.size)
        if (headerEnd < 0) return null

        val partHeaders = String(body, startIdx, headerEnd - startIdx, Charsets.UTF_8)
        val fileNameMatch = Regex("filename=\"([^\"]+)\"").find(partHeaders)
        val rawName = fileNameMatch?.groupValues?.getOrNull(1) ?: "pc_upload_${System.currentTimeMillis()}"
        val safeName = File(rawName).name.ifBlank { "pc_upload_${System.currentTimeMillis()}" }

        val dataStart = headerEnd + 4
        val nextBoundary = indexOfBytes(body, marker, dataStart)
        if (nextBoundary <= dataStart) return null
        // Strip trailing \r\n before boundary
        val dataEnd = if (nextBoundary >= 2 && body[nextBoundary - 2] == '\r'.code.toByte() && body[nextBoundary - 1] == '\n'.code.toByte()) {
            nextBoundary - 2
        } else nextBoundary

        val dlDir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "TeleDrive_Downloads")
            .apply { mkdirs() }
        val outFile = File(dlDir, safeName)
        FileOutputStream(outFile).use { fos ->
            fos.write(body, dataStart, dataEnd - dataStart)
        }
        return outFile.name
    }

    private fun indexOfBytes(haystack: ByteArray, needle: ByteArray, fromIndex: Int): Int {
        if (needle.isEmpty() || fromIndex < 0) return -1
        outer@ for (i in fromIndex..(haystack.size - needle.size)) {
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) continue@outer
            }
            return i
        }
        return -1
    }

    private fun sendTextResponse(output: OutputStream, code: Int, contentType: String, body: String) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val status = if (code == 200) "200 OK" else if (code == 404) "404 Not Found" else "400 Bad Request"
        val hdr = "HTTP/1.1 $status\r\nContent-Type: $contentType\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.ISO_8859_1))
        output.write(bytes)
        output.flush()
    }

    private fun sendRedirect(output: OutputStream, location: String) {
        val hdr = "HTTP/1.1 303 See Other\r\nLocation: $location\r\nContent-Length: 0\r\nConnection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.ISO_8859_1))
        output.flush()
    }

    private fun sendFileResponse(output: OutputStream, file: File) {
        val safeName = file.name.replace("\"", "_")
        val hdr = "HTTP/1.1 200 OK\r\n" +
            "Content-Type: application/octet-stream\r\n" +
            "Content-Disposition: attachment; filename=\"$safeName\"\r\n" +
            "Content-Length: ${file.length()}\r\n" +
            "Connection: close\r\n\r\n"
        output.write(hdr.toByteArray(Charsets.ISO_8859_1))
        FileInputStream(file).use { fis ->
            val buf = ByteArray(64 * 1024)
            var read: Int
            while (fis.read(buf).also { read = it } != -1) {
                output.write(buf, 0, read)
            }
        }
        output.flush()
    }

    private fun buildHtmlPage(uploadedName: String?): String {
        val files = getShareFolders()
            .flatMap { dir -> dir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: emptyList() }
            .sortedByDescending { it.lastModified() }
            .take(80)

        val rows = StringBuilder()
        for (f in files) {
            val encoded = URLEncoder.encode(f.absolutePath, "UTF-8")
            val sizeMb = String.format("%.2f MB", f.length() / (1024.0 * 1024.0))
            rows.append(
                "<div class='row'><div><div class='name'>${escapeHtml(f.name)}</div><div class='meta'>${escapeHtml(f.parentFile?.name ?: "")} • $sizeMb</div></div>" +
                    "<a class='btn' href='/download?path=$encoded'>Download</a></div>"
            )
        }

        val banner = if (!uploadedName.isNullOrBlank()) {
            "<div class='banner'>✅ Uploaded to phone: <b>${escapeHtml(uploadedName)}</b></div>"
        } else ""

        return """
            <!doctype html><html><head><meta charset='utf-8'><meta name='viewport' content='width=device-width,initial-scale=1'>
            <title>TeleDrive Wi-Fi Share</title>
            <style>
            body{font-family:system-ui,sans-serif;background:#0b111b;color:#f3f4f6;margin:0;padding:24px;max-width:860px;margin:auto}
            h1{margin:0 0 6px;font-size:22px;color:#38bdf8}.sub{color:#9ca3af;font-size:13px;margin-bottom:20px}
            .card{background:#151d2b;border:1px solid #243044;border-radius:14px;padding:16px;margin-bottom:18px}
            .row{display:flex;justify-content:space-between;align-items:center;padding:10px 0;border-bottom:1px solid #222c3d}
            .row:last-child{border-bottom:none}.name{font-weight:600;font-size:14px;word-break:break-all}.meta{font-size:12px;color:#9ca3af}
            .btn{background:#2563eb;color:#fff;text-decoration:none;padding:7px 14px;border-radius:10px;font-size:13px;font-weight:600;border:none;cursor:pointer}
            .banner{background:#064e3b;border:1px solid #10b981;color:#a7f3d0;padding:10px 14px;border-radius:10px;margin-bottom:16px}
            </style></head><body>
            <h1>⚡ TeleDrive Wi-Fi Share</h1>
            <div class='sub'>Instant Local-to-PC transfer over Wi-Fi • No USB cable required</div>
            $banner
            <div class='card'><form method='post' action='/upload' enctype='multipart/form-data'>
            <b>Upload file from PC → Phone (Downloads/TeleDrive_Downloads):</b><br><br>
            <input type='file' name='file' required style='color:#d1d5db'>
            <button class='btn' type='submit'>Upload to Phone</button>
            </form></div>
            <div class='card'><b>Phone Files (${files.size})</b><br><br>
            ${if (files.isEmpty()) "<div class='meta'>No files found in Downloads yet.</div>" else rows.toString()}
            </div></body></html>
        """.trimIndent()
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
