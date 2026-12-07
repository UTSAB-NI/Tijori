package com.mjolnir.tijori.data.vault

import com.mjolnir.tijori.data.vault.entity.EntryEntity
import com.mjolnir.tijori.data.vault.entity.EntryFileEntity
import com.mjolnir.tijori.data.vault.entity.EntrySummaryRow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class MappersTest {
    private fun entity(docDay: Long? = 19000, expiryDay: Long? = 20000) = EntryEntity(
        id = "e1", title = "T", ownerId = "o", categoryId = "c", folderId = null,
        docDay = docDay, expiryDay = expiryDay, note = "n", pinned = true, archived = false,
        lastReminderThreshold = 7, createdAt = 1_000, updatedAt = 2_000,
    )

    @Test fun epochDaysMapToLocalDates() {
        val e = entity().toDomain()
        assertEquals(LocalDate.ofEpochDay(19000), e.docDate)
        assertEquals(LocalDate.ofEpochDay(20000), e.expiryDate)
        assertEquals(Instant.ofEpochMilli(2_000), e.updatedAt)
        assertEquals(7, e.lastReminderThreshold)
    }

    @Test fun nullDatesAndFolderStayNull() {
        val e = entity(docDay = null, expiryDay = null).toDomain()
        assertNull(e.docDate)
        assertNull(e.expiryDate)
        assertNull(e.folderId)
    }

    @Test fun entryRoundTrips() {
        val original = entity()
        assertEquals(original, original.toDomain().toEntity())
        val noDates = entity(null, null)
        assertEquals(noDates, noDates.toDomain().toEntity())
    }

    @Test fun datesDoNotShiftAtEpochBoundaries() {
        val d = LocalDate.of(2024, 2, 29)
        assertEquals(d, LocalDate.ofEpochDay(d.toEpochDay()))
        assertEquals(LocalDate.of(1969, 12, 31), LocalDate.ofEpochDay(-1))
    }

    @Test fun fileRoundTripKeepsSyncFieldsAndNullLabel() {
        val f = EntryFileEntity("f", "e", 2, null, "image/jpeg", 10, 5, "drv", true)
        val d = f.toDomain()
        assertNull(d.label)
        assertEquals("drv", d.driveFileId)
        assertTrue(d.synced)
        assertEquals(f, d.toEntity())
        assertFalse(f.copy(synced = false, driveFileId = null).toDomain().synced)
    }

    @Test fun listMappingPreservesOrder() {
        val files = listOf(2, 0, 1).map { EntryFileEntity("f$it", "e", it, null, "m", 1, 1, null, false) }
        assertEquals(listOf(2, 0, 1), files.map { it.toDomain().position })
    }

    @Test fun summaryRowMapsAggregates() {
        val s = EntrySummaryRow(entity(), "Cat", "i", "c", "Owner", null, 3, "cover", "application/pdf").toDomain()
        assertEquals("Cat", s.categoryName)
        assertNull(s.folderName)
        assertEquals(3, s.fileCount)
        assertEquals("cover", s.coverFileId)
        assertEquals("application/pdf", s.coverMimeType)
        assertEquals("e1", s.entry.id)
    }
}
