package com.mjolnir.tijori.data.vault.backup

import com.mjolnir.tijori.data.remote.drive.FileHeader
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertThrows
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class CatalogCodecTest {

    private val persons = listOf(Person("person_me", "Me", true, 0), Person("p2", "Zoë", false, 1))
    private val categories = (0..5).map { Category("c$it", "Cat $it", "star", "blue", it == 0, true, it == 5, it == 3, it) } +
        Category("custom", "Réparations 🛵", "build", "teal", false, false, false, false, 6)
    private val folders = listOf(Folder("f1", "Scooter"), Folder("f2", "Maison"))

    private fun file(entryId: String, i: Int, label: String? = "p$i") = EntryFile(
        id = "$entryId-file$i", entryId = entryId, position = i, label = label,
        mimeType = if (i % 2 == 0) "image/jpeg" else "application/pdf",
        sizeBytes = 1000L + i, createdAt = Instant.ofEpochMilli(1_700_000_000_000L + i),
        driveFileId = null, synced = false,
    )

    private fun entry(id: String, title: String, folder: String?, doc: LocalDate?, exp: LocalDate?) = Entry(
        id = id, title = title, ownerId = "p2", categoryId = "custom", folderId = folder,
        docDate = doc, expiryDate = exp, note = "note\nligne 2", pinned = id == "e1", archived = id == "e3",
        lastReminderThreshold = if (exp != null) 7 else null,
        createdAt = Instant.ofEpochMilli(1_700_000_000_000L), updatedAt = Instant.ofEpochMilli(1_700_000_500_000L),
    )

    private val snapshot = CatalogSnapshot(
        persons, categories, folders,
        listOf(
            CatalogEntry(entry("e1", "Permis de conduire é", "f1", LocalDate.of(2020, 1, 2), LocalDate.of(2030, 1, 2)), listOf(file("e1", 0))),
            CatalogEntry(entry("e2", "Passeport 護照", null, null, null), (0..1).map { file("e2", it) }),
            CatalogEntry(entry("e3", "Dossier", "f2", null, LocalDate.of(2027, 5, 5)), (0..19).map { file("e3", it, null) }),
        ),
    )

    @Test
    fun roundTrip() {
        assertEquals(snapshot, CatalogCodec.decode(CatalogCodec.encode(snapshot)))
    }

    @Test
    fun fieldsValuesAmountAndFolderLookRoundTrip() {
        val withFields = snapshot.copy(
            folders = listOf(Folder("f1", "Scooter", "Service {date}", 5, "star", "primary_container"), Folder("f2", "Maison")),
            categoryFields = listOf(
                com.mjolnir.tijori.domain.model.CategoryField("fld1", "custom", "Licence number", com.mjolnir.tijori.domain.model.FieldKind.Number, 0),
                com.mjolnir.tijori.domain.model.CategoryField("fld2", "custom", "Valid until", com.mjolnir.tijori.domain.model.FieldKind.Date, 1),
            ),
            entries = snapshot.entries.mapIndexed { i, e ->
                if (i == 0) {
                    e.copy(
                        entry = e.entry.copy(amountMinor = 125_050),
                        fieldValues = mapOf("fld1" to "MH12 1234", "fld2" to "2030-01-02"),
                    )
                } else e
            },
        )
        assertEquals(withFields, CatalogCodec.decode(CatalogCodec.encode(withFields)))
    }

    @Test
    fun sensitivity_changedFieldBreaksEquality() {
        val changed = snapshot.copy(
            entries = snapshot.entries.mapIndexed { i, e ->
                if (i == 1) e.copy(entry = e.entry.copy(title = "Passeport 護照!")) else e
            },
        )
        assertNotEquals(snapshot, CatalogCodec.decode(CatalogCodec.encode(changed)))
    }

    @Test
    fun rejectsOtherVersion() {
        val text = String(CatalogCodec.encode(snapshot)).replaceFirst("\"v\":1", "\"v\":2")
        assertThrows(CatalogFormatException::class.java) { CatalogCodec.decode(text.toByteArray()) }
    }

    @Test
    fun rejectsGarbage() {
        assertThrows(CatalogFormatException::class.java) { CatalogCodec.decode("nope".toByteArray()) }
    }

    @Test
    fun rejectsMissingReferences() {
        fun withEntry(f: (Entry) -> Entry) = snapshot.copy(
            entries = snapshot.entries.mapIndexed { i, e -> if (i == 0) e.copy(entry = f(e.entry)) else e },
        )
        listOf(
            withEntry { it.copy(categoryId = "gone") },
            withEntry { it.copy(ownerId = "gone") },
            withEntry { it.copy(folderId = "gone") },
        ).forEach { bad ->
            assertThrows(CatalogFormatException::class.java) { CatalogCodec.decode(CatalogCodec.encode(bad)) }
        }
    }

    @Test
    fun ordersFilesByPosition() {
        val e = snapshot.entries[1]
        val shuffled = snapshot.copy(entries = listOf(e.copy(files = e.files.reversed())))
        val decoded = CatalogCodec.decode(CatalogCodec.encode(shuffled))
        assertEquals(listOf(0, 1), decoded.entries[0].files.map { it.position })
    }

    @Test
    fun headerRoundTrip() {
        val h = FileHeader(fileId = "f", entryId = "e", label = "Front", mimeType = "image/jpeg", sizeBytes = 42)
        assertEquals(h, CatalogCodec.decodeHeader(CatalogCodec.encodeHeader(h)))
        val noLabel = h.copy(label = null)
        assertEquals(noLabel, CatalogCodec.decodeHeader(CatalogCodec.encodeHeader(noLabel)))
    }
}
