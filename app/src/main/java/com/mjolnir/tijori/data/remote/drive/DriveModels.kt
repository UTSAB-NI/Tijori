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

/** Backup v1 catalog: all metadata, encrypted as one blob (`tijori-catalog.tbk`). */
@Serializable
data class CatalogDoc(
    val v: Int = 1,
    val persons: List<CatalogPerson> = emptyList(),
    val categories: List<CatalogCategory> = emptyList(),
    val folders: List<CatalogFolder> = emptyList(),
    val categoryFields: List<CatalogCategoryField> = emptyList(),
    val entries: List<CatalogEntryDoc> = emptyList(),
)

@Serializable
data class CatalogPerson(val id: String, val name: String, val isMe: Boolean, val sortOrder: Int)

@Serializable
data class CatalogCategory(
    val id: String,
    val name: String,
    val iconKey: String,
    val colorKey: String,
    val keepsOne: Boolean,
    val isDefault: Boolean,
    val isFallback: Boolean,
    val hidden: Boolean,
    val sortOrder: Int,
    val groupByFolder: Boolean = false,
    val namePrefix: String = "",
)

@Serializable
data class CatalogFolder(
    val id: String,
    val name: String,
    val namePrefix: String = "",
    val reminderDay: Int? = null,
    val iconKey: String = "",
    val colorKey: String = "",
)

@Serializable
data class CatalogCategoryField(
    val id: String,
    val categoryId: String,
    val label: String,
    val kind: String,
    val sortOrder: Int,
)

@Serializable
data class CatalogEntryDoc(
    val id: String,
    val title: String,
    val ownerId: String,
    val categoryId: String,
    val folderId: String? = null,
    val docDateEpochDay: Long? = null,
    val expiryEpochDay: Long? = null,
    val note: String,
    val pinned: Boolean,
    val archived: Boolean,
    val lastReminderThreshold: Int? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val amountMinor: Long? = null,
    val fieldValues: Map<String, String> = emptyMap(),
    val files: List<CatalogFileDoc>,
)

@Serializable
data class CatalogFileDoc(
    val id: String,
    val position: Int,
    val label: String? = null,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Long,
)

/** Header placed INSIDE each encrypted file blob (`file-<fileId>.tbk`), so labels are encrypted too. */
@Serializable
data class FileHeader(
    val v: Int = 1,
    val fileId: String,
    val entryId: String,
    val label: String? = null,
    val mimeType: String,
    val sizeBytes: Long,
)

/** [reason] is Google's machine-readable error reason (for example `accessNotConfigured`), when present. */
class DriveException(val code: Int, message: String, val reason: String? = null) : Exception(message)
