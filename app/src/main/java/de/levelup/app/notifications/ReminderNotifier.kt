package de.levelup.app.notifications

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import de.levelup.app.MainActivity
import de.levelup.app.R
import de.levelup.app.data.EventEntity
import de.levelup.app.domain.EventTime
import de.levelup.app.domain.ReminderOffset
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

class ReminderNotifier(private val context: Context) {

    companion object {
        const val CHANNEL_REMINDERS = "reminders"
        const val EXTRA_EVENT_ID = "de.levelup.app.EVENT_ID"
        const val ACTION_OPEN_EVENT = "de.levelup.app.OPEN_EVENT"
        private const val ACCENT = 0xFF1DE9B6.toInt()
        private const val TEST_NOTIFICATION_ID = 0x7E57

        fun notificationId(eventId: Long): Int = (eventId xor (eventId ushr 32)).toInt()

        fun openEventIntent(context: Context, eventId: Long): Intent =
            Intent(context, MainActivity::class.java).apply {
                action = ACTION_OPEN_EVENT
                data = Uri.parse("levelup://event/$eventId")
                putExtra(EXTRA_EVENT_ID, eventId)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            }
    }

    private val manager = NotificationManagerCompat.from(context)

    fun ensureChannels() {
        val channel = NotificationChannel(
            CHANNEL_REMINDERS,
            "Erinnerungen",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "Benachrichtigungen zu deinen Terminen"
            enableVibration(true)
            enableLights(true)
            lightColor = ACCENT
            lockscreenVisibility = Notification.VISIBILITY_PRIVATE
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun hasPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    fun canPost(): Boolean = hasPermission() && manager.areNotificationsEnabled()

    fun show(event: EventEntity, missed: Boolean, zone: ZoneId = ZoneId.systemDefault()) {
        if (!canPost()) return
        val whenText = buildWhenText(event, zone)
        val headline = if (missed) "Verpasst · $whenText" else whenText
        val body = if (event.notes.isBlank()) headline else "$headline\n${event.notes}"

        val open = PendingIntent.getActivity(
            context, 0, openEventIntent(context, event.id),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val doneIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = NotificationActionReceiver.ACTION_DONE
            data = Uri.parse("levelup://done/${event.id}")
            putExtra(EXTRA_EVENT_ID, event.id)
        }
        val done = PendingIntent.getBroadcast(
            context, 0, doneIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ACCENT)
            .setContentTitle(event.title)
            .setContentText(headline)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
            .setWhen(event.startInstant(zone).toEpochMilli())
            .setShowWhen(true)
            .setAutoCancel(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(R.drawable.ic_check, "Erledigt", done)
            .build()
        notifySafely(notificationId(event.id), notification)
    }

    fun showTest() {
        if (!canPost()) return
        val open = PendingIntent.getActivity(
            context, 1,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_REMINDERS)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(ACCENT)
            .setContentTitle("Level Up · Test erfolgreich")
            .setContentText("Deine Erinnerungen kommen zuverlässig an.")
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(open)
            .build()
        notifySafely(TEST_NOTIFICATION_ID, notification)
    }

    fun cancel(eventId: Long) = manager.cancel(notificationId(eventId))

    private fun notifySafely(id: Int, notification: Notification) {
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Berechtigung wurde zwischenzeitlich entzogen – nichts zu tun.
        }
    }

    private fun buildWhenText(event: EventEntity, zone: ZoneId): String {
        val today = LocalDate.now(zone)
        val date = event.date
        val day = when (date) {
            today -> "Heute"
            today.plusDays(1) -> "Morgen"
            today.minusDays(1) -> "Gestern"
            else -> date.format(DateTimeFormatter.ofPattern("EEE, d. MMM", Locale.GERMAN))
        }
        val time = EventTime.formatTime(event.minuteOfDay) + " Uhr"
        val offset = event.offset
        return if (offset == ReminderOffset.AT_TIME) "$day · $time" else "$day · $time (${offset.label})"
    }
}
