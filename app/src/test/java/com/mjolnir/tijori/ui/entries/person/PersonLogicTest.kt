package com.mjolnir.tijori.ui.entries.person

import com.mjolnir.tijori.ui.entries.TODAY
import com.mjolnir.tijori.ui.entries.cat
import com.mjolnir.tijori.ui.entries.summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonLogicTest {
    private val categories = listOf(cat("a", order = 0), cat("b", order = 1, hidden = true), cat("c", order = 2))

    @Test
    fun onlyThisOwnersCategoriesInCategoryOrder() {
        val entries = listOf(
            summary("1", categoryId = "c", ownerId = "me"),
            summary("2", categoryId = "a", ownerId = "me"),
            summary("3", categoryId = "a", ownerId = "dad"),
        )
        val groups = personCategoryGroups(entries, "me", categories, TODAY)
        assertEquals(listOf("a", "c"), groups.map { it.categoryId })
        assertEquals(listOf(1, 1), groups.map { it.count })
    }

    @Test
    fun hiddenCategoryWithDocumentsIsStillListed() {
        val groups = personCategoryGroups(listOf(summary("1", categoryId = "b", ownerId = "me")), "me", categories, TODAY)
        assertEquals(listOf("b"), groups.map { it.categoryId })
    }

    @Test
    fun archivedOnlyCategoryShowsZeroActiveAndArchivedCount() {
        val groups = personCategoryGroups(
            listOf(summary("1", categoryId = "a", ownerId = "me", archived = true)), "me", categories, TODAY,
        )
        val g = groups.single()
        assertEquals(0, g.count)
        assertEquals(1, g.archivedCount)
        assertEquals("0 documents · 1 archived", g.countText)
    }

    @Test
    fun expiringCountsActiveEntriesOnly() {
        val entries = listOf(
            summary("1", categoryId = "a", ownerId = "me", expiry = TODAY.plusDays(3)),
            summary("2", categoryId = "a", ownerId = "me", expiry = TODAY.minusDays(1), archived = true),
            summary("3", categoryId = "a", ownerId = "me"),
        )
        val g = personCategoryGroups(entries, "me", categories, TODAY).single()
        assertEquals(1, g.expiringCount)
        assertEquals(0, g.expiredCount)
    }

    @Test
    fun ownerWithNoEntriesHasNoGroups() {
        assertTrue(personCategoryGroups(emptyList(), "me", categories, TODAY).isEmpty())
    }
}
