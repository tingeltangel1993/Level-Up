package de.levelup.app.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/** Zeitpunkt der Benachrichtigung relativ zum Termin. */
enum class ReminderOffset(val minutes: Int, val label: String, val shortLabel: String) {
    AT_TIME(0, "Zum Terminzeitpunkt", "Pünktlich"),
    MIN_5(5, "5 Minuten vorher", "5 Min."),
    MIN_15(15, "15 Minuten vorher", "15 Min."),
    MIN_30(30, "30 Minuten vorher", "30 Min."),
    HOUR_1(60, "1 Stunde vorher", "1 Std."),
    DAY_1(1440, "1 Tag vorher", "1 Tag");

    companion object {
        fun fromMinutes(minutes: Int): ReminderOffset = entries.firstOrNull { it.minutes == minutes } ?: AT_TIME
    }
}

/** Wie lange sich eine Serie wiederholt. */
enum class DurationOption(val label: String) {
    ONE_MONTH("1 Monat"),
    TWO_MONTHS("2 Monate"),
    THREE_MONTHS("3 Monate"),
    CUSTOM("Enddatum");

    companion object {
        fun fromName(name: String?): DurationOption = entries.firstOrNull { it.name == name } ?: CUSTOM
    }
}

/** Bearbeitungs- bzw. Löschumfang bei Serienterminen. */
enum class EditScope(val label: String) {
    THIS("Nur diesen Termin"),
    FOLLOWING("Diesen und alle zukünftigen Termine"),
    ALL("Die gesamte Terminserie");

    companion object {
        fun fromName(name: String?): EditScope? = entries.firstOrNull { it.name == name }
    }
}

/**
 * Zeitberechnung immer über lokale Wanduhrzeit + Zeitzone:
 * 09:00 bleibt 09:00 – auch über Sommer-/Winterzeitumstellungen hinweg.
 */
object EventTime {
    fun localTime(minuteOfDay: Int): LocalTime = LocalTime.of(minuteOfDay / 60, minuteOfDay % 60)

    fun start(epochDay: Long, minuteOfDay: Int, zone: ZoneId): ZonedDateTime =
        ZonedDateTime.of(LocalDate.ofEpochDay(epochDay), localTime(minuteOfDay), zone)

    fun startInstant(epochDay: Long, minuteOfDay: Int, zone: ZoneId): Instant =
        start(epochDay, minuteOfDay, zone).toInstant()

    fun trigger(epochDay: Long, minuteOfDay: Int, offset: ReminderOffset, zone: ZoneId): Instant {
        val start = start(epochDay, minuteOfDay, zone)
        val trigger = if (offset == ReminderOffset.DAY_1) start.minusDays(1) else start.minusMinutes(offset.minutes.toLong())
        return trigger.toInstant()
    }

    fun formatTime(minuteOfDay: Int): String = "%02d:%02d".format(minuteOfDay / 60, minuteOfDay % 60)
}
