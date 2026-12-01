package com.mjolnir.tijori.domain.model

import java.time.Instant

/**
 * Pure Kotlin domain model: knows nothing about Room, Drive or Android.
 * The UI and repository interface only ever see this type.
 */
data class Document(
    val id: String,                 // UUID string
    val name: String,
    val category: DocCategory,
    val filePath: String,           // path of the ENCRYPTED file on disk
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Instant,
    val updatedAt: Instant,
    val synced: Boolean = false,
    val driveFileId: String? = null,
)
