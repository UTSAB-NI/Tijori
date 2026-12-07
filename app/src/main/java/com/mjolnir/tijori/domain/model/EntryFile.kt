package com.mjolnir.tijori.domain.model

import java.time.Instant

data class EntryFile(
    val id: String,
    val entryId: String,
    val position: Int,
    val label: String?,
    val mimeType: String,
    val sizeBytes: Long,
    val createdAt: Instant,
    val driveFileId: String?,
    val synced: Boolean,
)
