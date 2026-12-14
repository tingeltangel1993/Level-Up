package de.levelup.app.ui.editor

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.levelup.app.data.EventDraft
import de.levelup.app.data.EventRepository
import de.levelup.app.data.RepeatDraft
import de.levelup.app.domain.DurationOption
import de.levelup.app.domain.EditScope
import de.levelup.app.domain.RecurrenceCalculator
import de.levelup.app.domain.RecurrenceSummary
import de.levelup.app.domain.ReminderOffset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime

enum class EditorMode { CREATE, EDIT_SINGLE, EDIT_THIS, EDIT_FOLLOWING, EDIT_ALL }

data class EditorState(
    val loading: Boolean = true,
    val mode: EditorMode = EditorMode.CREATE,
    val title: String = "",
    val notes: String = "",
    val date: LocalDate = LocalDate.now(),
    val minuteOfDay: Int = 9 * 60,
    val reminderEnabled: Boolean = true,
    val offset: ReminderOffset = ReminderOffset.AT_TIME,
    val repeatEnabled: Boolean = false,
    val intervalText: String = "5",
    val duration: DurationOption = DurationOption.ONE_MONTH,
    val customEnd: LocalDate? = null,
    val titleError: String? = null,
    val repeatError: String? = null,
    val showConfirm: Boolean = false,
    val saving: Boolean = false,
    val finished: Boolean = false,
    val message: String? = null,
) {
    val isEdit: Boolean get() = mode != EditorMode.CREATE
    val repeatSectionVisible: Boolean get() = mode != EditorMode.EDIT_THIS
    /** Bei Serienbearbeitung muss die Wiederholung aktiv bleiben (Beenden geht über „Löschen“). */
    val repeatLocked: Boolean get() = mode == EditorMode.EDIT_FOLLOWING || mode == EditorMode.EDIT_ALL
    val intervalDays: Int? get() = intervalText.toIntOrNull()?.takeIf { it in 1..RecurrenceCalculator.MAX_INTERVAL_DAYS }

    val summary: RecurrenceSummary?
        get() {
            if (!repeatEnabled) return null
            val interval = intervalDays ?: return null
            return RecurrenceCalculator.summary(date, interval, duration, customEnd)
        }
}

class EditorViewModel(
    savedState: SavedStateHandle,
    private val repo: EventRepository,
) : ViewModel() {

    private val eventId: Long = savedState.get<Long>("eventId") ?: -1L
    private val scope: EditScope? = EditScope.fromName(savedState.get<String>("scope"))
    private val initialDay: Long = savedState.get<Long>("date") ?: Long.MIN_VALUE

    private val _state = MutableStateFlow(EditorState())
    val state: StateFlow<EditorState> = _state.asStateFlow()

    init {
        viewModelScope.launch { load() }
    }

    private suspend fun load() {
        if (eventId <= 0) {
            val date = if (initialDay != Long.MIN_VALUE) LocalDate.ofEpochDay(initialDay) else LocalDate.now()
            val now = LocalTime.now()
            val minute = if (date == LocalDate.now() && now.hour < 23) (now.hour + 1) * 60 else 9 * 60
            _state.value = EditorState(loading = false, mode = EditorMode.CREATE, date = date, minuteOfDay = minute)
            return
        }
        val event = repo.getEvent(eventId)
        if (event == null) {
            _state.value = EditorState(loading = false, finished = true)
            return
        }
        val series = event.seriesId?.let { repo.getSeries(it) }
        val base = EditorState(
            loading = false,
            title = event.title,
            notes = event.notes,
            date = event.date,
            minuteOfDay = event.minuteOfDay,
            reminderEnabled = event.reminderEnabled,
            offset = event.offset,
        )
        _state.value = when {
            series == null -> base.copy(mode = EditorMode.EDIT_SINGLE)
            scope == EditScope.ALL -> base.copy(
                mode = EditorMode.EDIT_ALL,
                title = series.title,
                notes = series.notes,
                date = series.startDate,
                minuteOfDay = series.minuteOfDay,
                reminderEnabled = series.reminderEnabled,
                offset = ReminderOffset.fromMinutes(series.reminderOffsetMinutes),
                repeatEnabled = true,
                intervalText = series.intervalDays.toString(),
                duration = DurationOption.fromName(series.durationOption),
                customEnd = series.endDate,
            )
            scope == EditScope.FOLLOWING -> base.copy(
                mode = EditorMode.EDIT_FOLLOWING,
                repeatEnabled = true,
                intervalText = series.intervalDays.toString(),
                duration = DurationOption.CUSTOM,
                customEnd = series.endDate,
            )
            else -> base.copy(mode = EditorMode.EDIT_THIS)
        }
    }

    fun setTitle(v: String) = _state.update { it.copy(title = v, titleError = null) }
    fun setNotes(v: String) = _state.update { it.copy(notes = v) }
    fun setDate(v: LocalDate) = _state.update { s ->
        // Ein eigenes Enddatum vor dem neuen Start wäre ungültig → mitziehen
        val end = s.customEnd?.let { if (it.isBefore(v)) v else it }
        s.copy(date = v, customEnd = end, repeatError = null)
    }
    fun setTime(hour: Int, minute: Int) = _state.update { it.copy(minuteOfDay = hour * 60 + minute) }
    fun setReminderEnabled(v: Boolean) = _state.update { it.copy(reminderEnabled = v) }
    fun setOffset(v: ReminderOffset) = _state.update { it.copy(offset = v, reminderEnabled = true) }
    fun setRepeatEnabled(v: Boolean) = _state.update { if (it.repeatLocked) it else it.copy(repeatEnabled = v, repeatError = null) }
    fun setIntervalText(v: String) = _state.update {
        it.copy(intervalText = v.filter(Char::isDigit).take(4), repeatError = null)
    }
    fun stepInterval(delta: Int) = _state.update {
        val current = it.intervalText.toIntOrNull() ?: 1
        val next = (current + delta).coerceIn(1, RecurrenceCalculator.MAX_INTERVAL_DAYS)
        it.copy(intervalText = next.toString(), repeatError = null)
    }
    fun setDuration(v: DurationOption) = _state.update {
        val end = if (v == DurationOption.CUSTOM && it.customEnd == null) it.date.plusMonths(1) else it.customEnd
        it.copy(duration = v, customEnd = end, repeatError = null)
    }
    fun setCustomEnd(v: LocalDate) = _state.update { it.copy(customEnd = v, duration = DurationOption.CUSTOM, repeatError = null) }
    fun dismissConfirm() = _state.update { it.copy(showConfirm = false) }
    fun consumeMessage() = _state.update { it.copy(message = null) }

    /** „Speichern“: validiert und zeigt bei Serien zuerst die Zusammenfassung. */
    fun onSave() {
        val s = _state.value
        if (s.saving || s.loading) return
        var titleError: String? = null
        var repeatError: String? = null
        if (s.title.isBlank()) titleError = "Bitte gib einen Titel ein"
        if (s.repeatEnabled) {
            val interval = s.intervalDays
            val summary = s.summary
            when {
                interval == null -> repeatError = "Bitte ein Intervall zwischen 1 und ${RecurrenceCalculator.MAX_INTERVAL_DAYS} Tagen eingeben"
                s.duration == DurationOption.CUSTOM && (s.customEnd == null || s.customEnd.isBefore(s.date)) ->
                    repeatError = "Das Enddatum muss nach dem Startdatum liegen"
                summary == null || summary.count == 0 -> repeatError = "Die Serie enthält keine Termine"
                summary?.truncated == true -> repeatError = "Maximal ${RecurrenceCalculator.MAX_OCCURRENCES} Termine pro Serie – bitte Intervall vergrößern oder Zeitraum verkürzen"
            }
        }
        if (titleError != null || repeatError != null) {
            _state.update { it.copy(titleError = titleError, repeatError = repeatError) }
            return
        }
        if (s.repeatEnabled) {
            _state.update { it.copy(showConfirm = true) }
        } else {
            persist()
        }
    }

    /** Endgültiges Speichern (bei Serien aus dem Bestätigungsfenster). */
    fun persist() {
        val s = _state.value
        if (s.saving) return
        _state.update { it.copy(saving = true) }
        val draft = EventDraft(
            title = s.title.trim(),
            notes = s.notes.trim(),
            date = s.date,
            minuteOfDay = s.minuteOfDay,
            reminderEnabled = s.reminderEnabled,
            offset = s.offset,
            repeat = if (s.repeatEnabled && s.mode != EditorMode.EDIT_THIS) {
                RepeatDraft(s.intervalDays ?: 1, s.duration, s.customEnd)
            } else {
                null
            },
        )
        viewModelScope.launch {
            try {
                if (s.mode == EditorMode.CREATE) repo.create(draft) else repo.update(eventId, draft, scope)
                _state.update { it.copy(saving = false, showConfirm = false, finished = true) }
            } catch (e: Exception) {
                _state.update { it.copy(saving = false, message = "Speichern fehlgeschlagen: ${e.message ?: "Unbekannter Fehler"}") }
            }
        }
    }
}
