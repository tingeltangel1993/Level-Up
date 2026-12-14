package de.levelup.app.domain

import de.levelup.app.data.EventEntity
import de.levelup.app.data.SeriesEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Reine (Android-freie) Planungslogik für Serien – dadurch per Unit-Test prüfbar.
 */
object SeriesPlanner {

    data class Plan(
        val deleteIds: List<Long>,
        val insert: List<EventEntity>,
        val update: List<EventEntity>,
    )

    fun occurrenceEvents(
        series: SeriesEntity,
        dates: List<LocalDate>,
        nowMs: Long,
        doneDays: Set<Long> = emptySet(),
    ): List<EventEntity> = dates.map { date ->
        val day = date.toEpochDay()
        EventEntity(
            seriesId = series.id,
            title = series.title,
            notes = series.notes,
            epochDay = day,
            minuteOfDay = series.minuteOfDay,
            reminderEnabled = series.reminderEnabled,
            reminderOffsetMinutes = series.reminderOffsetMinutes,
            isDone = day in doneDays,
            updatedAt = nowMs,
        )
    }

    fun ruleChanged(old: SeriesEntity, new: SeriesEntity): Boolean =
        old.startEpochDay != new.startEpochDay ||
            old.intervalDays != new.intervalDays ||
            old.endEpochDay != new.endEpochDay

    /**
     * Gesamte Serie bearbeiten.
     * - Vergangene Termine bleiben unangetastet erhalten.
     * - Regel unverändert: zukünftige Termine werden direkt aktualisiert (einzeln gelöschte bleiben gelöscht).
     * - Regel geändert: zukünftige Termine werden neu berechnet; Tage, die bereits als vergangener Termin
     *   existieren, werden nicht doppelt angelegt; „erledigt“-Status bleibt pro Tag erhalten.
     */
    fun planEditAll(
        old: SeriesEntity,
        updated: SeriesEntity,
        existing: List<EventEntity>,
        now: Instant,
        zone: ZoneId,
    ): Plan {
        val nowMs = now.toEpochMilli()
        val (past, future) = existing.partition { it.isPast(now, zone) }
        if (!ruleChanged(old, updated)) {
            val updatedEvents = future.map {
                it.copy(
                    title = updated.title,
                    notes = updated.notes,
                    minuteOfDay = updated.minuteOfDay,
                    reminderEnabled = updated.reminderEnabled,
                    reminderOffsetMinutes = updated.reminderOffsetMinutes,
                    updatedAt = nowMs,
                )
            }
            return Plan(emptyList(), emptyList(), updatedEvents)
        }
        val pastDays = past.map { it.epochDay }.toHashSet()
        val doneDays = future.filter { it.isDone }.map { it.epochDay }.toHashSet()
        val dates = RecurrenceCalculator.occurrences(updated.startDate, updated.intervalDays, updated.endDate)
            .filter { it.toEpochDay() !in pastDays }
        return Plan(
            deleteIds = future.map { it.id },
            insert = occurrenceEvents(updated, dates, nowMs, doneDays),
            update = emptyList(),
        )
    }

    /** Teilt eine Serie für „Diesen und alle zukünftigen“: (bleiben, werden entfernt). */
    fun splitAt(existing: List<EventEntity>, fromDay: Long): Pair<List<EventEntity>, List<EventEntity>> =
        existing.partition { it.epochDay < fromDay }
}
