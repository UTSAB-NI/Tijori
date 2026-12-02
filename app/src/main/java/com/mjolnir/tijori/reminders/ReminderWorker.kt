package com.mjolnir.tijori.reminders

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.mjolnir.tijori.domain.repository.EntryRepository
import com.mjolnir.tijori.domain.repository.FolderRepository
import com.mjolnir.tijori.domain.repository.ReminderMark
import com.mjolnir.tijori.domain.rules.ReminderPolicy
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * Daily check: one privacy-safe summary notification for entries crossing a reminder threshold, and one for
 * folders whose monthly "add a document" reminder is due.
 */
@HiltWorker
class ReminderWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val repository: EntryRepository,
    private val folders: FolderRepository,
    private val prefs: ReminderPrefs,
    private val notifier: ReminderNotifier,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        if (!prefs.enabled.value) return Result.success()
        val today = LocalDate.now(ZoneId.systemDefault())
        val fired = buildMap {
            for (entry in repository.getReminderCandidates()) {
                val expiry = entry.expiryDate ?: continue
                val daysLeft = ChronoUnit.DAYS.between(today, expiry)
                ReminderPolicy.nextThreshold(daysLeft, entry.lastReminderThreshold)?.let { put(entry.id, ReminderMark(expiry, it)) }
            }
        }
        if (fired.isNotEmpty()) notifier.notifySummary(repository.setReminderThresholds(fired))
        notifier.notifyFolders(folders.takeDueReminders(today))
        return Result.success()
    }
}
