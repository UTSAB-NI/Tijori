package com.mjolnir.tijori.ui.entries

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntrySummary
import com.mjolnir.tijori.domain.model.Person
import java.time.Instant
import java.time.LocalDate

internal val TODAY: LocalDate = LocalDate.of(2026, 12, 2)

internal fun cat(
    id: String,
    hidden: Boolean = false,
    fallback: Boolean = false,
    order: Int = 0,
) = Category(id, "Cat $id", "info", "primary", false, false, fallback, hidden, order)

internal fun person(id: String, order: Int = 0, isMe: Boolean = false) = Person(id, "Person $id", isMe, order)

@Suppress("LongParameterList")
internal fun summary(
    id: String,
    categoryId: String = "c1",
    ownerId: String = "p1",
    folderId: String? = null,
    expiry: LocalDate? = null,
    archived: Boolean = false,
    pinned: Boolean = false,
    files: Int = 1,
) = EntrySummary(
    entry = Entry(
        id = id,
        title = "Title $id",
        ownerId = ownerId,
        categoryId = categoryId,
        folderId = folderId,
        docDate = null,
        expiryDate = expiry,
        note = "",
        pinned = pinned,
        archived = archived,
        lastReminderThreshold = null,
        createdAt = Instant.EPOCH,
        updatedAt = Instant.EPOCH,
    ),
    categoryName = "Cat $categoryId",
    categoryIconKey = "info",
    categoryColorKey = "primary",
    ownerName = "Person $ownerId",
    folderName = folderId?.let { "Folder $it" },
    fileCount = files,
    coverFileId = null,
)
