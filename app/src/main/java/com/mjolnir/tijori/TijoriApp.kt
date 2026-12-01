package com.mjolnir.tijori

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.mjolnir.tijori.security.AppLockManager
import com.mjolnir.tijori.security.SecureFileStore
import com.mjolnir.tijori.sync.SyncScheduler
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

    // Lets WorkManager build our @HiltWorker classes (with their injected dependencies).
    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder().setWorkerFactory(workerFactory).build()

    override fun onCreate() {
        super.onCreate()
        appLock.start()
        // Security hygiene: wipe any decrypted temp copies left by a crash or a share.
        CoroutineScope(Dispatchers.IO).launch { fileStore.clearTempFiles() }
        syncScheduler.ensurePeriodic()
    }
}
