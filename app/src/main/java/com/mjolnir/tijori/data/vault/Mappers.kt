package com.mjolnir.tijori.data.vault

import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.data.vault.entity.CategoryFieldEntity
import com.mjolnir.tijori.data.vault.entity.CategoryEntity
import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import com.mjolnir.tijori.data.vault.entity.EntrySummaryRow
import com.mjolnir.tijori.data.vault.entity.FolderEntity
import com.mjolnir.tijori.data.vault.entity.PersonEntity
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import java.time.Instant
import java.time.LocalDate

internal fun PersonEntity.toDomain() = Person(id = id, name = name, isMe = isMe, sortOrder = sortOrder)

internal fun CategoryEntity.toDomain() = Category(
    id = id,
    name = name,
    iconKey = iconKey,
    colorKey = colorKey,
    keepsOne = keepsOne,
    isDefault = isDefault,
    isFallback = isFallback,
    hidden = hidden,
    sortOrder = sortOrder,
    groupByFolder = groupByFolder,
    namePrefix = namePrefix,
)

internal fun CategoryFieldEntity.toDomain() = CategoryField(
    id = id,
    categoryId = categoryId,
    label = label,
    kind = FieldKind.parse(kind),
    sortOrder = sortOrder,
)

internal fun FolderEntity.toDomain() = Folder(
    id = id,
    name = name,
    namePrefix = namePrefix,
    reminderDay = reminderDay,
    iconKey = iconKey,
    colorKey = colorKey,
)

internal fun EntryEntity.toDomain() = Entry(
    id = id,
    title = title,
    ownerId = ownerId,
    categoryId = categoryId,
    folderId = folderId,
    docDate = docDay?.let(LocalDate::ofEpochDay),
    expiryDate = expiryDay?.let(LocalDate::ofEpochDay),
    note = note,
    pinned = pinned,
    archived = archived,
    lastReminderThreshold = lastReminderThreshold,
    createdAt = Instant.ofEpochMilli(createdAt),
    updatedAt = Instant.ofEpochMilli(updatedAt),
    amountMinor = amountMinor,
)

internal fun Entry.toEntity() = EntryEntity(
    id = id,
    title = title,
    ownerId = ownerId,
    categoryId = categoryId,
    folderId = folderId,
    docDay = docDate?.toEpochDay(),
    expiryDay = expiryDate?.toEpochDay(),
    note = note,
    pinned = pinned,
    archived = archived,
    lastReminderThreshold = lastReminderThreshold,
    createdAt = createdAt.toEpochMilli(),
    updatedAt = updatedAt.toEpochMilli(),
    amountMinor = amountMinor,
)

internal fun EntryFileEntity.toDomain() = EntryFile(
    id = id,
    entryId = entryId,
    position = position,
    label = label,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    createdAt = Instant.ofEpochMilli(createdAt),
    driveFileId = driveFileId,
    synced = synced,
)

internal fun EntryFile.toEntity() = EntryFileEntity(
    id = id,
    entryId = entryId,
    position = position,
    label = label,
    mimeType = mimeType,
    sizeBytes = sizeBytes,
    createdAt = createdAt.toEpochMilli(),
    driveFileId = driveFileId,
    synced = synced,
)

internal fun EntrySummaryRow.toDomain() = EntrySummary(
    entry = entry.toDomain(),
    categoryName = categoryName,
    categoryIconKey = categoryIconKey,
    categoryColorKey = categoryColorKey,
    ownerName = ownerName,
    folderName = folderName,
    fileCount = fileCount,
    coverFileId = coverFileId,
    coverMimeType = coverMimeType,
)
