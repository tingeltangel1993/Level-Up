package de.levelup.app.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import de.levelup.app.domain.EventTime
import de.levelup.app.domain.ReminderOffset
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Regel einer Terminserie. Die einzelnen Termine liegen als eigene Zeilen in [EventEntity]. */
@Entity(tableName = "series")
data class SeriesEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val notes: String,
    val startEpochDay: Long,
    val minuteOfDay: Int,
    val intervalDays: Int,
    val endEpochDay: Long,
    val durationOption: String,
    val reminderEnabled: Boolean,
    val reminderOffsetMinutes: Int,
    val createdAt: Long,
) {
    val startDate: LocalDate get() = LocalDate.ofEpochDay(startEpochDay)
    val endDate: LocalDate get() = LocalDate.ofEpochDay(endEpochDay)
}

/** Ein einzelner Termin – entweder eigenständig (seriesId = null) oder Teil einer Serie. */
@Entity(
    tableName = "events",
    foreignKeys = [
        ForeignKey(
            entity = SeriesEntity::class,
            parentColumns = ["id"],
            childColumns = ["seriesId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("seriesId"), Index("epochDay")],
)
data class EventEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val seriesId: Long? = null,
    val title: String,
    val notes: String,
    val epochDay: Long,
    val minuteOfDay: Int,
    val reminderEnabled: Boolean,
    val reminderOffsetMinutes: Int,
    val isDone: Boolean = false,
    /** Einzeln abgeänderter Termin einer Serie. */
    val isModified: Boolean = false,
    /** Auslösezeitpunkt (epoch ms), für den bereits eine Benachrichtigung gezeigt wurde – verhindert Doppelte. */
    val lastNotifiedTrigger: Long? = null,
    val updatedAt: Long,
) {
    val date: LocalDate get() = LocalDate.ofEpochDay(epochDay)
    val offset: ReminderOffset get() = ReminderOffset.fromMinutes(reminderOffsetMinutes)

    fun startInstant(zone: ZoneId = ZoneId.systemDefault()): Instant = EventTime.startInstant(epochDay, minuteOfDay, zone)
    fun triggerInstant(zone: ZoneId = ZoneId.systemDefault()): Instant = EventTime.trigger(epochDay, minuteOfDay, offset, zone)
    fun isPast(now: Instant, zone: ZoneId = ZoneId.systemDefault()): Boolean = startInstant(zone).isBefore(now)
}
