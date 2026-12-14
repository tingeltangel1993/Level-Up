@file:OptIn(ExperimentalMaterial3Api::class)

package de.levelup.app.ui.settings

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.outlined.Alarm
import androidx.compose.material.icons.outlined.BatteryAlert
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Notifications
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import de.levelup.app.AppContainer
import de.levelup.app.BuildConfig
import de.levelup.app.ThemeMode
import de.levelup.app.ui.components.LevelUpLogo
import de.levelup.app.ui.components.SectionCard
import de.levelup.app.ui.components.SystemSettings
import de.levelup.app.ui.components.readReliabilityStatus
import de.levelup.app.ui.components.rememberNotificationPermissionAction
import de.levelup.app.ui.theme.BrandTextStyle
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(container: AppContainer, onBack: () -> Unit) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(readReliabilityStatus(context)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        status = readReliabilityStatus(context)
        container.appScope.launch { container.scheduler.sync() }
    }
    val requestNotifications = rememberNotificationPermissionAction(context) { status = readReliabilityStatus(context) }
    val theme by container.settings.theme.collectAsStateWithLifecycle()
    val eventCount by container.repository.observeEventCount().collectAsStateWithLifecycle(0)
    val seriesCount by container.repository.observeSeriesCount().collectAsStateWithLifecycle(0)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("Einstellungen") },
                navigationIcon = {
                    IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Zurück") }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background),
            )
        },
    ) { padding ->
        Column(
            Modifier
                .padding(padding)
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            SectionCard(title = "Zuverlässige Erinnerungen") {
                StatusRow(
                    icon = Icons.Outlined.Notifications,
                    title = "Benachrichtigungen",
                    ok = status.notifications,
                    okText = "Erlaubt",
                    badText = "Nicht erlaubt – Erinnerungen bleiben stumm",
                    action = if (!status.notifications) ("Erlauben" to requestNotifications) else null,
                )
                StatusRow(
                    icon = Icons.Outlined.Alarm,
                    title = "Exakte Alarme",
                    ok = status.exactAlarms,
                    okText = "Aktiv – Erinnerungen kommen pünktlich",
                    badText = "Nicht erlaubt – Erinnerungen können sich verspäten",
                    action = if (!status.exactAlarms) {
                        "Erlauben" to { SystemSettings.open(context, SystemSettings.exactAlarmSettings(context)) }
                    } else {
                        null
                    },
                )
                StatusRow(
                    icon = Icons.Outlined.BatteryAlert,
                    title = "Akkuoptimierung",
                    ok = status.batteryUnrestricted,
                    okText = "Ausgenommen – optimal",
                    badText = "Aktiv – Samsung kann die App im Hintergrund einschränken",
                    action = if (!status.batteryUnrestricted) {
                        "Ausnehmen" to { SystemSettings.open(context, SystemSettings.batteryOptimization(context)) }
                    } else {
                        null
                    },
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    "Tipp für dein Galaxy S23 Ultra: Einstellungen → Akku → Hintergrundnutzungslimits → " +
                        "„Nie schlafende Apps“ → Level Up hinzufügen. Und unter Apps → Level Up → Akku „Nicht eingeschränkt“ wählen.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = {
                            container.notifier.showTest()
                            if (!container.notifier.canPost()) {
                                Toast.makeText(context, "Benachrichtigungen sind nicht erlaubt", Toast.LENGTH_SHORT).show()
                            }
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Sofort testen") }
                    FilledTonalButton(
                        onClick = {
                            container.scheduler.scheduleTest(60_000)
                            Toast.makeText(
                                context,
                                "Test in 1 Minute – App schließen und Handy sperren",
                                Toast.LENGTH_LONG,
                            ).show()
                        },
                        modifier = Modifier.weight(1f),
                    ) { Text("Test in 1 Min.") }
                }
            }

            SectionCard(title = "Darstellung") {
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    ThemeMode.entries.forEachIndexed { index, mode ->
                        SegmentedButton(
                            selected = theme == mode,
                            onClick = { container.settings.setTheme(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, ThemeMode.entries.size),
                            label = { Text(mode.label) },
                        )
                    }
                }
            }

            SectionCard(title = "Datenschutz") {
                Row(verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(12.dp))
                    Text(
                        "Alle Termine liegen ausschließlich lokal auf diesem Gerät. Kein Konto, keine Cloud, keine Server, " +
                            "keine Internetberechtigung.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    "$eventCount Termine · $seriesCount Serien gespeichert",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                LevelUpLogo(size = 44.dp)
                Spacer(Modifier.height(10.dp))
                Text("LEVEL UP", style = BrandTextStyle, color = MaterialTheme.colorScheme.primary)
                Text(
                    "Version ${BuildConfig.VERSION_NAME}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.navigationBarsPadding().height(16.dp))
        }
    }
}

@Composable
private fun StatusRow(
    icon: ImageVector,
    title: String,
    ok: Boolean,
    okText: String,
    badText: String,
    action: Pair<String, () -> Unit>?,
) {
    Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Spacer(Modifier.width(6.dp))
                Icon(
                    if (ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error,
                    contentDescription = null,
                    tint = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(16.dp),
                )
            }
            Text(
                if (ok) okText else badText,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (action != null) {
            Spacer(Modifier.width(8.dp))
            FilledTonalButton(onClick = action.second) { Text(action.first) }
        }
    }
}
