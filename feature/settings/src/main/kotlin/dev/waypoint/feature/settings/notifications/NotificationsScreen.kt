package dev.waypoint.feature.settings.notifications

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.content.ContextCompat
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.waypoint.core.designsystem.component.SectionCard
import dev.waypoint.core.designsystem.theme.Spacing
import dev.waypoint.core.designsystem.theme.WaypointTheme
import dev.waypoint.core.model.NotificationGroup
import dev.waypoint.core.model.NotificationKind
import dev.waypoint.core.model.NotificationSettings

@Composable
internal fun NotificationsRoute(onBack: () -> Unit, vm: NotificationsViewModel = hiltViewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    NotificationsScreen(state, onBack, vm::set, vm::setGroup)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun NotificationsScreen(
    state: NotificationsUiState,
    onBack: () -> Unit,
    onToggle: (NotificationKind, Boolean) -> Unit,
    onToggleGroup: (NotificationGroup, Boolean) -> Unit,
) {
    Scaffold(
        containerColor = WaypointTheme.colors.background,
        topBar = {
            TopAppBar(
                title = { Text("Notifications") },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back") } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = WaypointTheme.colors.background),
            )
        },
    ) { padding ->
        if (state.loading) return@Scaffold
        LazyColumn(
            Modifier.padding(padding).fillMaxSize(),
            contentPadding = PaddingValues(start = Spacing.screenGutter, end = Spacing.screenGutter, bottom = Spacing.xl),
            verticalArrangement = Arrangement.spacedBy(Spacing.md),
        ) {
            item("permission") { PermissionCard() }
            item("summary") {
                Text(
                    "${state.prefs.enabledCount} of ${NotificationKind.entries.size} on. Switch off anything that isn't useful; " +
                        "reminder alarms are cancelled straight away.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = WaypointTheme.colors.textSecondary,
                )
            }
            NotificationGroup.entries.forEach { g ->
                item(g.name) { GroupCard(g, state.prefs, onToggle, onToggleGroup) }
            }
            item("footer") { Footer() }
        }
    }
}

@Composable
private fun GroupCard(group: NotificationGroup, prefs: NotificationSettings, onToggle: (NotificationKind, Boolean) -> Unit, onToggleGroup: (NotificationGroup, Boolean) -> Unit) {
    val kinds = NotificationKind.entries.filter { it.group == group }
    val on = kinds.count(prefs::isOn)
    SectionCard {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(group.label, style = MaterialTheme.typography.titleMedium)
                Text("$on of ${kinds.size} on", style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
            }
            if (kinds.size > 1) {
                TextButton(onClick = { onToggleGroup(group, on < kinds.size) }) { Text(if (on < kinds.size) "All on" else "All off") }
            }
        }
        kinds.forEach { k ->
            HorizontalDivider(color = WaypointTheme.colors.outline, modifier = Modifier.padding(vertical = Spacing.xs))
            Row(Modifier.fillMaxWidth().padding(vertical = Spacing.xs), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).padding(end = Spacing.md)) {
                    Text(k.label, style = MaterialTheme.typography.bodyLarge)
                    Text(k.description, style = MaterialTheme.typography.bodySmall, color = WaypointTheme.colors.textTertiary)
                }
                Switch(checked = prefs.isOn(k), onCheckedChange = { onToggle(k, it) })
            }
        }
    }
}

/** If Android itself blocks notifications, none of the switches below matter: say so first. */
@Composable
private fun PermissionCard() {
    val context = LocalContext.current
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { tick++ }
    val granted = remember(tick) { allowed(context) }
    if (granted) return
    SectionCard(accent = WaypointTheme.colors.statusCancelled) {
        Text("Android is blocking Waypoint's notifications", style = MaterialTheme.typography.titleMedium, color = WaypointTheme.colors.statusCancelled)
        Text("Nothing below will reach you until they're allowed.", style = MaterialTheme.typography.bodyMedium, color = WaypointTheme.colors.textSecondary)
        Button(
            onClick = {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) launcher.launch(Manifest.permission.POST_NOTIFICATIONS) else openSystem(context)
            },
            modifier = Modifier.padding(top = Spacing.sm),
        ) { Text("Allow notifications") }
    }
}

@Composable
private fun Footer() {
    val context = LocalContext.current
    Column {
        Text(
            "These switches apply to every flight and stay. A flight's own notification switches (in its booking) can turn things off for just that flight. " +
                "Quiet hours and the delay threshold are under Settings → Alerts.",
            style = MaterialTheme.typography.bodySmall,
            color = WaypointTheme.colors.textTertiary,
        )
        TextButton(onClick = { openSystem(context) }) { Text("Sound & vibration per type (Android settings)") }
    }
}

private fun allowed(context: Context): Boolean {
    val runtime = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    return runtime && androidx.core.app.NotificationManagerCompat.from(context).areNotificationsEnabled()
}

private fun openSystem(context: Context) {
    runCatching {
        context.startActivity(
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }
}
