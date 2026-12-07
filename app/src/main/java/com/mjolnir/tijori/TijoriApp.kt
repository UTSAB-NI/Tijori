package com.mjolnir.tijori

import android.app.Application
import android.content.Context
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mjolnir.tijori.data.LegacyDataCleaner
import com.mjolnir.tijori.reminders.ReminderScheduler
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.sync.SyncScheduler
import com.mjolnir.tijori.ui.entries.editor.ScannerCache
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Application entry point. @HiltAndroidApp triggers Hilt code generation and creates
 * the application-level dependency container (SingletonComponent).
 */
@HiltAndroidApp
class TijoriApp : Application(), Configuration.Provider {

    @Inject lateinit var fileStore: SecureFileStore
    @Inject lateinit var appLock: AppLockManager
    @Inject lateinit var workerFactory: HiltWorkerFactory
    @Inject lateinit var syncScheduler: SyncScheduler
    @Inject lateinit var reminderScheduler: ReminderScheduler

    // Lets WorkManager build our @HiltWorker classes (with their injected dependencies).
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    // Runs before Hilt creates any singleton (injection happens in onCreate), so the legacy-data
    // cleanup can never race the new database, the key provider or a cached preference value.
    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        LegacyDataCleaner(this).runIfNeeded()
    }

    override fun onCreate() {
        super.onCreate()
        appLock.start()
        // Security hygiene: wipe any decrypted temp copies left by a crash or a share.
        CoroutineScope(Dispatchers.IO).launch {
            fileStore.clearTempFiles()
            // Plaintext scanner pages left by a >3-minute scan or a process death.
            ScannerCache.sweep(this@TijoriApp)
        }
        syncScheduler.ensurePeriodic()
        reminderScheduler.ensureScheduled()
    }
}
