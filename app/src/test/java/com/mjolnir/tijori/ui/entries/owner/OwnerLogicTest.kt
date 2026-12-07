package com.mjolnir.tijori.ui.entries.owner

import com.mjolnir.tijori.ui.entries.TODAY
import com.mjolnir.tijori.ui.entries.summary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnerLogicTest {
    private val entries = listOf(
        summary("1", folderId = "fb"),
        summary("2", folderId = "fa"),
        summary("3", folderId = "fb"),
        summary("4"),
    )

    @Test
    fun foldersAreDerivedFromEntriesDistinctAndSorted() {
        assertEquals(listOf("fa", "fb"), folderChips(entries).map { it.id })
        assertEquals("Folder fa", folderChips(entries).first().name)
    }

    @Test
    fun noFoldersMeansNoChips() {
        assertTrue(folderChips(listOf(summary("1"))).isEmpty())
    }

    @Test
    fun allShowsEveryEntryIncludingFolderless() {
        val listing = ownerListing(entries, null, TODAY)
        assertEquals(listOf("1", "2", "3", "4"), listing.rows.map { it.id })
        assertNull(listing.selectedFolderId)
    }

    @Test
    fun folderSelectionFiltersRows() {
        val listing = ownerListing(entries, "fb", TODAY)
        assertEquals("fb", listing.selectedFolderId)
        assertEquals(listOf("1", "3"), listing.rows.map { it.id })
    }

    @Test
    fun selectedFolderThatNoLongerExistsFallsBackToAll() {
        val listing = ownerListing(listOf(summary("1"), summary("2", folderId = "fa")), "gone", TODAY)
        assertNull(listing.selectedFolderId)
        assertEquals(2, listing.rows.size)
    }

    @Test
    fun archivedEntriesGetTheirOwnFolderSet() {
        // The repository returns only archived entries in archived mode; chips follow whatever is passed in.
        val archived = listOf(summary("9", folderId = "fz", archived = true))
        val listing = ownerListing(archived, "fa", TODAY)
        assertEquals(listOf("fz"), listing.folderChips.map { it.id })
        assertNull(listing.selectedFolderId)
        assertEquals(listOf("9"), listing.rows.map { it.id })
    }

    @Test
    fun rowsCarryFolderFilesAndPinned() {
        val row = ownerListing(listOf(summary("1", folderId = "fa", files = 2, pinned = true)), null, TODAY).rows.single()
        assertEquals("Folder fa", row.folderName)
        assertEquals("2 files", row.fileCountLabel)
        assertTrue(row.pinned)
    }

    @Test
    fun emptyEntriesGiveEmptyListing() {
        val listing = ownerListing(emptyList(), "fa", TODAY)
        assertTrue(listing.rows.isEmpty() && listing.folderChips.isEmpty())
    }
}

class OwnerFolderStepTest {
    private val entries = listOf(
        summary("1", folderId = "fb"),
        summary("2", folderId = "fa", expiry = TODAY.minusDays(1)),
        summary("3", folderId = "fb", expiry = TODAY.plusDays(5)),
        summary("4"),
    )

    @Test
    fun foldersAreCardsByNameWithNoFolderLast() {
        val groups = folderGroups(entries, TODAY)
        assertEquals(listOf("fa", "fb", NO_FOLDER_KEY), groups.map { it.key })
        assertEquals(listOf(1, 2, 1), groups.map { it.count })
        assertEquals("No folder", groups.last().name)
        assertEquals(1, groups[0].expiredCount)
        assertEquals(1, groups[1].expiringCount)
    }

    @Test
    fun noLooseDocumentsMeansNoNoFolderCard() {
        val groups = folderGroups(listOf(summary("1", folderId = "fa")), TODAY)
        assertEquals(listOf("fa"), groups.map { it.key })
    }

    @Test
    fun groupedCategoryShowsCardsNotRows() {
        val view = ownerView(entries, null, TODAY, folderKey = null, archived = false)
        assertTrue(view.grouped)
        assertTrue(view.rows.isEmpty())
        assertEquals(3, view.folderGroups.size)
    }

    @Test
    fun folderRouteListsOnlyThatFolder() {
        val view = ownerView(entries, null, TODAY, folderKey = "fb", archived = false)
        assertEquals(listOf("1", "3"), view.rows.map { it.id })
        assertTrue(!view.grouped)
    }

    @Test
    fun noFolderRouteListsFolderlessOnly() {
        val view = ownerView(entries, null, TODAY, folderKey = NO_FOLDER_KEY, archived = false)
        assertEquals(listOf("4"), view.rows.map { it.id })
    }

    @Test
    fun archivedModeIsFlatEvenInGroupedCategory() {
        val view = ownerView(entries, null, TODAY, folderKey = null, archived = true)
        assertTrue(!view.grouped)
        assertEquals(4, view.rows.size)
    }

    @Test
    fun ownerWithoutFoldersKeepsFlatList() {
        val view = ownerView(listOf(summary("1"), summary("2")), null, TODAY, folderKey = null, archived = false)
        assertEquals(listOf("1", "2"), view.rows.map { it.id })
        assertTrue(!view.grouped)
    }

    @Test
    fun groupedCategoryWithoutAnyFolderShowsDocumentsDirectly() {
        val loose = listOf(summary("1"), summary("2"))
        val view = ownerView(loose, null, TODAY, folderKey = null, archived = false)
        assertTrue(!view.grouped)
        assertEquals(listOf("1", "2"), view.rows.map { it.id })
    }

    @Test
    fun singleDocumentOpensDirectly() {
        val listing = ownerView(listOf(summary("1")), null, TODAY, folderKey = null, archived = false)
        assertEquals("1", singleDocumentToOpen(listing, null, archived = false))
    }

    @Test
    fun noShortcutForSeveralDocumentsFoldersOrArchive() {
        val two = ownerView(listOf(summary("1"), summary("2")), null, TODAY, folderKey = null, archived = false)
        assertNull(singleDocumentToOpen(two, null, archived = false))
        val one = ownerView(listOf(summary("1")), null, TODAY, folderKey = null, archived = false)
        assertNull(singleDocumentToOpen(one, "fa", archived = false)) // inside a folder route
        assertNull(singleDocumentToOpen(one, null, archived = true))
        val folders = ownerView(listOf(summary("1", folderId = "fa")), null, TODAY, folderKey = null, archived = false)
        assertNull(singleDocumentToOpen(folders, null, archived = false)) // folder cards, not a list
    }
}

class GalleryControlsTest {
    @Test fun sizeButtonCyclesTwoOneThree() {
        assertEquals(1, nextColumns(2))
        assertEquals(3, nextColumns(1))
        assertEquals(2, nextColumns(3))
    }

    @Test fun biggerGridsLoadSmallerPreviews() {
        assertTrue(thumbnailSizeFor(1) > thumbnailSizeFor(2))
        assertTrue(thumbnailSizeFor(2) > thumbnailSizeFor(3))
    }

    @Test fun pinchChangesColumnsWithinOneToThree() {
        assertEquals(1, columnsAfterPinch(2, 1.5f))
        assertEquals(3, columnsAfterPinch(2, 0.6f))
        assertNull(columnsAfterPinch(1, 2f))
        assertNull(columnsAfterPinch(3, 0.5f))
        assertNull(columnsAfterPinch(2, 1.1f))
    }

    @Test fun pickingKeepsTheTwoMostRecentAndTapAgainRemoves() {
        assertEquals(listOf("a"), emptyList<String>().toggled("a"))
        assertEquals(listOf("a", "b"), listOf("a").toggled("b"))
        assertEquals(listOf("b", "c"), listOf("a", "b").toggled("c"))
        assertEquals(listOf("b"), listOf("a", "b").toggled("a"))
    }
}
