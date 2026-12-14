package de.levelup.app.data

import androidx.room.withTransaction
import de.levelup.app.domain.DurationOption
import de.levelup.app.domain.EditScope
import de.levelup.app.domain.RecurrenceCalculator
import de.levelup.app.domain.ReminderOffset
import de.levelup.app.domain.SeriesPlanner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class RepeatDraft(
    val intervalDays: Int,
    val duration: DurationOption,
    val customEnd: LocalDate?,
)

data class EventDraft(
    val title: String,
    val notes: String,
    val date: LocalDate,
    val minuteOfDay: Int,
    val reminderEnabled: Boolean,
    val offset: ReminderOffset,
    val repeat: RepeatDraft?,
)

/** Schnittstelle zum Benachrichtigungssystem (hält das Repository testbar und entkoppelt). */
interface ReminderSync {
    suspend fun onEventsRemoved(ids: Collection<Long>)
    suspend fun sync()
}

class EventRepository(
    private val db: AppDatabase,
    private val reminders: ReminderSync,
    private val appScope: CoroutineScope,
    private val clock: () -> Instant = Instant::now,
    private val zone: () -> ZoneId = ZoneId::systemDefault,
) {
    private val events = db.eventDao()
    private val series = db.seriesDao()

    fun observeRange(from: LocalDate, to: LocalDate): Flow<List<EventEntity>> =
        events.observeRange(from.toEpochDay(), to.toEpochDay())

    fun observeEvent(id: Long): Flow<EventEntity?> = events.observe(id)
    fun observeSeries(id: Long): Flow<SeriesEntity?> = series.observe(id)
    fun observeSeriesEvents(id: Long): Flow<List<EventEntity>> = events.observeSeriesEvents(id)
    fun observeEventCount(): Flow<Int> = events.observeCount()
    fun observeSeriesCount(): Flow<Int> = series.observeCount()

    suspend fun getEvent(id: Long): EventEntity? = events.get(id)
    suspend fun getSeries(id: Long): SeriesEntity? = series.get(id)

    // ---------- Erstellen ----------

    /** Legt einen Einzeltermin oder eine komplette Serie an. Gibt die Anzahl erzeugter Termine zurück. */
    suspend fun create(draft: EventDraft): Int {
        val count = db.withTransaction { insertDraft(draft) }
        afterChange(emptyList())
        return count
    }

    private suspend fun insertDraft(draft: EventDraft): Int {
        val now = clock().toEpochMilli()
        val repeat = draft.repeat
        if (repeat == null) {
            events.insert(
                EventEntity(
                    title = draft.title,
                    notes = draft.notes,
                    epochDay = draft.date.toEpochDay(),
                    minuteOfDay = draft.minuteOfDay,
                    reminderEnabled = draft.reminderEnabled,
                    reminderOffsetMinutes = draft.offset.minutes,
                    updatedAt = now,
                ),
            )
            return 1
        }
        val newSeries = seriesFromDraft(draft, repeat, now)
        val dates = RecurrenceCalculator.occurrences(newSeries.startDate, newSeries.intervalDays, newSeries.endDate)
        require(dates.isNotEmpty()) { "Die Serie enthält keine Termine" }
        val id = series.insert(newSeries)
        events.insertAll(SeriesPlanner.occurrenceEvents(newSeries.copy(id = id), dates, now))
        return dates.size
    }

    private fun seriesFromDraft(draft: EventDraft, repeat: RepeatDraft, now: Long): SeriesEntity {
        val end = RecurrenceCalculator.endDate(draft.date, repeat.duration, repeat.customEnd)
        return SeriesEntity(
            title = draft.title,
            notes = draft.notes,
            startEpochDay = draft.date.toEpochDay(),
            minuteOfDay = draft.minuteOfDay,
            intervalDays = repeat.intervalDays,
            endEpochDay = end.toEpochDay(),
            durationOption = repeat.duration.name,
            reminderEnabled = draft.reminderEnabled,
            reminderOffsetMinutes = draft.offset.minutes,
            createdAt = now,
        )
    }

    // ---------- Bearbeiten ----------

    /**
     * Bearbeitet einen Termin.
     * Für Einzeltermine wird [scope] ignoriert; wird dabei eine Wiederholung aktiviert,
     * wird aus dem Einzeltermin eine Serie.
     */
    suspend fun update(eventId: Long, draft: EventDraft, scope: EditScope?) {
        val removed = db.withTransaction {
            val event = events.get(eventId) ?: error("Termin nicht gefunden")
            val seriesId = event.seriesId
            val now = clock()
            val nowMs = now.toEpochMilli()
            if (seriesId == null) {
                if (draft.repeat == null) {
                    events.update(event.applyDraft(draft, nowMs))
                    emptyList<Long>()
                } else {
                    events.deleteIds(listOf(event.id))
                    insertDraft(draft)
                    listOf(event.id)
                }
            } else {
                when (scope ?: EditScope.THIS) {
                    EditScope.THIS -> {
                        events.update(event.applyDraft(draft, nowMs).copy(isModified = true))
                        emptyList<Long>()
                    }
                    EditScope.FOLLOWING -> editFollowing(event, seriesId, draft, nowMs)
                    EditScope.ALL -> editAll(seriesId, draft, now)
                }
            }
        }
        afterChange(removed)
    }

    private suspend fun editFollowing(event: EventEntity, seriesId: Long, draft: EventDraft, nowMs: Long): List<Long> {
        val repeat = draft.repeat ?: error("Wiederholung erforderlich")
        val old = series.get(seriesId) ?: error("Serie nicht gefunden")
        val (keep, remove) = SeriesPlanner.splitAt(events.forSeries(seriesId), event.epochDay)
        events.deleteIds(remove.map { it.id })
        if (keep.isEmpty()) {
            series.delete(seriesId)
        } else {
            series.update(old.copy(endEpochDay = event.epochDay - 1, durationOption = DurationOption.CUSTOM.name))
        }
        val newSeries = seriesFromDraft(draft, repeat, nowMs)
        val dates = RecurrenceCalculator.occurrences(newSeries.startDate, newSeries.intervalDays, newSeries.endDate)
        require(dates.isNotEmpty()) { "Die Serie enthält keine Termine" }
        val newId = series.insert(newSeries)
        val doneDays = remove.filter { it.isDone }.map { it.epochDay }.toSet()
        events.insertAll(SeriesPlanner.occurrenceEvents(newSeries.copy(id = newId), dates, nowMs, doneDays))
        return remove.map { it.id }
    }

    private suspend fun editAll(seriesId: Long, draft: EventDraft, now: Instant): List<Long> {
        val repeat = draft.repeat ?: error("Wiederholung erforderlich")
        val old = series.get(seriesId) ?: error("Serie nicht gefunden")
        val end = RecurrenceCalculator.endDate(draft.date, repeat.duration, repeat.customEnd)
        val updated = old.copy(
            title = draft.title,
            notes = draft.notes,
            startEpochDay = draft.date.toEpochDay(),
            minuteOfDay = draft.minuteOfDay,
            intervalDays = repeat.intervalDays,
            endEpochDay = end.toEpochDay(),
            durationOption = repeat.duration.name,
            reminderEnabled = draft.reminderEnabled,
            reminderOffsetMinutes = draft.offset.minutes,
        )
        val plan = SeriesPlanner.planEditAll(old, updated, events.forSeries(seriesId), now, zone())
        series.update(updated)
        events.deleteIds(plan.deleteIds)
        if (plan.update.isNotEmpty()) events.updateAll(plan.update)
        if (plan.insert.isNotEmpty()) events.insertAll(plan.insert)
        return plan.deleteIds
    }

    private fun EventEntity.applyDraft(draft: EventDraft, nowMs: Long) = copy(
        title = draft.title,
        notes = draft.notes,
        epochDay = draft.date.toEpochDay(),
        minuteOfDay = draft.minuteOfDay,
        reminderEnabled = draft.reminderEnabled,
        reminderOffsetMinutes = draft.offset.minutes,
        updatedAt = nowMs,
    )

    // ---------- Löschen ----------

    suspend fun delete(eventId: Long, scope: EditScope?) {
        val removed = db.withTransaction {
            val event = events.get(eventId) ?: return@withTransaction emptyList<Long>()
            val seriesId = event.seriesId
            if (seriesId == null) {
                events.deleteIds(listOf(event.id))
                return@withTransaction listOf(event.id)
            }
            val all = events.forSeries(seriesId)
            when (scope ?: EditScope.THIS) {
                EditScope.THIS -> {
                    events.deleteIds(listOf(event.id))
                    if (all.size <= 1) series.delete(seriesId)
                    listOf(event.id)
                }
                EditScope.FOLLOWING -> {
                    val (keep, remove) = SeriesPlanner.splitAt(all, event.epochDay)
                    events.deleteIds(remove.map { it.id })
                    if (keep.isEmpty()) {
                        series.delete(seriesId)
                    } else {
                        series.get(seriesId)?.let {
                            series.update(it.copy(endEpochDay = event.epochDay - 1, durationOption = DurationOption.CUSTOM.name))
                        }
                    }
                    remove.map { it.id }
                }
                EditScope.ALL -> {
                    events.deleteIds(all.map { it.id })
                    series.delete(seriesId)
                    all.map { it.id }
                }
            }
        }
        afterChange(removed)
    }

    // ---------- Schnellaktionen ----------

    suspend fun setDone(eventId: Long, done: Boolean) {
        events.setDone(eventId, done, clock().toEpochMilli())
        afterChange(if (done) listOf(eventId) else emptyList())
    }

    suspend fun setReminderEnabled(eventId: Long, enabled: Boolean) {
        events.setReminderEnabled(eventId, enabled, clock().toEpochMilli())
        afterChange(if (!enabled) listOf(eventId) else emptyList())
    }

    private suspend fun afterChange(removedIds: List<Long>) {
        if (removedIds.isNotEmpty()) reminders.onEventsRemoved(removedIds)
        // Planung im App-Scope, damit sie auch nach dem Schließen eines Bildschirms abgeschlossen wird
        appScope.launch { reminders.sync() }
    }
}
