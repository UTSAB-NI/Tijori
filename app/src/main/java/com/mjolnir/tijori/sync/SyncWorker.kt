package com.mjolnir.tijori.sync

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mjolnir.tijori.data.remote.drive.DriveAuth
import com.mjolnir.tijori.data.remote.drive.DriveAuthorizer
import com.mjolnir.tijori.data.remote.drive.DriveException
import com.mjolnir.tijori.data.repository.BackupRepository
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.io.IOException

/**
 * Runs in the background (even when the app is closed or locked) when there's a network:
 * 1) delete Drive copies of documents deleted locally, 2) upload anything not yet backed up.
 * Everything it does is idempotent, so running twice or being interrupted is harmless.
 */
@HiltWorker
class SyncWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backup: BackupRepository,
    private val authorizer: DriveAuthorizer,
    private val prefs: SyncPrefs,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!backup.isSetUp || !prefs.autoBackupEnabled) return Result.success()

        val token = when (val auth = authorizer.authorize()) {
            is DriveAuth.Token -> auth.accessToken
            is DriveAuth.NeedsConsent -> {
                // Only the user can approve this, and a worker has no UI.
                prefs.recordError("Google needs your approval again. Open Account and tap Back up now.")
                return Result.failure()
            }
            is DriveAuth.Failure -> return retryOrGiveUp(auth.message)
        }

        return try {
            backup.syncPendingDeletions(token)
            val result = backup.backupAllPending(token)
            if (result.failed > 0) {
                retryOrGiveUp("${result.failed} document(s) could not be uploaded")
            } else {
                prefs.recordSuccess()
                Result.success()
            }
        } catch (e: DriveException) {
            when {
                e.code == 401 || e.code == 429 || e.code >= 500 -> retryOrGiveUp("Drive temporarily unavailable (${e.code})")
                else -> {
                    prefs.recordError("Drive refused the request (${e.code})")
                    Result.failure()
                }
            }
        } catch (e: IOException) {
            retryOrGiveUp("No connection")
        }
    }

    /** WorkManager retries with exponential backoff; after 5 tries wait for the next trigger. */
    private fun retryOrGiveUp(message: String): Result =
        if (runAttemptCount < MAX_ATTEMPTS) Result.retry()
        else {
            prefs.recordError(message)
            Result.failure()
        }

    private companion object {
        const val MAX_ATTEMPTS = 5
    }
}
