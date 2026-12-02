package com.mjolnir.tijori.ui.backup

import com.mjolnir.tijori.data.repository.BackupResult
import com.mjolnir.tijori.data.repository.RestoreProgress
import com.mjolnir.tijori.data.repository.RestoreResult
import com.mjolnir.tijori.data.repository.UploadProgress

/** The wording of backup and restore progress and results. A document is an entry; it holds one or more files. */
object BackupText {

    private fun documents(n: Int) = if (n == 1) "1 document" else "$n documents"
    private fun files(n: Int) = if (n == 1) "1 file" else "$n files"

    fun restoreProgress(p: RestoreProgress): String =
        "Restoring: ${p.filesDone} of ${files(p.filesTotal)} \u00B7 ${p.docsDone} of ${documents(p.docsTotal)}"

    /** Bar position: files are the real work, so they drive it (documents when there are no files). */
    fun restoreFraction(p: RestoreProgress): Pair<Int, Int> =
        if (p.filesTotal > 0) p.filesDone to p.filesTotal else p.docsDone to p.docsTotal

    fun uploadProgress(p: UploadProgress): String =
        if (p.indexing) "Updating the backup index\u2026" else "Uploading: ${p.filesDone} of ${files(p.filesTotal)}"

    /** One step per file plus one for the index (when it is being uploaded). */
    fun uploadFraction(p: UploadProgress): Pair<Int, Int> =
        if (p.indexing) (p.filesTotal + 1) to (p.filesTotal + 1) else p.filesDone to (p.filesTotal + 1)

    fun restoreResult(r: RestoreResult): String = when {
        r.failed > 0 -> "${documents(r.restored)} restored, ${r.failed} could not be restored"
        r.restored == 0 -> "Nothing to restore: this phone already has every backed-up document"
        else -> "${documents(r.restored)} (${files(r.files)}) restored"
    }

    fun uploadResult(r: BackupResult): String = when {
        r.failed > 0 -> "${files(r.uploaded)} uploaded, ${r.failed} failed. Try again."
        r.uploaded == 0 -> "Everything is already backed up"
        else -> "${files(r.uploaded)} backed up"
    }

    /** "6 documents \u00B7 17 of 17 files backed up". */
    fun status(documents: Int, syncedFiles: Int, totalFiles: Int): String =
        "${documents(documents)} \u00B7 $syncedFiles of ${files(totalFiles)} backed up"
}
