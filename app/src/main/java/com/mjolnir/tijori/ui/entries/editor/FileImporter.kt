package com.mjolnir.tijori.ui.entries.editor

import android.content.ActivityNotFoundException
import android.content.Context
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import com.mjolnir.tijori.domain.rules.EntryLimits
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.util.queryFileInfo
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

sealed interface ImportOutcome {
    data class Added(val file: EditorFile) : ImportOutcome
    data class Rejected(val reason: FileRejection) : ImportOutcome
    data object Failed : ImportOutcome
}

/** Where a file came from; scanner pages are app-owned temp files that must not outlive the import. */
enum class ImportSource { Picker, Scanner }

/**
 * Encrypts picked or scanned files into the vault under a fresh file id. Never logs names or
 * contents. Scanner page files (proof P2: `<cacheDir>/mlkit_docscan_ui_client/<n>.jpg`) are deleted
 * as soon as they have been handled.
 */
@Singleton
class FileImporter @Inject constructor(
    @ApplicationContext private val context: Context,
    private val fileStore: SecureFileStore,
) {
    suspend fun import(uri: Uri, source: ImportSource, current: List<EditorFile>): ImportOutcome {
        val fileId = UUID.randomUUID().toString()
        return try {
            withContext(Dispatchers.IO) { encryptOne(uri, source, current, fileId) }
        } catch (e: Exception) {
            withContext(NonCancellable) { fileStore.delete(fileId) }
            if (e is CancellationException) throw e
            ImportOutcome.Failed
        } finally {
            if (source == ImportSource.Scanner) withContext(NonCancellable + Dispatchers.IO) { deleteIfOwned(uri) }
        }
    }

    private suspend fun encryptOne(
        uri: Uri,
        source: ImportSource,
        current: List<EditorFile>,
        fileId: String,
    ): ImportOutcome {
        val (mime, declaredSize) = when (source) {
            ImportSource.Picker -> context.contentResolver.queryFileInfo(uri).let { it.mimeType to it.sizeBytes }
            ImportSource.Scanner -> SCAN_MIME to (uri.path?.let { File(it).length() } ?: -1L)
        }
        // The picker's mime filter is only a hint; validate what we actually got.
        rejectionFor(current, mime, declaredSize)?.let { return ImportOutcome.Rejected(it) }
        val input = context.contentResolver.openInputStream(uri) ?: return ImportOutcome.Failed
        val stored = input.use { fileStore.encrypt(fileId, it, EntryLimits.MAX_FILE_BYTES) }
        // Sizes reported by providers can be missing; re-check with the real size.
        rejectionFor(current, mime, stored.plainSizeBytes)?.let {
            fileStore.delete(fileId)
            return ImportOutcome.Rejected(it)
        }
        return ImportOutcome.Added(EditorFile(fileId, null, mime, stored.plainSizeBytes, isNew = true))
    }

    /** Stores edited image [bytes] as a new vault file (fresh id), e.g. a rotated or cropped page. */
    suspend fun importBytes(bytes: ByteArray, mimeType: String): ImportOutcome {
        val fileId = UUID.randomUUID().toString()
        return try {
            withContext(Dispatchers.IO) {
                val stored = fileStore.encrypt(fileId, bytes.inputStream(), EntryLimits.MAX_FILE_BYTES)
                ImportOutcome.Added(EditorFile(fileId, null, mimeType, stored.plainSizeBytes, isNew = true))
            }
        } catch (e: Exception) {
            withContext(NonCancellable) { fileStore.delete(fileId) }
            if (e is CancellationException) throw e
            ImportOutcome.Failed
        }
    }

    /** The decoded image of a stored file for editing (EXIF applied, longest side at most [maxSide]). */
    suspend fun loadForEdit(fileId: String, maxSide: Int): android.graphics.Bitmap? = withContext(Dispatchers.IO) {
        runCatching { com.mjolnir.tijori.util.decodeBitmapWithExif(fileStore.readAll(fileId), maxSide) }.getOrNull()
    }

    /** Removes staged vault files (encrypted copy and thumbnail). */
    suspend fun discard(fileIds: Collection<String>) {
        withContext(NonCancellable) { fileIds.forEach { fileStore.delete(it) } }
    }

    /** Deletes the file behind [uri] when it lives under the app's own cacheDir/filesDir. */
    fun deleteIfOwned(uri: Uri) {
        if (uri.scheme != "file") return
        val path = uri.path ?: return
        runCatching {
            val target = File(path).canonicalFile
            val roots = listOf(context.cacheDir, context.filesDir).map { it.canonicalFile }
            if (roots.any { target.path.startsWith(it.path + File.separator) }) target.delete()
        }
    }

    /** Wipes every leftover scanner page (cancel, failure, discard, process death mid-flow). */
    suspend fun sweepScannerCache() = withContext(Dispatchers.IO) {
        ScannerCache.sweep(context)
    }

    private companion object {
        const val SCAN_MIME = "image/jpeg"
    }
}

/**
 * Registers the multi-select system picker (PDF and images). The returned lambda opens it with the
 * lock paused; the pause ends in every result path (result, cancel, launch error).
 */
@Composable
fun rememberFilePicker(
    appLockManager: AppLockManager,
    onPicked: (List<Uri>) -> Unit,
    onLaunchFailed: () -> Unit,
): () -> Unit {
    val currentOnPicked by rememberUpdatedState(onPicked)
    val currentOnFailed by rememberUpdatedState(onLaunchFailed)
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
        appLockManager.endExternalFlow()
        currentOnPicked(uris)
    }
    return remember(picker, appLockManager) {
        {
            appLockManager.beginExternalFlow()
            try {
                picker.launch(arrayOf("application/pdf", "image/*"))
            } catch (_: ActivityNotFoundException) {
                appLockManager.endExternalFlow()
                currentOnFailed()
            }
        }
    }
}
