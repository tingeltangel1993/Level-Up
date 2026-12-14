package de.levelup.app.ui.home

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import de.levelup.app.data.EventEntity
import de.levelup.app.data.EventRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth

data class DayMarker(val total: Int, val done: Int) {
    val allDone: Boolean get() = total > 0 && done == total
}

@OptIn(ExperimentalCoroutinesApi::class)
class HomeViewModel(private val repo: EventRepository) : ViewModel() {

    private val _today = MutableStateFlow(LocalDate.now())
    val today: StateFlow<LocalDate> = _today.asStateFlow()

    private val _selected = MutableStateFlow(LocalDate.now())
    val selected: StateFlow<LocalDate> = _selected.asStateFlow()

    private val _month = MutableStateFlow(YearMonth.now())
    val month: StateFlow<YearMonth> = _month.asStateFlow()

    private val _now = MutableStateFlow(Instant.now())
    val now: StateFlow<Instant> = _now.asStateFlow()

    /** Markierungen für den sichtbaren Monat inkl. Nachbarmonaten (für flüssiges Wischen). */
    val markers: StateFlow<Map<LocalDate, DayMarker>> = _month
        .flatMapLatest { m ->
            repo.observeRange(m.minusMonths(1).atDay(1).minusDays(7), m.plusMonths(1).atEndOfMonth().plusDays(7))
        }
        .map { list -> list.groupBy { it.date }.mapValues { (_, l) -> DayMarker(l.size, l.count { it.isDone }) } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    val dayEvents: StateFlow<List<EventEntity>?> = _selected
        .flatMapLatest { d -> repo.observeRange(d, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val todayEvents: StateFlow<List<EventEntity>> = _today
        .flatMapLatest { d -> repo.observeRange(d, d) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    init {
        viewModelScope.launch {
            while (isActive) {
                delay(30_000)
                refreshClock()
            }
        }
    }

    /** Aktualisiert „jetzt“ (vergangen/anstehend) und springt nach Mitternacht auf den neuen Tag. */
    fun refreshClock() {
        _now.value = Instant.now()
        val newToday = LocalDate.now()
        if (newToday != _today.value) {
            val wasOnToday = _selected.value == _today.value
            _today.value = newToday
            if (wasOnToday) _selected.value = newToday
        }
    }

    fun select(date: LocalDate) {
        _selected.value = date
    }

    fun setMonth(month: YearMonth) {
        _month.value = month
    }

    fun toggleDone(event: EventEntity) {
        viewModelScope.launch { repo.setDone(event.id, !event.isDone) }
    }
}
