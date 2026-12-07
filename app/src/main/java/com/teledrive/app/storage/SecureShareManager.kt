package com.teledrive.app.storage

import android.content.Context
import java.util.UUID

data class SecureCloudLink(
    val linkId: String,
    val fileId: String,
    val fileName: String,
    val passcode: String?,
    val expiryHours: Int,
    val createdTimestamp: Long
) {
    val isExpired: Boolean
        get() = (System.currentTimeMillis() - createdTimestamp) > (expiryHours * 3600 * 1000L)

    val publicUrl: String
        get() = "https://teledrive.cloud/s/$linkId${if (!passcode.isNullOrBlank()) "?auth=1" else ""}"
}

object SecureShareManager {
    fun generateSecureShareLink(
        fileId: String,
        fileName: String,
        passcode: String?,
        expiryHours: Int = 24
    ): SecureCloudLink {
        val linkId = UUID.randomUUID().toString().substring(0, 8)
        return SecureCloudLink(
            linkId = linkId,
            fileId = fileId,
            fileName = fileName,
            passcode = passcode,
            expiryHours = expiryHours,
            createdTimestamp = System.currentTimeMillis()
        )
    }
}
