@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)

package de.levelup.app.ui.editor

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarToday
import androidx.compose.material.icons.outlined.Event
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material3.BasicAlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.levelup.app.domain.DurationOption
import de.levelup.app.domain.EventTime
import de.levelup.app.domain.RecurrenceSummary
import de.levelup.app.domain.ReminderOffset
import de.levelup.app.ui.Fmt
import de.levelup.app.ui.components.InfoRow
import de.levelup.app.ui.components.SectionCard
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@Composable
fun EditorScreen(vm: EditorViewModel, onClose: () -> Unit) {
    val state by vm.state.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(state.finished) { if (state.finished) onClose() }
    LaunchedEffect(state.message) {
        state.message?.let {
            snackbar.showSnackbar(it)
            vm.consumeMessage()
        }
    }

    var datePickerFor by rememberSaveable { mutableStateOf<String?>(null) } // "start" | "end"
    var showTimePicker by rememberSaveable { mutableStateOf(false) }

    val title = when (state.mode) {
        EditorMode.CREATE -> "Neuer Termin"
        EditorMode.EDIT_ALL -> "Serie bearbeiten"
        else -> "Termin bearbeiten"
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onClose) { Icon(Icons.Rounded.Close, contentDescription = "Schließen") }
                },
                actions = {
                    TextButton(onClick = vm::onSave, enabled = !state.loading && !state.saving) {
                        Text(if (state.repeatEnabled) "Weiter" else "Speichern")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            ScopeBanner(state.mode)

            OutlinedTextField(
                value = state.title,
                onValueChange = vm::setTitle,
                label = { Text("Titel") },
                placeholder = { Text("z. B. Nahrungsergänzung einnehmen") },
                singleLine = true,
                isError = state.titleError != null,
                supportingText = state.titleError?.let { { Text(it) } },
                textStyle = MaterialTheme.typography.titleMedium,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = state.notes,
                onValueChange = vm::setNotes,
                label = { Text("Notizen (optional)") },
                minLines = 2,
                maxLines = 6,
                shape = MaterialTheme.shapes.medium,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth(),
            )

            SectionCard(title = "Wann") {
                InfoRow(
                    icon = Icons.Outlined.CalendarToday,
                    label = if (state.repeatEnabled) "Startdatum" else "Datum",
                    value = Fmt.full(state.date),
                    onClick = { datePickerFor = "start" },
                )
                InfoRow(
                    icon = Icons.Outlined.Schedule,
                    label = "Uhrzeit",
                    value = EventTime.formatTime(state.minuteOfDay) + " Uhr",
                    onClick = { showTimePicker = true },
                )
            }

            ReminderSection(state, vm)

            if (state.repeatSectionVisible) {
                RepeatSection(state, vm, onPickEnd = { datePickerFor = "end" })
            }

            Button(
                onClick = vm::onSave,
                enabled = !state.saving,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(
                    if (state.repeatEnabled) "Weiter zur Übersicht" else if (state.isEdit) "Änderungen speichern" else "Termin speichern",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(24.dp))
        }
    }

    datePickerFor?.let { target ->
        val initial = if (target == "end") state.customEnd ?: state.date.plusMonths(1) else state.date
        DateDialog(
            initial = initial,
            onDismiss = { datePickerFor = null },
            onConfirm = { picked ->
                if (target == "end") vm.setCustomEnd(picked) else vm.setDate(picked)
                datePickerFor = null
            },
        )
    }
    if (showTimePicker) {
        TimeDialog(
            minuteOfDay = state.minuteOfDay,
            onDismiss = { showTimePicker = false },
            onConfirm = { h, m ->
                vm.setTime(h, m)
                showTimePicker = false
            },
        )
    }
    if (state.showConfirm) {
        state.summary?.let { summary ->
            ConfirmSheet(state = state, summary = summary, onDismiss = vm::dismissConfirm, onConfirm = vm::persist)
        }
    }
}

@Composable
private fun ScopeBanner(mode: EditorMode) {
    val text = when (mode) {
        EditorMode.EDIT_THIS -> "Änderungen gelten nur für diesen einzelnen Termin der Serie."
        EditorMode.EDIT_FOLLOWING -> "Änderungen gelten für diesen und alle zukünftigen Termine. Frühere Termine bleiben unverändert."
        EditorMode.EDIT_ALL -> "Änderungen gelten für die gesamte Serie. Bereits vergangene Termine bleiben erhalten."
        else -> return
    }
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.secondaryContainer) {
        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.Info, contentDescription = null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
            Spacer(Modifier.width(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSecondaryContainer)
        }
    }
}

@Composable
private fun ReminderSection(state: EditorState, vm: EditorViewModel) {
    SectionCard(title = "Erinnerung") {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Push-Benachrichtigung", style = MaterialTheme.typography.bodyLarge)
                Text(
                    if (state.reminderEnabled) state.offset.label else "Deaktiviert",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Switch(checked = state.reminderEnabled, onCheckedChange = vm::setReminderEnabled)
        }
        AnimatedVisibility(
            visible = state.reminderEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(top = 12.dp),
            ) {
                ReminderOffset.entries.forEach { offset ->
                    FilterChip(
                        selected = state.offset == offset,
                        onClick = { vm.setOffset(offset) },
                        label = { Text(offset.label) },
                        shape = MaterialTheme.shapes.small,
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }
    }
}

@Composable
private fun RepeatSection(state: EditorState, vm: EditorViewModel, onPickEnd: () -> Unit) {
    SectionCard(title = "Wiederholung") {
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
            SegmentedButton(
                selected = !state.repeatEnabled,
                onClick = { vm.setRepeatEnabled(false) },
                enabled = !state.repeatLocked,
                shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                label = { Text("Keine") },
            )
            SegmentedButton(
                selected = state.repeatEnabled,
                onClick = { vm.setRepeatEnabled(true) },
                shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                icon = { Icon(Icons.Rounded.Repeat, contentDescription = null, modifier = Modifier.size(18.dp)) },
                label = { Text("Individuell") },
            )
        }

        AnimatedVisibility(
            visible = state.repeatEnabled,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            Column(Modifier.padding(top = 18.dp)) {
                Text("Intervall", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("Alle", style = MaterialTheme.typography.titleMedium)
                    Spacer(Modifier.width(12.dp))
                    FilledTonalIconButton(onClick = { vm.stepInterval(-1) }) {
                        Icon(Icons.Rounded.Remove, contentDescription = "Weniger")
                    }
                    OutlinedTextField(
                        value = state.intervalText,
                        onValueChange = vm::setIntervalText,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.titleLarge.copy(textAlign = TextAlign.Center, fontWeight = FontWeight.SemiBold),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier
                            .width(92.dp)
                            .padding(horizontal = 8.dp),
                    )
                    FilledTonalIconButton(onClick = { vm.stepInterval(1) }) {
                        Icon(Icons.Rounded.Add, contentDescription = "Mehr")
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(if (state.intervalText == "1") "Tag" else "Tage", style = MaterialTheme.typography.titleMedium)
                }
                Spacer(Modifier.height(10.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(2, 3, 5, 7, 14, 30).forEach { n ->
                        FilterChip(
                            selected = state.intervalText == n.toString(),
                            onClick = { vm.setIntervalText(n.toString()) },
                            label = { Text("$n") },
                            shape = MaterialTheme.shapes.small,
                        )
                    }
                }

                Spacer(Modifier.height(18.dp))
                Text("Dauer", style = MaterialTheme.typography.labelLarge)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    DurationOption.entries.forEach { option ->
                        FilterChip(
                            selected = state.duration == option,
                            onClick = { if (option == DurationOption.CUSTOM) { vm.setDuration(option); onPickEnd() } else vm.setDuration(option) },
                            label = { Text(option.label) },
                            shape = MaterialTheme.shapes.small,
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
                if (state.duration == DurationOption.CUSTOM) {
                    InfoRow(
                        icon = Icons.Outlined.Event,
                        label = "Enddatum",
                        value = state.customEnd?.let { Fmt.full(it) } ?: "Auswählen",
                        onClick = onPickEnd,
                        modifier = Modifier.padding(top = 6.dp),
                    )
                }

                Spacer(Modifier.height(14.dp))
                val summary = state.summary
                val previewText = when {
                    state.repeatError != null -> state.repeatError
                    summary == null -> "Bitte ein gültiges Intervall eingeben"
                    summary.count == 0 -> "Keine Termine im gewählten Zeitraum"
                    summary.truncated -> "Zu viele Termine (max. 1000)"
                    else -> "${Fmt.times(summary.count)} · letzter am ${Fmt.short(summary.last!!)}"
                }
                val isError = state.repeatError != null || summary == null || summary.count == 0 || summary.truncated
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = if (isError) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(
                        previewText,
                        style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium),
                        color = if (isError) MaterialTheme.colorScheme.onErrorContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }
}

// ---------------- Dialoge ----------------

@Composable
private fun DateDialog(initial: LocalDate, onDismiss: () -> Unit, onConfirm: (LocalDate) -> Unit) {
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = pickerState.selectedDateMillis
                if (millis != null) onConfirm(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()) else onDismiss()
            }) { Text("Übernehmen") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Abbrechen") } },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
private fun TimeDialog(minuteOfDay: Int, onDismiss: () -> Unit, onConfirm: (Int, Int) -> Unit) {
    val pickerState = rememberTimePickerState(
        initialHour = minuteOfDay / 60,
        initialMinute = minuteOfDay % 60,
        is24Hour = true,
    )
    BasicAlertDialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    "Uhrzeit wählen",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 20.dp),
                )
                TimePicker(state = pickerState)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onDismiss) { Text("Abbrechen") }
                    TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) { Text("Übernehmen") }
                }
            }
        }
    }
}

@Composable
private fun ConfirmSheet(
    state: EditorState,
    summary: RecurrenceSummary,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showAll by remember { mutableStateOf(false) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp)
                .padding(bottom = 24.dp),
        ) {
            Text(
                state.title.trim(),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(6.dp))
            Text(
                if (state.mode == EditorMode.CREATE) {
                    "Dein Termin wird insgesamt ${summary.count}-mal in deinem Kalender eingetragen."
                } else {
                    "Deine Serie umfasst danach insgesamt ${summary.count} Termine."
                },
                style = MaterialTheme.typography.headlineSmall,
            )
            if (state.mode == EditorMode.EDIT_ALL) {
                Spacer(Modifier.height(6.dp))
                Text(
                    "Bereits vergangene Termine bleiben unverändert erhalten.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(18.dp))

            val time = EventTime.formatTime(state.minuteOfDay) + " Uhr"
            val durationText = if (summary.durationOption == DurationOption.CUSTOM) {
                "${summary.totalDays} Tage (${Fmt.numeric(summary.periodStart)} – ${Fmt.numeric(summary.periodEnd)})"
            } else {
                "${summary.durationOption.label} (${Fmt.numeric(summary.periodStart)} – ${Fmt.numeric(summary.periodEnd)})"
            }
            Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Column(Modifier.padding(horizontal = 18.dp, vertical = 8.dp)) {
                    SummaryLine("Erster Termin", "${Fmt.short(summary.first!!)} · $time")
                    SummaryLine("Wiederholungsintervall", Fmt.interval(summary.intervalDays))
                    SummaryLine("Letzter Termin", "${Fmt.short(summary.last!!)} · $time")
                    SummaryLine(
                        "Anzahl der Termine",
                        "${summary.count} (${summary.count - 1} Wiederholung${if (summary.count - 1 == 1) "" else "en"})",
                    )
                    SummaryLine("Gesamtdauer", durationText)
                    SummaryLine("Erinnerung", if (state.reminderEnabled) state.offset.label else "Aus", last = true)
                }
            }

            TextButton(onClick = { showAll = !showAll }, modifier = Modifier.padding(top = 6.dp)) {
                Text(if (showAll) "Terminliste ausblenden" else "Alle ${summary.count} Termine anzeigen")
            }
            AnimatedVisibility(visible = showAll) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        Modifier
                            .heightIn(max = 260.dp)
                            .verticalScroll(rememberScrollState())
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        summary.dates.forEachIndexed { i, d ->
                            Row {
                                Text(
                                    "${i + 1}.",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.width(44.dp),
                                )
                                Text(Fmt.full(d), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))
            Button(
                onClick = onConfirm,
                enabled = !state.saving,
                shape = MaterialTheme.shapes.medium,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                if (state.saving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(22.dp),
                        strokeWidth = 2.5.dp,
                        color = MaterialTheme.colorScheme.onPrimary,
                    )
                } else {
                    Text(
                        if (state.mode == EditorMode.CREATE) "Termine erstellen" else "Änderungen speichern",
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
            }
            TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) { Text("Zurück") }
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, last: Boolean = false) {
    Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.Top) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1.3f),
        )
    }
    if (!last) {
        androidx.compose.material3.HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}
