package com.mjolnir.tijori.ui.entries.detail

import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.EntrySummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class DetailStateTest {
    private val today = LocalDate.of(2026, 1, 10)

    private fun entry(
        pinned: Boolean = false,
        archived: Boolean = false,
        docDate: LocalDate? = null,
        expiry: LocalDate? = null,
        note: String = "",
    ) = Entry(
        id = "e1", title = "Passport", ownerId = "p1", categoryId = "c1", folderId = null,
        docDate = docDate, expiryDate = expiry, note = note, pinned = pinned, archived = archived,
        lastReminderThreshold = null, createdAt = Instant.EPOCH, updatedAt = Instant.EPOCH,
    )

    private fun summary(entry: Entry, folder: String? = null) = EntrySummary(
        entry = entry, categoryName = "ID", categoryIconKey = "info", categoryColorKey = "primary",
        ownerName = "Sam", folderName = folder, fileCount = 2, coverFileId = "f1",
    )

    private fun file(label: String?) = EntryFile("f", "e1", 0, label, "image/jpeg", 1, Instant.EPOCH, null, false)

    private fun rows(s: EntrySummary) = metadataRows(s, today) { it.toString() }

    @Test
    fun selectedIndexClampsToFileRange() {
        assertEquals(0, clampSelectedIndex(-3, 4))
        assertEquals(2, clampSelectedIndex(2, 4))
        assertEquals(3, clampSelectedIndex(9, 4))
        assertEquals(0, clampSelectedIndex(5, 0))
    }

    @Test
    fun shareIsDisabledWhileLoading() {
        assertFalse(canShareFile(entryLoaded = false, viewerLoading = false, fileCount = 2))
        assertFalse(canShareFile(entryLoaded = true, viewerLoading = true, fileCount = 2))
        assertFalse(canShareFile(entryLoaded = true, viewerLoading = false, fileCount = 0))
        assertTrue(canShareFile(entryLoaded = true, viewerLoading = false, fileCount = 1))
    }

    @Test
    fun pinAndArchiveMapToRepositoryCalls() {
        assertEquals(EntryMutation.SetPinned("e1", true), pinMutation(entry(pinned = false)))
        assertEquals(EntryMutation.SetPinned("e1", false), pinMutation(entry(pinned = true)))
        assertEquals(EntryMutation.SetArchived("e1", true), archiveMutation(entry(archived = false)))
        assertEquals(EntryMutation.SetArchived("e1", false), archiveMutation(entry(archived = true)))
    }

    @Test
    fun exportNeedsAtLeastOneFileAndNoRunningExport() {
        assertFalse(canExportPdf(0, exporting = false))
        assertTrue(canExportPdf(1, exporting = false))
        assertFalse(canExportPdf(3, exporting = true))
    }

    @Test
    fun tabLabelFallsBackToFileNumber() {
        assertEquals("Front", fileTabLabel(file("Front"), 0))
        assertEquals("File 2", fileTabLabel(file(null), 1))
        assertEquals("File 3", fileTabLabel(file("  "), 2))
    }

    @Test
    fun metadataListsAllFieldsAndOmitsEmptyNote() {
        val result = rows(summary(entry(docDate = LocalDate.of(2020, 5, 1), expiry = LocalDate.of(2026, 1, 15)), "Travel"))
        assertEquals(
            listOf(
                MetaRow("Owner", "Sam"),
                MetaRow("Category", "ID"),
                MetaRow("Folder", "Travel"),
                MetaRow("Document date", "2020-05-01"),
                MetaRow("Expiry", "2026-01-15 (Expires in 5 days)"),
            ),
            result,
        )
    }

    @Test
    fun metadataShowsNoteWhenPresentAndPlaceholdersWhenEmpty() {
        val result = rows(summary(entry(note = "Renew in June")))
        assertEquals(MetaRow("Note", "Renew in June"), result.last())
        assertEquals("None", result.first { it.label == "Folder" }.value)
        assertEquals("Not set", result.first { it.label == "Expiry" }.value)
        assertEquals("Owner, Sam", result.first().description)
    }

    @Test
    fun downloadOptionsFollowTheFiles() {
        assertEquals(DownloadOptions(file = true, all = false, asPdf = false), downloadOptions(1, selectedIsPdf = true))
        assertEquals(DownloadOptions(file = true, all = false, asPdf = true), downloadOptions(1, selectedIsPdf = false))
        assertEquals(DownloadOptions(file = true, all = true, asPdf = true), downloadOptions(3, selectedIsPdf = false))
        assertEquals(DownloadOptions(file = false, all = false, asPdf = false), downloadOptions(0, selectedIsPdf = false))
    }
}
