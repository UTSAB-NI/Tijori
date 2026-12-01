package com.mjolnir.tijori.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.mjolnir.tijori.data.repository.BackupRepository
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class SyncScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backup: BackupRepository,
    private val prefs: SyncPrefs,
) {
    private val workManager get() = WorkManager.getInstance(context)

    private val constraints: Constraints
        get() = Constraints.Builder()
            .setRequiredNetworkType(if (prefs.wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
            .build()

    /** "Something changed": sync soon, as soon as there's a network. */
    fun requestSync() {
        if (!backup.isSetUp || !prefs.autoBackupEnabled) return
        val request = OneTimeWorkRequestBuilder<SyncWorker>()
            .setConstraints(constraints)
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
            .build()
        // APPEND: if a sync is already running, run one more after it, so nothing added mid-run is missed.
        workManager.enqueueUniqueWork(ONE_TIME, ExistingWorkPolicy.APPEND_OR_REPLACE, request)
    }

    /** Safety net: once a day, retry whatever earlier attempts left behind. */
    fun ensurePeriodic() {
        if (!backup.isSetUp || !prefs.autoBackupEnabled) {
            workManager.cancelUniqueWork(PERIODIC)
            return
        }
        val request = PeriodicWorkRequestBuilder<SyncWorker>(1, TimeUnit.DAYS)
            .setConstraints(constraints)
            .build()
        workManager.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    private companion object {
        const val ONE_TIME = "tijori-sync"
        const val PERIODIC = "tijori-sync-periodic"
    }
}
