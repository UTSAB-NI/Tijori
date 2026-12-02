package com.mjolnir.tijori.ui.entries.home

import com.mjolnir.tijori.ui.entries.TODAY
import com.mjolnir.tijori.ui.entries.cat
import com.mjolnir.tijori.ui.entries.shared.ExpiryTone
import com.mjolnir.tijori.ui.entries.summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeLogicTest {
    private val categories = listOf(cat("a"), cat("b", hidden = true), cat("c"))

    @Test
    fun countsPerCategoryAndHiddenCategoriesAreExcluded() {
        val entries = listOf(
            summary("1", categoryId = "a"),
            summary("2", categoryId = "a"),
            summary("3", categoryId = "b"),
            summary("4", categoryId = "c"),
        )
        val tiles = categoryTiles(categories, entries, TODAY)
        assertEquals(listOf("a", "c"), tiles.map { it.id })
        assertEquals(listOf(2, 1), tiles.map { it.count })
    }

    @Test
    fun emptyCategoryStillGetsATile() {
        val tiles = categoryTiles(categories, emptyList(), TODAY)
        assertEquals(listOf("a", "c"), tiles.map { it.id })
        assertTrue(tiles.all { it.count == 0 && it.expiringCount == 0 })
    }

    @Test
    fun archivedEntriesAreNotCounted() {
        val tiles = categoryTiles(categories, listOf(summary("1", categoryId = "a", archived = true)), TODAY)
        assertEquals(0, tiles.first { it.id == "a" }.count)
    }

    @Test
    fun expiringCountIncludesExpiredAndWithin30DaysOnly() {
        val entries = listOf(
            summary("expired", categoryId = "a", expiry = TODAY.minusDays(3)),
            summary("today", categoryId = "a", expiry = TODAY),
            summary("day30", categoryId = "a", expiry = TODAY.plusDays(30)),
            summary("day31", categoryId = "a", expiry = TODAY.plusDays(31)),
            summary("none", categoryId = "a"),
        )
        val tile = categoryTiles(categories, entries, TODAY).first { it.id == "a" }
        assertEquals(5, tile.count)
        assertEquals(3, tile.expiringCount)
    }

    @Test
    fun tileKeepsCategoryAppearance() {
        val tile = categoryTiles(listOf(cat("a")), emptyList(), TODAY).single()
        assertEquals("Cat a", tile.name)
        assertEquals("info", tile.iconKey)
        assertEquals("primary", tile.colorKey)
    }

    @Test
    fun searchRowsCarryTitleCategoryOwnerAndExpiry() {
        val rows = searchRows(
            listOf(summary("1", categoryId = "a", ownerId = "p2", expiry = TODAY.plusDays(5), pinned = true, files = 2)),
            TODAY,
        )
        val row = rows.single()
        assertEquals("1", row.id)
        assertEquals("Title 1", row.title)
        assertEquals("Cat a", row.categoryName)
        assertEquals("Person p2", row.ownerName)
        assertEquals("Expires in 5 days", row.expiryLabel)
        assertEquals(ExpiryTone.Soon, row.expiryTone)
        assertEquals("2 files", row.fileCountLabel)
        assertTrue(row.pinned)
    }

    @Test
    fun searchRowWithoutExpiryHasNoBadge() {
        val row = searchRows(listOf(summary("1")), TODAY).single()
        assertNull(row.expiryLabel)
        assertEquals(ExpiryTone.None, row.expiryTone)
        assertEquals("1 file", row.fileCountLabel)
        assertFalse(row.pinned)
    }

    @Test
    fun stateKnowsSearchingAndEmptyVault() {
        val empty = EntriesHomeUiState(tiles = categoryTiles(categories, emptyList(), TODAY))
        assertTrue(empty.isVaultEmpty)
        assertFalse(EntriesHomeUiState().isVaultEmpty) // still loading
        assertFalse(EntriesHomeUiState(query = "  ").isSearching)
        assertTrue(EntriesHomeUiState(query = "pass").isSearching)
        val filled = EntriesHomeUiState(tiles = categoryTiles(categories, listOf(summary("1", categoryId = "a")), TODAY))
        assertFalse(filled.isVaultEmpty)
    }
}
