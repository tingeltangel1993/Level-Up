package de.levelup.app.notifications

import android.app.AlarmManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.levelup.app.LevelUpApp
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/** Löst die eigentliche Erinnerung aus. */
class ReminderReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_FIRE = "de.levelup.app.REMINDER_FIRE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_FIRE) return
        val eventId = intent.getLongExtra(ReminderNotifier.EXTRA_EVENT_ID, Long.MIN_VALUE)
        if (eventId == Long.MIN_VALUE) return
        val trigger = intent.getLongExtra(ReminderScheduler.EXTRA_TRIGGER, 0L)
        val container = (context.applicationContext as LevelUpApp).container
        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeoutOrNull(9_000) {
                    if (eventId == ReminderScheduler.TEST_EVENT_ID) {
                        container.notifier.showTest()
                    } else {
                        container.scheduler.handleAlarm(eventId, trigger)
                    }
                }
            } finally {
                pending.finish()
            }
        }
    }
}

/** „Erledigt“-Aktion direkt aus der Benachrichtigung. */
class NotificationActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_DONE = "de.levelup.app.ACTION_DONE"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_DONE) return
        val eventId = intent.getLongExtra(ReminderNotifier.EXTRA_EVENT_ID, Long.MIN_VALUE)
        if (eventId == Long.MIN_VALUE) return
        val container = (context.applicationContext as LevelUpApp).container
        container.notifier.cancel(eventId)
        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeoutOrNull(9_000) { container.repository.setDone(eventId, true) }
            } finally {
                pending.finish()
            }
        }
    }
}

/**
 * Stellt Erinnerungen nach Neustart, App-Update, Zeit-/Zeitzonenänderung und
 * Änderung der Berechtigung für exakte Alarme wieder her.
 */
class SystemEventsReceiver : BroadcastReceiver() {
    private val handled = setOf(
        Intent.ACTION_BOOT_COMPLETED,
        "android.intent.action.QUICKBOOT_POWERON",
        Intent.ACTION_MY_PACKAGE_REPLACED,
        Intent.ACTION_TIME_CHANGED,
        Intent.ACTION_TIMEZONE_CHANGED,
        AlarmManager.ACTION_SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED,
    )

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action !in handled) return
        val container = (context.applicationContext as LevelUpApp).container
        SyncWork.ensurePeriodic(context)
        SyncWork.syncNow(context) // Absicherung, falls die direkte Planung unterbrochen wird
        val pending = goAsync()
        container.appScope.launch {
            try {
                withTimeoutOrNull(9_000) { container.scheduler.sync() }
            } finally {
                pending.finish()
            }
        }
    }
}
