package com.mjolnir.tijori.data.local

import com.mjolnir.tijori.domain.model.DocCategory
import com.mjolnir.tijori.domain.model.Document
import java.time.Instant

fun DocumentEntity.toDomain() = Document(
    id = id,
    name = name,
    category = runCatching { DocCategory.valueOf(category) }.getOrDefault(DocCategory.OTHER),
    filePath = filePath,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    synced = synced,
    driveFileId = driveFileId,
)

fun Document.toEntity() = DocumentEntity(
    id = id,
    name = name,
    category = category.name,
    filePath = filePath,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    synced = synced,
    driveFileId = driveFileId,
)
