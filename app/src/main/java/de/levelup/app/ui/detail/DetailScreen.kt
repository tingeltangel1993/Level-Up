@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalCoroutinesApi::class)

package de.levelup.app.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import de.levelup.app.data.EventEntity
import de.levelup.app.data.EventRepository
import de.levelup.app.data.SeriesEntity
import de.levelup.app.domain.EditScope
import de.levelup.app.domain.EventTime
import de.levelup.app.ui.Fmt
import de.levelup.app.ui.components.InfoRow
import de.levelup.app.ui.components.ScopeDialog
import de.levelup.app.ui.components.SectionCard
import de.levelup.app.ui.theme.LocalExtraColors
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant

sealed interface DetailState {
    data object Loading : DetailState
    data object Gone : DetailState
    data class Ready(
        val event: EventEntity,
        val series: SeriesEntity?,
        val position: Int?,
        val seriesCount: Int?,
    ) : DetailState
}

class DetailViewModel(private val eventId: Long, private val repo: EventRepository) : ViewModel() {

    private val _closed = MutableStateFlow(false)
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

    val state: StateFlow<DetailState> = repo.observeEvent(eventId)
        .flatMapLatest { event ->
            val seriesId = event?.seriesId
            when {
                event == null -> flowOf<DetailState>(DetailState.Gone)
                seriesId == null -> flowOf<DetailState>(DetailState.Ready(event, null, null, null))
                else -> repo.observeSeries(seriesId).flatMapLatest { series ->
                    repo.observeSeriesEvents(seriesId).map<List<EventEntity>, DetailState> { list ->
                        val index = list.indexOfFirst { it.id == event.id }
                        DetailState.Ready(event, series, if (index >= 0) index + 1 else null, list.size)
                    }
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DetailState.Loading)

    fun toggleDone(event: EventEntity) {
        viewModelScope.launch { repo.setDone(event.id, !event.isDone) }
    }

    fun setReminder(event: EventEntity, enabled: Boolean) {
        viewModelScope.launch { repo.setReminderEnabled(event.id, enabled) }
    }

    fun delete(scope: EditScope?) {
        viewModelScope.launch {
            repo.delete(eventId, scope)
            _closed.value = true
        }
    }
}

@Composable
fun DetailScreen(
    vm: DetailViewModel,
    onBack: () -> Unit,
    onEdit: (EditScope?) -> Unit,
) {
    val state by vm.state.collectAsStateWithLifecycle()
    val closed by vm.closed.collectAsStateWithLifecycle()
    LaunchedEffect(closed, state) {
        if (closed || state == DetailState.Gone) onBack()
    }

    var scopeDialog by rememberSaveable { mutableStateOf<String?>(null) } // "edit" | "delete"
    var confirmDelete by rememberSaveable { mutableStateOf(false) }

    val ready = state as? DetailState.Ready
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück") }
                },
                actions = {
                    if (ready != null) {
                        IconButton(onClick = {
                            if (ready.event.seriesId != null) scopeDialog = "edit" else onEdit(null)
                        }) { Icon(Icons.Outlined.Edit, contentDescription = "Bearbeiten") }
                        IconButton(onClick = {
                            if (ready.event.seriesId != null) scopeDialog = "delete" else confirmDelete = true
                        }) { Icon(Icons.Outlined.Delete, contentDescription = "Löschen") }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (ready == null) {
            Box(Modifier.fillMaxSize())
            return@Scaffold
        }
        val event = ready.event
        val extra = LocalExtraColors.current
        val past = event.isPast(Instant.now())
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Column {
                val status = when {
                    event.isDone -> "Erledigt"
                    past -> "Vergangen"
                    else -> "Anstehend"
                }
                Text(
                    status.uppercase(),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (event.isDone || !past) MaterialTheme.colorScheme.primary else extra.pastContent,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    event.title,
                    style = MaterialTheme.typography.headlineLarge,
                    textDecoration = if (event.isDone) TextDecoration.LineThrough else null,
                    color = if (event.isDone) extra.pastContent else MaterialTheme.colorScheme.onSurface,
                )
            }

            SectionCard(title = null) {
                InfoRow(Icons.Outlined.CalendarToday, "Datum", Fmt.full(event.date))
                InfoRow(Icons.Outlined.Schedule, "Uhrzeit", EventTime.formatTime(event.minuteOfDay) + " Uhr")
                val series = ready.series
                if (series != null) {
                    val position = if (ready.position != null && ready.seriesCount != null) " · Termin ${ready.position} von ${ready.seriesCount}" else ""
                    InfoRow(
                        Icons.Rounded.Repeat,
                        "Wiederholung",
                        "${Fmt.interval(series.intervalDays)} bis ${Fmt.numeric(series.endDate)}$position" +
                            if (event.isModified) "\nEinzeln angepasst" else "",
                    )
                }
                InfoRow(
                    icon = Icons.Outlined.Notifications,
                    label = "Erinnerung",
                    value = if (event.reminderEnabled) event.offset.label else "Deaktiviert",
                    trailing = {
                        Switch(checked = event.reminderEnabled, onCheckedChange = { vm.setReminder(event, it) })
                    },
                )
            }

            if (event.notes.isNotBlank()) {
                SectionCard(title = "Notizen") {
                    Row(verticalAlignment = Alignment.Top) {
                        Icon(
                            Icons.Outlined.Description,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(20.dp),
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(event.notes, style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }

            Spacer(Modifier.height(4.dp))
            if (event.isDone) {
                OutlinedButton(
                    onClick = { vm.toggleDone(event) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) { Text("Als offen markieren", style = MaterialTheme.typography.titleMedium) }
            } else {
                Button(
                    onClick = { vm.toggleDone(event) },
                    shape = MaterialTheme.shapes.medium,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(56.dp),
                ) {
                    Icon(Icons.Rounded.Check, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("Als erledigt markieren", style = MaterialTheme.typography.titleMedium)
                }
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }

    when (scopeDialog) {
        "edit" -> ScopeDialog(
            title = "Serientermin bearbeiten",
            text = "Welche Termine möchtest du ändern?",
            destructive = false,
            onSelect = { scope ->
                scopeDialog = null
                onEdit(scope)
            },
            onDismiss = { scopeDialog = null },
        )
        "delete" -> ScopeDialog(
            title = "Serientermin löschen",
            text = "Welche Termine möchtest du löschen?",
            destructive = true,
            onSelect = { scope ->
                scopeDialog = null
                vm.delete(scope)
            },
            onDismiss = { scopeDialog = null },
        )
    }
    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("Termin löschen?") },
            text = { Text("Der Termin und seine Erinnerung werden entfernt.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDelete = false
                    vm.delete(null)
                }) { Text("Löschen", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("Abbrechen") } },
        )
    }
}
