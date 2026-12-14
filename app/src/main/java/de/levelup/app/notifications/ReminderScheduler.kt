package de.levelup.app.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import de.levelup.app.data.AppDatabase
import de.levelup.app.data.EventEntity
import de.levelup.app.data.ReminderSync
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * Plant Erinnerungen über AlarmManager (exakt, auch im Doze-Modus).
 *
 * Strategie „rollierendes Fenster“: Es sind immer die nächsten [MAX_SCHEDULED] Erinnerungen als Alarm
 * registriert (Android begrenzt die Anzahl gleichzeitiger Alarme pro App). Nach jedem ausgelösten Alarm,
 * nach jeder Änderung, beim App-Start, nach einem Neustart und periodisch per WorkManager wird nachgeplant.
 *
 * Duplikatschutz:
 *  - pro Termin genau ein PendingIntent (eindeutige Daten-URI) → Neuplanen ersetzt statt verdoppelt
 *  - Benachrichtigungs-ID = Termin-ID → kein doppeltes Anzeigen
 *  - lastNotifiedTrigger in der DB → derselbe Auslösezeitpunkt wird nie zweimal benachrichtigt
 *  - alle Prüfungen laufen unter einem Mutex
 */
class ReminderScheduler(
    private val context: Context,
    private val db: AppDatabase,
    private val notifier: ReminderNotifier,
) : ReminderSync {

    companion object {
        const val MAX_SCHEDULED = 100
        private const val CANDIDATE_LIMIT = 600
        const val TEST_EVENT_ID = -1L
        const val EXTRA_TRIGGER = "de.levelup.app.TRIGGER"
        private val MISSED_WINDOW: Duration = Duration.ofHours(12)
        private const val PREFS = "reminder_scheduler"
        private const val KEY_IDS = "scheduled_ids"
        private const val KEY_LAST_SYNC = "last_sync"
    }

    private val alarmManager = context.getSystemService(AlarmManager::class.java)
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val dao get() = db.eventDao()
    private val mutex = Mutex()

    fun canScheduleExact(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    fun lastSync(): Long = prefs.getLong(KEY_LAST_SYNC, 0L)

    fun scheduledCount(): Int = scheduledIds().size

    override suspend fun onEventsRemoved(ids: Collection<Long>) = withContext(Dispatchers.IO) {
        mutex.withLock {
            ids.forEach { id ->
                cancelAlarm(id)
                notifier.cancel(id)
            }
            saveScheduled(scheduledIds() - ids.toSet())
        }
    }

    override suspend fun sync() = withContext(Dispatchers.IO) {
        mutex.withLock { syncLocked() }
    }

    private suspend fun syncLocked() {
        val zone = ZoneId.systemDefault()
        val now = Instant.now()
        val fromDay = LocalDate.now(zone).minusDays(2).toEpochDay()
        val candidates = dao.reminderCandidates(fromDay, CANDIDATE_LIMIT)

        val upcoming = ArrayList<Pair<EventEntity, Instant>>()
        for (event in candidates) {
            val trigger = event.triggerInstant(zone)
            val triggerMs = trigger.toEpochMilli()
            if (event.lastNotifiedTrigger == triggerMs) continue
            if (trigger.isAfter(now)) {
                upcoming += event to trigger
            } else if (isMissed(event, trigger, now)) {
                // Alarm wurde verpasst (z. B. Gerät war aus) → jetzt nachholen.
                notifier.show(event, missed = true, zone = zone)
                dao.markNotified(event.id, triggerMs)
            }
        }
        upcoming.sortBy { it.second }
        val selected = upcoming.take(MAX_SCHEDULED)
        val newIds = selected.map { it.first.id }.toSet()

        (scheduledIds() - newIds).forEach { cancelAlarm(it) }
        selected.forEach { (event, trigger) -> setAlarm(event.id, trigger.toEpochMilli()) }
        saveScheduled(newIds)
        prefs.edit().putLong(KEY_LAST_SYNC, now.toEpochMilli()).apply()
    }

    /** Nur Erinnerungen nachholen, deren Termin schon vor dem Auslösezeitpunkt existierte. */
    private fun isMissed(event: EventEntity, trigger: Instant, now: Instant): Boolean =
        trigger.isAfter(now.minus(MISSED_WINDOW)) && event.updatedAt < trigger.toEpochMilli()

    /** Wird vom [ReminderReceiver] aufgerufen, wenn ein Alarm auslöst. */
    suspend fun handleAlarm(eventId: Long, scheduledTrigger: Long) {
        withContext(Dispatchers.IO) {
            mutex.withLock {
                val event = dao.get(eventId) ?: return@withLock
                if (!event.reminderEnabled || event.isDone) return@withLock
                val zone = ZoneId.systemDefault()
                val actual = event.triggerInstant(zone).toEpochMilli()
                if (event.lastNotifiedTrigger == actual) return@withLock
                // Veralteter Alarm (Termin inzwischen verschoben) → ignorieren; sync() plant korrekt neu.
                if (abs(actual - scheduledTrigger) > 60_000L) return@withLock
                notifier.show(event, missed = false, zone = zone)
                dao.markNotified(event.id, actual)
            }
        }
        sync()
    }

    /** Test-Alarm über denselben Mechanismus wie echte Erinnerungen. */
    fun scheduleTest(delayMs: Long) {
        setAlarm(TEST_EVENT_ID, System.currentTimeMillis() + delayMs)
    }

    private fun alarmIntent(eventId: Long, triggerMs: Long?): Intent =
        Intent(context, ReminderReceiver::class.java).apply {
            action = ReminderReceiver.ACTION_FIRE
            data = Uri.parse("levelup://reminder/$eventId")
            putExtra(ReminderNotifier.EXTRA_EVENT_ID, eventId)
            if (triggerMs != null) putExtra(EXTRA_TRIGGER, triggerMs)
        }

    private fun setAlarm(eventId: Long, triggerMs: Long) {
        val pi = PendingIntent.getBroadcast(
            context, 0, alarmIntent(eventId, triggerMs),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        try {
            if (canScheduleExact()) {
                alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            } else {
                alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
            }
        } catch (_: SecurityException) {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMs, pi)
        }
    }

    private fun cancelAlarm(eventId: Long) {
        val pi = PendingIntent.getBroadcast(
            context, 0, alarmIntent(eventId, null),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        ) ?: return
        alarmManager.cancel(pi)
        pi.cancel()
    }

    private fun scheduledIds(): Set<Long> =
        prefs.getStringSet(KEY_IDS, emptySet()).orEmpty().mapNotNull { it.toLongOrNull() }.toSet()

    private fun saveScheduled(ids: Set<Long>) {
        prefs.edit().putStringSet(KEY_IDS, ids.map { it.toString() }.toSet()).apply()
    }
}
