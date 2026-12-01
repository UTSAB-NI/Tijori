package com.mjolnir.tijori.data.remote.drive

import kotlinx.serialization.Serializable

@Serializable
data class DriveFile(
    val id: String,
    val name: String = "",
    val appProperties: Map<String, String> = emptyMap(),
)

@Serializable
data class DriveFileList(
    val files: List<DriveFile> = emptyList(),
    val nextPageToken: String? = null,
)

/** Plain JSON stored in Drive: everything needed to re-derive the key (none of it secret). */
@Serializable
data class BackupMeta(
    val v: Int = 1,
    val kdf: String = "PBKDF2-HMAC-SHA256",
    val iterations: Int,
    val salt: String,
    val verifier: String,
)

/** Header placed INSIDE each encrypted backup blob, so names/categories are encrypted too. */
@Serializable
data class BackupDocHeader(
    val v: Int = 1,
    val id: String,
    val name: String,
    val category: String,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,
    val updatedAt: Long,
)

class DriveException(val code: Int, message: String) : Exception(message)
