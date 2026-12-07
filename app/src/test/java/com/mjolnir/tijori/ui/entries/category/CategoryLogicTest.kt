package com.mjolnir.tijori.ui.entries.category

import com.mjolnir.tijori.ui.entries.TODAY
import com.mjolnir.tijori.ui.entries.person
import com.mjolnir.tijori.ui.entries.summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryLogicTest {
    private val people = listOf(person("me", order = 0, isMe = true), person("dad", order = 1))

    @Test
    fun groupsByOwnerWithCounts() {
        val entries = listOf(
            summary("1", ownerId = "dad"),
            summary("2", ownerId = "me"),
            summary("3", ownerId = "dad"),
        )
        val groups = ownerGroups(entries, "c1", people, TODAY)
        assertEquals(listOf("me", "dad"), groups.map { it.ownerId }) // person sort order
        assertEquals(listOf(1, 2), groups.map { it.count })
        assertEquals("Person dad", groups[1].name)
    }

    @Test
    fun singleOwnerStillProducesOneRow() {
        val groups = ownerGroups(listOf(summary("1", ownerId = "me")), "c1", people, TODAY)
        assertEquals(1, groups.size)
    }

    @Test
    fun otherCategoriesAreIgnored() {
        assertTrue(ownerGroups(listOf(summary("1", categoryId = "c2", ownerId = "me")), "c1", people, TODAY).isEmpty())
    }

    @Test
    fun archivedOnlyOwnerIsListedWithZeroActive() {
        val entries = listOf(summary("1", ownerId = "dad", archived = true, expiry = TODAY.minusDays(1)))
        val group = ownerGroups(entries, "c1", people, TODAY).single()
        assertEquals("dad", group.ownerId)
        assertEquals(0, group.count)
        assertEquals(0, group.expiringCount)
        assertEquals(1, group.archivedCount)
        assertEquals("0 documents · 1 archived", group.countText)
    }

    @Test
    fun activeAndArchivedAreCountedSeparately() {
        val entries = listOf(
            summary("1", ownerId = "me"),
            summary("2", ownerId = "me"),
            summary("3", ownerId = "me", archived = true),
            summary("4", ownerId = "dad"),
        )
        val groups = ownerGroups(entries, "c1", people, TODAY).associateBy { it.ownerId }
        assertEquals("2 documents · 1 archived", groups.getValue("me").countText)
        assertEquals("1 document", groups.getValue("dad").countText)
    }

    @Test
    fun ownersWithoutDocumentsAreNotListed() {
        val groups = ownerGroups(listOf(summary("1", ownerId = "me")), "c1", people, TODAY)
        assertEquals(listOf("me"), groups.map { it.ownerId })
    }

    @Test
    fun expiringCountPerOwner() {
        val entries = listOf(
            summary("1", ownerId = "me", expiry = TODAY.minusDays(1)),
            summary("2", ownerId = "me", expiry = TODAY.plusDays(100)),
            summary("3", ownerId = "dad", expiry = TODAY.plusDays(10)),
        )
        val groups = ownerGroups(entries, "c1", people, TODAY).associateBy { it.ownerId }
        assertEquals(0, groups.getValue("me").expiringCount)
        assertEquals(1, groups.getValue("me").expiredCount)
        assertEquals(1, groups.getValue("dad").expiringCount)
    }

    @Test
    fun unknownOwnersComeLastByName() {
        val entries = listOf(summary("1", ownerId = "zed"), summary("2", ownerId = "amy"), summary("3", ownerId = "me"))
        assertEquals(listOf("me", "amy", "zed"), ownerGroups(entries, "c1", people, TODAY).map { it.ownerId })
    }
}
