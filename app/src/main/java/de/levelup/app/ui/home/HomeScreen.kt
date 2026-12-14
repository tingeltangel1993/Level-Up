@file:OptIn(ExperimentalMaterial3Api::class)

package de.levelup.app.ui.home

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.outlined.EventAvailable
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.levelup.app.data.EventEntity
import de.levelup.app.domain.EventTime
import de.levelup.app.ui.Fmt
import de.levelup.app.ui.components.LevelUpLogo
import de.levelup.app.ui.components.ReliabilityStatus
import de.levelup.app.ui.components.SystemSettings
import de.levelup.app.ui.components.readReliabilityStatus
import de.levelup.app.ui.components.rememberNotificationPermissionAction
import de.levelup.app.ui.theme.BrandTextStyle
import de.levelup.app.ui.theme.LocalExtraColors
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.temporal.ChronoUnit

private const val CENTER_PAGE = 1200

@Composable
fun HomeScreen(
    vm: HomeViewModel,
    onOpenEvent: (Long) -> Unit,
    onCreate: (LocalDate) -> Unit,
    onSettings: () -> Unit,
) {
    val context = LocalContext.current
    val today by vm.today.collectAsStateWithLifecycle()
    val selected by vm.selected.collectAsStateWithLifecycle()
    val month by vm.month.collectAsStateWithLifecycle()
    val markers by vm.markers.collectAsStateWithLifecycle()
    val dayEvents by vm.dayEvents.collectAsStateWithLifecycle()
    val todayEvents by vm.todayEvents.collectAsStateWithLifecycle()
    val now by vm.now.collectAsStateWithLifecycle()

    var status by remember { mutableStateOf(readReliabilityStatus(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        vm.refreshClock()
        status = readReliabilityStatus(context)
    }
    val requestNotifications = rememberNotificationPermissionAction(context) { status = readReliabilityStatus(context) }

    val baseMonth = remember { YearMonth.now() }
    val pagerState = rememberPagerState(
        initialPage = CENTER_PAGE + ChronoUnit.MONTHS.between(baseMonth, month).toInt(),
        pageCount = { CENTER_PAGE * 2 + 1 },
    )
    val scope = rememberCoroutineScope()
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            vm.setMonth(baseMonth.plusMonths((page - CENTER_PAGE).toLong()))
        }
    }
    fun goToMonth(target: YearMonth) {
        val page = CENTER_PAGE + ChronoUnit.MONTHS.between(baseMonth, target).toInt()
        scope.launch { pagerState.animateScrollToPage(page) }
    }
    fun selectDate(date: LocalDate) {
        vm.select(date)
        val target = YearMonth.from(date)
        if (target != month) goToMonth(target)
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            FloatingActionButton(
                onClick = { onCreate(selected) },
                shape = RoundedCornerShape(22.dp),
                containerColor = MaterialTheme.colorScheme.primary,
                contentColor = MaterialTheme.colorScheme.onPrimary,
                modifier = Modifier.size(64.dp),
            ) {
                Icon(Icons.Rounded.Add, contentDescription = "Neuer Termin", modifier = Modifier.size(30.dp))
            }
        },
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 112.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "header") {
                Header(today = today, todayEvents = todayEvents, onSettings = onSettings)
            }
            if (!status.allGood) {
                item(key = "warning") {
                    ReliabilityWarning(
                        status = status,
                        onFixNotifications = requestNotifications,
                        onFixExact = { SystemSettings.open(context, SystemSettings.exactAlarmSettings(context)) },
                    )
                }
            }
            item(key = "calendar") {
                CalendarCard(
                    month = month,
                    today = today,
                    selected = selected,
                    markers = markers,
                    pager = { content ->
                        HorizontalPager(
                            state = pagerState,
                            beyondViewportPageCount = 1,
                            modifier = Modifier.fillMaxWidth(),
                        ) { page -> content(baseMonth.plusMonths((page - CENTER_PAGE).toLong())) }
                    },
                    onPrev = { goToMonth(month.minusMonths(1)) },
                    onNext = { goToMonth(month.plusMonths(1)) },
                    onSelect = ::selectDate,
                )
            }
            item(key = "agendaHeader") {
                AgendaHeader(
                    selected = selected,
                    today = today,
                    count = dayEvents?.size ?: 0,
                    onToday = { selectDate(today) },
                )
            }
            val events = dayEvents
            if (events != null && events.isEmpty()) {
                item(key = "empty") { EmptyDay(onCreate = { onCreate(selected) }) }
            } else if (events != null) {
                items(events, key = { it.id }) { event ->
                    EventRow(
                        event = event,
                        now = now,
                        onClick = { onOpenEvent(event.id) },
                        onToggleDone = { vm.toggleDone(event) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

// ---------------- Kopfbereich ----------------

@Composable
private fun Header(today: LocalDate, todayEvents: List<EventEntity>, onSettings: () -> Unit) {
    val greeting = when (LocalTime.now().hour) {
        in 5..10 -> "Guten Morgen"
        in 11..17 -> "Guten Tag"
        in 18..22 -> "Guten Abend"
        else -> "Gute Nacht"
    }
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LevelUpLogo()
            Spacer(Modifier.width(10.dp))
            Text("LEVEL UP", style = BrandTextStyle, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSettings) {
                Icon(Icons.Outlined.Settings, contentDescription = "Einstellungen", tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(18.dp))
        Text("$greeting.", style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.height(4.dp))
        Text(
            Fmt.full(today),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (todayEvents.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            DayProgress(done = todayEvents.count { it.isDone }, total = todayEvents.size)
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun DayProgress(done: Int, total: Int) {
    val progress by animateFloatAsState(if (total == 0) 0f else done.toFloat() / total, label = "progress")
    val complete = done == total
    Surface(shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (complete) "Tageslevel geschafft" else "Tageslevel",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (complete) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                )
                Spacer(Modifier.weight(1f))
                Text(
                    "$done / $total erledigt",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceContainerHighest,
                gapSize = 0.dp,
                drawStopIndicator = {},
            )
        }
    }
}

@Composable
private fun ReliabilityWarning(status: ReliabilityStatus, onFixNotifications: () -> Unit, onFixExact: () -> Unit) {
    Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.errorContainer) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.NotificationsOff, contentDescription = null, tint = MaterialTheme.colorScheme.onErrorContainer)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    if (!status.notifications) "Benachrichtigungen sind aus" else "Exakte Erinnerungen nicht erlaubt",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                )
                Text(
                    "Ohne diese Freigabe kann Level Up dich nicht erinnern.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer.copy(alpha = 0.8f),
                )
            }
            FilledTonalButton(onClick = if (!status.notifications) onFixNotifications else onFixExact) {
                Text("Erlauben")
            }
        }
    }
}

// ---------------- Kalender ----------------

@Composable
private fun CalendarCard(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    markers: Map<LocalDate, DayMarker>,
    pager: @Composable (content: @Composable (YearMonth) -> Unit) -> Unit,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelect: (LocalDate) -> Unit,
) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 8.dp)) {
                AnimatedContent(
                    targetState = month,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInVertically { if (forward) it / 2 else -it / 2 } + fadeIn()) togetherWith
                            (slideOutVertically { if (forward) -it / 2 else it / 2 } + fadeOut())
                    },
                    label = "month",
                    modifier = Modifier.weight(1f),
                ) { m ->
                    Text(Fmt.month(m), style = MaterialTheme.typography.titleLarge)
                }
                IconButton(onClick = onPrev) { Icon(Icons.Rounded.ChevronLeft, contentDescription = "Vorheriger Monat") }
                IconButton(onClick = onNext) { Icon(Icons.Rounded.ChevronRight, contentDescription = "Nächster Monat") }
            }
            Spacer(Modifier.height(6.dp))
            Row(Modifier.fillMaxWidth()) {
                listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So").forEach {
                    Text(
                        it,
                        modifier = Modifier.weight(1f),
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            pager { ym ->
                MonthGrid(month = ym, today = today, selected = selected, markers = markers, onSelect = onSelect)
            }
        }
    }
}

@Composable
private fun MonthGrid(
    month: YearMonth,
    today: LocalDate,
    selected: LocalDate,
    markers: Map<LocalDate, DayMarker>,
    onSelect: (LocalDate) -> Unit,
) {
    val first = month.atDay(1)
    val start = first.minusDays((first.dayOfWeek.value - 1).toLong())
    Column(Modifier.fillMaxWidth()) {
        for (week in 0 until 6) {
            Row(Modifier.fillMaxWidth()) {
                for (d in 0 until 7) {
                    val date = start.plusDays((week * 7 + d).toLong())
                    DayCell(
                        date = date,
                        inMonth = date.month == month.month,
                        isToday = date == today,
                        isSelected = date == selected,
                        marker = markers[date],
                        onClick = { onSelect(date) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    marker: DayMarker?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MaterialTheme.colorScheme
    val bg by animateColorAsState(
        when {
            isSelected -> colors.primary
            else -> Color.Transparent
        },
        label = "dayBg",
    )
    val textColor = when {
        isSelected -> colors.onPrimary
        isToday -> colors.primary
        !inMonth -> colors.onSurfaceVariant.copy(alpha = 0.35f)
        else -> colors.onSurface
    }
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .height(48.dp)
            .padding(2.dp)
            .clip(shape)
            .background(bg)
            .then(if (isToday && !isSelected) Modifier.border(1.5.dp, colors.primary, shape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                style = MaterialTheme.typography.bodyLarge.copy(
                    fontWeight = if (isToday || isSelected) FontWeight.Bold else FontWeight.Normal,
                    fontFeatureSettings = "tnum",
                ),
                color = textColor,
            )
            Spacer(Modifier.height(3.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), modifier = Modifier.height(5.dp)) {
                val count = (marker?.total ?: 0).coerceAtMost(3)
                repeat(count) {
                    val dotColor = when {
                        isSelected -> colors.onPrimary
                        marker?.allDone == true -> colors.onSurfaceVariant.copy(alpha = 0.5f)
                        !inMonth -> colors.primary.copy(alpha = 0.4f)
                        else -> colors.primary
                    }
                    Box(
                        Modifier
                            .size(5.dp)
                            .clip(CircleShape)
                            .background(dotColor),
                    )
                }
            }
        }
    }
}

// ---------------- Tagesübersicht ----------------

@Composable
private fun AgendaHeader(selected: LocalDate, today: LocalDate, count: Int, onToday: () -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, start = 4.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(Fmt.relativeDay(selected, today), style = MaterialTheme.typography.headlineSmall)
            val sub = buildString {
                if (selected == today || selected == today.plusDays(1) || selected == today.minusDays(1)) {
                    append(Fmt.dayMonth(selected)).append(" · ")
                }
                append(if (count == 0) "Keine Termine" else Fmt.times(count))
            }
            Text(sub, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(visible = selected != today) {
            TextButton(onClick = onToday) { Text("Heute") }
        }
    }
}

@Composable
private fun EmptyDay(onCreate: () -> Unit) {
    Surface(
        onClick = onCreate,
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(vertical = 28.dp, horizontal = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Outlined.EventAvailable,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary.copy(alpha = 0.8f),
                modifier = Modifier.size(32.dp),
            )
            Spacer(Modifier.height(10.dp))
            Text("Freier Tag", style = MaterialTheme.typography.titleMedium)
            Text(
                "Tippe hier oder auf + für einen neuen Termin.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@Composable
fun EventRow(
    event: EventEntity,
    now: Instant,
    onClick: () -> Unit,
    onToggleDone: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptics = LocalHapticFeedback.current
    val extra = LocalExtraColors.current
    val colors = MaterialTheme.colorScheme
    val past = event.isPast(now)
    val dimmed = event.isDone || past
    val barColor by animateColorAsState(
        when {
            event.isDone -> extra.pastContent.copy(alpha = 0.5f)
            past -> extra.pastContent
            else -> colors.primary
        },
        label = "bar",
    )
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.large,
        color = if (dimmed) colors.surfaceContainerLow else colors.surfaceContainer,
        modifier = modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier
                .height(androidx.compose.foundation.layout.IntrinsicSize.Min)
                .padding(start = 16.dp, end = 6.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                EventTime.formatTime(event.minuteOfDay),
                style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
                color = if (dimmed) extra.pastContent else colors.onSurface,
                modifier = Modifier.width(52.dp),
            )
            Box(
                Modifier
                    .padding(horizontal = 10.dp)
                    .width(3.dp)
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(barColor),
            )
            Column(
                Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
            ) {
                Text(
                    event.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (dimmed) extra.pastContent else colors.onSurface,
                    textDecoration = if (event.isDone) TextDecoration.LineThrough else null,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val hasMeta = event.seriesId != null || event.reminderEnabled || (past && !event.isDone) || event.notes.isNotBlank()
                if (hasMeta) {
                    Spacer(Modifier.height(4.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        if (past && !event.isDone) {
                            Text(
                                "Vorbei",
                                style = MaterialTheme.typography.labelSmall,
                                color = extra.pastContent,
                                modifier = Modifier
                                    .clip(RoundedCornerShape(6.dp))
                                    .background(colors.surfaceContainerHighest)
                                    .padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        if (event.seriesId != null) {
                            Icon(Icons.Rounded.Repeat, contentDescription = "Serie", tint = colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
                        }
                        if (event.reminderEnabled && !event.isDone) {
                            Icon(Icons.Rounded.Notifications, contentDescription = "Erinnerung", tint = colors.onSurfaceVariant, modifier = Modifier.size(15.dp))
                        }
                        if (event.notes.isNotBlank()) {
                            Text(
                                event.notes.lineSequence().first(),
                                style = MaterialTheme.typography.bodySmall,
                                color = colors.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.alpha(if (dimmed) 0.6f else 1f),
                            )
                        }
                    }
                }
            }
            IconButton(onClick = {
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                onToggleDone()
            }) {
                AnimatedContent(targetState = event.isDone, label = "check") { done ->
                    if (done) {
                        Icon(Icons.Rounded.CheckCircle, contentDescription = "Erledigt", tint = extra.success, modifier = Modifier.size(28.dp))
                    } else {
                        Icon(Icons.Rounded.RadioButtonUnchecked, contentDescription = "Als erledigt markieren", tint = colors.outline, modifier = Modifier.size(28.dp))
                    }
                }
            }
        }
    }
}
