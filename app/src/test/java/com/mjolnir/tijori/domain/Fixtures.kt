package com.mjolnir.tijori.domain

import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.Person
import java.time.Instant

fun category(
    id: String = "c1",
    name: String = "Custom",
    keepsOne: Boolean = false,
    isDefault: Boolean = false,
    isFallback: Boolean = false,
) = Category(id, name, "icon", "color", keepsOne, isDefault, isFallback, hidden = false, sortOrder = 0)

fun person(id: String = "p1", isMe: Boolean = false) = Person(id, "Name", isMe, 0)

fun entry(ownerId: String = "p1", archived: Boolean = false) = Entry(
    id = "e", title = "t", ownerId = ownerId, categoryId = "c1", folderId = null,
    docDate = null, expiryDate = null, note = "", pinned = false, archived = archived,
    lastReminderThreshold = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
)
