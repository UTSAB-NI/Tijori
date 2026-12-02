package com.mjolnir.tijori.ui.backup

import com.mjolnir.tijori.data.repository.BackupResult
import com.mjolnir.tijori.data.repository.RestoreProgress
import com.mjolnir.tijori.data.repository.RestoreResult
import com.mjolnir.tijori.data.repository.UploadProgress
import org.junit.Assert.assertEquals
import org.junit.Test

class BackupTextTest {
    @Test fun restoreProgressNamesBothUnits() {
        assertEquals(
            "Restoring: 5 of 17 files · 2 of 6 documents",
            BackupText.restoreProgress(RestoreProgress(docsDone = 2, docsTotal = 6, filesDone = 5, filesTotal = 17)),
        )
        assertEquals(
            "Restoring: 0 of 1 file · 0 of 1 document",
            BackupText.restoreProgress(RestoreProgress(0, 1, 0, 1)),
        )
    }

    @Test fun restoreBarFollowsFiles() {
        assertEquals(5 to 17, BackupText.restoreFraction(RestoreProgress(2, 6, 5, 17)))
        assertEquals(2 to 6, BackupText.restoreFraction(RestoreProgress(2, 6, 0, 0)))
    }

    @Test fun uploadProgressAndIndexStep() {
        assertEquals("Uploading: 3 of 17 files", BackupText.uploadProgress(UploadProgress(3, 17, indexing = false)))
        assertEquals("Updating the backup index…", BackupText.uploadProgress(UploadProgress(17, 17, indexing = true)))
        assertEquals(3 to 18, BackupText.uploadFraction(UploadProgress(3, 17, false)))
        assertEquals(18 to 18, BackupText.uploadFraction(UploadProgress(17, 17, true)))
    }

    @Test fun resultsMentionDocumentsAndFiles() {
        assertEquals("6 documents (17 files) restored", BackupText.restoreResult(RestoreResult(6, 0, 17)))
        assertEquals("1 document (1 file) restored", BackupText.restoreResult(RestoreResult(1, 0, 1)))
        assertEquals("5 documents restored, 1 could not be restored", BackupText.restoreResult(RestoreResult(5, 1, 14)))
        assertEquals("Nothing to restore: this phone already has every backed-up document", BackupText.restoreResult(RestoreResult(0, 0)))
        assertEquals("3 files backed up", BackupText.uploadResult(BackupResult(3, 0)))
        assertEquals("Everything is already backed up", BackupText.uploadResult(BackupResult(0, 0)))
        assertEquals("2 files uploaded, 1 failed. Try again.", BackupText.uploadResult(BackupResult(2, 1)))
    }

    @Test fun statusLineUsesFilesNotDocumentsForTheBackedUpCount() {
        assertEquals("6 documents · 17 of 17 files backed up", BackupText.status(6, 17, 17))
        assertEquals("1 document · 0 of 1 file backed up", BackupText.status(1, 0, 1))
    }
}
