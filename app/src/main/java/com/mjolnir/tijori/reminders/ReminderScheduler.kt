package com.mjolnir.tijori.reminders

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Time until the next [hour]:00 wall-clock time in [now]'s zone. At exactly [hour]:00 the next
 * run is tomorrow (24 h on a normal day). Computed on the zone's wall clock, so DST days work.
 */
fun nextRunDelay(now: ZonedDateTime, hour: Int = 9): Duration {
    var next = now.toLocalDate().atTime(hour, 0).atZone(now.zone)
    if (!next.isAfter(now)) {
        next = now.toLocalDate().plusDays(1).atTime(hour, 0).atZone(now.zone)
    }
    return Duration.between(now, next)
}

@Singleton
class ReminderScheduler @Inject constructor(
    @ApplicationContext private val context: Context,
    private val prefs: ReminderPrefs,
) {
    private val workManager get() = WorkManager.getInstance(context)

    /** App start: keeps an already-enqueued daily check (so its run time does not drift), or cancels when disabled. */
    fun ensureScheduled() = schedule(ExistingPeriodicWorkPolicy.KEEP)

    /** User toggled reminders: replaces the daily check with a freshly timed one, or cancels it when disabled. */
    fun reschedule() = schedule(ExistingPeriodicWorkPolicy.UPDATE)

    private fun schedule(policy: ExistingPeriodicWorkPolicy) {
        if (!prefs.enabled.value) {
            workManager.cancelUniqueWork(UNIQUE_NAME)
            return
        }
        val delay = nextRunDelay(ZonedDateTime.now(ZoneId.systemDefault()))
        val request = PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS)
            .setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS)
            .build()
        workManager.enqueueUniquePeriodicWork(UNIQUE_NAME, policy, request)
    }

    private companion object {
        const val UNIQUE_NAME = "tijori-reminders"
    }
}
