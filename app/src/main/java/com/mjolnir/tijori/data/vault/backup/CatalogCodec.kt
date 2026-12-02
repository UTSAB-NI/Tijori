package com.mjolnir.tijori.data.vault.backup

import com.mjolnir.tijori.domain.model.FieldKind
import com.mjolnir.tijori.domain.model.CategoryField
import com.mjolnir.tijori.data.remote.drive.CatalogCategoryField
import com.mjolnir.tijori.data.remote.drive.CatalogCategory
import com.mjolnir.tijori.data.remote.drive.CatalogDoc
import com.mjolnir.tijori.data.remote.drive.CatalogEntryDoc
import com.mjolnir.tijori.data.remote.drive.CatalogFileDoc
import com.mjolnir.tijori.data.remote.drive.CatalogFolder
import com.mjolnir.tijori.data.remote.drive.CatalogPerson
import com.mjolnir.tijori.data.remote.drive.FileHeader
import com.mjolnir.tijori.domain.model.Category
import com.mjolnir.tijori.domain.model.Entry
import com.mjolnir.tijori.domain.model.EntryFile
import com.mjolnir.tijori.domain.model.Folder
import com.mjolnir.tijori.domain.model.Person
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.time.Instant
import java.time.LocalDate

/** An entry together with its ordered files, as stored in the catalog. */
data class CatalogEntry(
    val entry: Entry,
    val files: List<EntryFile>,
    val fieldValues: Map<String, String> = emptyMap(),
)

/** Everything the catalog carries. Device-local file sync state is not part of it. */
data class CatalogSnapshot(
    val persons: List<Person>,
    val categories: List<Category>,
    val folders: List<Folder>,
    val entries: List<CatalogEntry>,
    val categoryFields: List<CategoryField> = emptyList(),
)

/** The catalog or a file header is malformed, of an unknown version, or inconsistent. */
class CatalogFormatException(message: String) : Exception(message)

/**
 * Pure (de)serialization of the backup v1 catalog and file headers. Messages never contain
 * names, titles or other user content.
 */
object CatalogCodec {
    const val VERSION = 1
    const val CATALOG_AAD = "catalog-v1"
    const val MAX_FILES_PER_ENTRY = 20

    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun encode(snapshot: CatalogSnapshot): ByteArray =
        json.encodeToString(CatalogDoc.serializer(), snapshot.toDoc()).toByteArray()

    /** Throws [CatalogFormatException] on any malformed or inconsistent input. */
    fun decode(bytes: ByteArray): CatalogSnapshot {
        val doc = try {
            json.decodeFromString(CatalogDoc.serializer(), String(bytes))
        } catch (e: SerializationException) {
            throw CatalogFormatException("Catalog is not readable")
        } catch (e: IllegalArgumentException) {
            throw CatalogFormatException("Catalog is not readable")
        }
        if (doc.v != VERSION) throw CatalogFormatException("Unsupported catalog version")
        return doc.validatedSnapshot()
    }

    fun encodeHeader(header: FileHeader): ByteArray =
        json.encodeToString(FileHeader.serializer(), header).toByteArray()

    fun decodeHeader(bytes: ByteArray): FileHeader {
        val header = try {
            json.decodeFromString(FileHeader.serializer(), String(bytes))
        } catch (e: SerializationException) {
            throw CatalogFormatException("Header is not readable")
        } catch (e: IllegalArgumentException) {
            throw CatalogFormatException("Header is not readable")
        }
        if (header.v != VERSION) throw CatalogFormatException("Unsupported header version")
        return header
    }

    private fun CatalogSnapshot.toDoc() = CatalogDoc(
        v = VERSION,
        persons = persons.map { CatalogPerson(it.id, it.name, it.isMe, it.sortOrder) },
        categories = categories.map {
            CatalogCategory(
                it.id, it.name, it.iconKey, it.colorKey, it.keepsOne,
                it.isDefault, it.isFallback, it.hidden, it.sortOrder, it.groupByFolder, it.namePrefix,
            )
        },
        folders = folders.map { CatalogFolder(it.id, it.name, it.namePrefix, it.reminderDay, it.iconKey, it.colorKey) },
        categoryFields = categoryFields.map { CatalogCategoryField(it.id, it.categoryId, it.label, it.kind.name, it.sortOrder) },
        entries = entries.map { (e, files, fieldValues) ->
            CatalogEntryDoc(
                id = e.id,
                title = e.title,
                ownerId = e.ownerId,
                categoryId = e.categoryId,
                folderId = e.folderId,
                docDateEpochDay = e.docDate?.toEpochDay(),
                expiryEpochDay = e.expiryDate?.toEpochDay(),
                note = e.note,
                pinned = e.pinned,
                archived = e.archived,
                lastReminderThreshold = e.lastReminderThreshold,
                createdAt = e.createdAt.toEpochMilli(),
                updatedAt = e.updatedAt.toEpochMilli(),
                amountMinor = e.amountMinor,
                fieldValues = fieldValues,
                files = files.map {
                    CatalogFileDoc(it.id, it.position, it.label, it.mimeType, it.sizeBytes, it.createdAt.toEpochMilli())
                },
            )
        },
    )

    private fun CatalogDoc.validatedSnapshot(): CatalogSnapshot {
        val personIds = persons.map { it.id }.toSet()
        val categoryIds = categories.map { it.id }.toSet()
        val folderIds = folders.map { it.id }.toSet()
        if (personIds.size != persons.size || categoryIds.size != categories.size || folderIds.size != folders.size) {
            throw CatalogFormatException("Duplicate ids")
        }
        if (entries.map { it.id }.toSet().size != entries.size) throw CatalogFormatException("Duplicate entry ids")
        val fileIds = HashSet<String>()
        entries.forEach { e ->
            if (e.ownerId !in personIds) throw CatalogFormatException("Entry references an unknown person")
            if (e.categoryId !in categoryIds) throw CatalogFormatException("Entry references an unknown category")
            if (e.folderId != null && e.folderId !in folderIds) {
                throw CatalogFormatException("Entry references an unknown folder")
            }
            if (e.files.size !in 1..MAX_FILES_PER_ENTRY) throw CatalogFormatException("Bad file count")
            e.files.forEach { if (!fileIds.add(it.id)) throw CatalogFormatException("Duplicate file ids") }
        }
        return CatalogSnapshot(
            persons = persons.map { Person(it.id, it.name, it.isMe, it.sortOrder) },
            categories = categories.map {
                Category(
                    it.id, it.name, it.iconKey, it.colorKey, it.keepsOne,
                    it.isDefault, it.isFallback, it.hidden, it.sortOrder, it.groupByFolder, it.namePrefix,
                )
            },
            folders = folders.map { Folder(it.id, it.name, it.namePrefix, it.reminderDay, it.iconKey, it.colorKey) },
            categoryFields = categoryFields.map { CategoryField(it.id, it.categoryId, it.label, FieldKind.parse(it.kind), it.sortOrder) },
            entries = entries.map { e ->
                CatalogEntry(
                    fieldValues = e.fieldValues,
                    entry = Entry(
                        id = e.id,
                        title = e.title,
                        ownerId = e.ownerId,
                        categoryId = e.categoryId,
                        folderId = e.folderId,
                        docDate = e.docDateEpochDay?.let(LocalDate::ofEpochDay),
                        expiryDate = e.expiryEpochDay?.let(LocalDate::ofEpochDay),
                        note = e.note,
                        pinned = e.pinned,
                        archived = e.archived,
                        lastReminderThreshold = e.lastReminderThreshold,
                        createdAt = Instant.ofEpochMilli(e.createdAt),
                        updatedAt = Instant.ofEpochMilli(e.updatedAt),
                        amountMinor = e.amountMinor,
                    ),
                    files = e.files.sortedBy { it.position }.map {
                        EntryFile(
                            id = it.id,
                            entryId = e.id,
                            position = it.position,
                            label = it.label,
                            mimeType = it.mimeType,
                            sizeBytes = it.sizeBytes,
                            createdAt = Instant.ofEpochMilli(it.createdAt),
                            driveFileId = null,
                            synced = false,
                        )
                    },
                )
            },
        )
    }
}
