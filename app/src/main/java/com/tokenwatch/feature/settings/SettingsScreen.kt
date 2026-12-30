package com.tokenwatch.feature.settings

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tokenwatch.BuildConfig
import com.tokenwatch.core.ui.components.Arrive
import com.tokenwatch.core.ui.components.BenchDialog
import com.tokenwatch.core.ui.components.GlassToggle
import com.tokenwatch.core.ui.components.Glyph
import com.tokenwatch.core.ui.components.GlyphButton
import com.tokenwatch.core.ui.components.InfoNote
import com.tokenwatch.core.ui.components.LoadingState
import com.tokenwatch.core.ui.components.LocalBottomBarPadding
import com.tokenwatch.core.ui.components.PlateButton
import com.tokenwatch.core.ui.components.PlateStyle
import com.tokenwatch.core.ui.components.ScaleSelector
import com.tokenwatch.core.ui.components.ScaleSlider
import com.tokenwatch.core.ui.components.Section
import com.tokenwatch.core.ui.components.TopLevelBar
import com.tokenwatch.core.ui.components.rememberHaptics
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.AppSettings
import com.tokenwatch.feature.widget.CustomWidgetConfig
import com.tokenwatch.feature.widget.CustomWidgets
import com.tokenwatch.feature.widget.WidgetKind
import com.tokenwatch.feature.tile.UsageTile
import com.tokenwatch.domain.model.ThemeMode

@Composable
fun SettingsScreen(viewModel: SettingsViewModel = hiltViewModel()) {
    val settings by viewModel.settings.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.events.collect { event ->
            when (event) {
                is SettingsEvent.Message -> snackbar.showSnackbar(event.text)
            }
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = { TopLevelBar("Settings") },
        // Messages arrive as an ink slip, not a platform snackbar.
        snackbarHost = {
            SnackbarHost(snackbar) { data ->
                Text(
                    data.visuals.message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier
                        .padding(horizontal = 20.dp, vertical = 12.dp)
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.onSurface, RoundedCornerShape(3.dp))
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                )
            }
        },
    ) { padding ->
        val current = settings
        if (current == null) {
            LoadingState(Modifier.padding(padding))
        } else {
            SettingsBody(current, viewModel, Modifier.padding(padding))
        }
    }
}

@Composable
private fun SettingsBody(settings: AppSettings, vm: SettingsViewModel, modifier: Modifier) {
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val context = LocalContext.current
    val notificationPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setUsageAlerts(granted)
    }
    val resetPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        vm.setResetAlerts(granted)
    }
    val needsPermission = { enabled: Boolean ->
        enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
    }
    val enableAlerts = { enabled: Boolean ->
        if (needsPermission(enabled)) notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.setUsageAlerts(enabled)
    }
    val enableResetAlerts = { enabled: Boolean ->
        if (needsPermission(enabled)) resetPermission.launch(Manifest.permission.POST_NOTIFICATIONS) else vm.setResetAlerts(enabled)
    }

    LazyColumn(
        modifier = modifier,
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp + LocalBottomBarPadding.current),
    ) {
        item {
            Arrive(0) {
                Section(title = "Theme") {
                    ScaleSelector(ThemeMode.entries, settings.themeMode, { it.label }, vm::setTheme)
                }
            }
        }

        item {
            Arrive(1) {
                Section(title = "Colors") {
                    val accounts by vm.accounts.collectAsStateWithLifecycle()
                    AccountColors(accounts, settings.colors, vm::setColor)
                }
            }
        }

        item {
            Arrive(1) {
                Section(title = "Background refresh") {
                    val enabled = settings.refreshIntervalMinutes > 0
                    ToggleRow(
                        "Refresh in the background",
                        if (enabled) "Every ${minutesLabel(settings.refreshIntervalMinutes)}" else "Off",
                        enabled,
                    ) { on -> vm.setRefreshInterval(if (on) DEFAULT_REFRESH_MINUTES else 0) }
                    if (enabled) RefreshIntervalScale(settings.refreshIntervalMinutes, vm::setRefreshInterval)
                    InfoNote(
                        "Re-reads each connected account's usage page using the sign-in saved in the app, " +
                            "even when the app is closed. Android may run it later than set to save battery, " +
                            "especially at short intervals.",
                    )
                    if (enabled) BatteryOptimizationHint()
                }
            }
        }

        item {
            Arrive(2) {
                Section(title = "Usage alerts") {
                    ToggleRow(
                        "Notify near usage limits",
                        "When a session or weekly window gets down to the amount left below",
                        settings.usageAlertsEnabled,
                        enableAlerts,
                    )
                    if (settings.usageAlertsEnabled) {
                        LabeledGroup("Session: alert at % left") {
                            ScaleSelector(alertOptions(settings.sessionAlertPercent), settings.sessionAlertPercent, { "${100 - it}%" }, vm::setSessionAlert)
                        }
                        LabeledGroup("Weekly: alert at % left") {
                            ScaleSelector(alertOptions(settings.weeklyAlertPercent), settings.weeklyAlertPercent, { "${100 - it}%" }, vm::setWeeklyAlert)
                        }
                        if (settings.refreshIntervalMinutes == 0) {
                            InfoNote("Alerts are checked whenever usage is read. Turn on background refresh to get them while the app is closed.")
                        }
                    }
                }
            }
        }

        item {
            Arrive(3) {
                Section(title = "Limit resets") {
                    ToggleRow(
                        "Notify when a limit resets",
                        "Re-reads the account at each reset time and tells you once the page shows usage is back",
                        settings.resetAlertsEnabled,
                        enableResetAlerts,
                    )
                }
            }
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            item {
                Arrive(4) {
                    Section(title = "Quick Settings") {
                        Text(
                            "A tile with the limit closest to running out. Tap it to re-read.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        PlateButton("Add tile", { UsageTile.requestAdd(context) }, Modifier.fillMaxWidth(), style = PlateStyle.OUTLINE)
                    }
                }
            }
        }

        item {
            Arrive(5) {
                Section(title = "Widget order") {
                    val accounts by vm.accounts.collectAsStateWithLifecycle()
                    WidgetOrder(accounts, vm::moveAccount)
                }
            }
        }

        item {
            Arrive(6) {
                Section(title = "Custom widget") {
                    val accounts by vm.accounts.collectAsStateWithLifecycle()
                    CustomWidgetBuilder(accounts)
                }
            }
        }

        item {
            Arrive(7) {
                Section(title = "Your data") {
                    PlateButton("Delete usage and sign-ins", { confirm = "history" }, Modifier.fillMaxWidth(), style = PlateStyle.OUTLINE)
                }
            }
        }

        item {
            Text(
                "Version ${BuildConfig.VERSION_NAME}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
            )
        }
    }

    when (confirm) {
        "history" -> BenchDialog(
            title = "Delete usage and sign-ins?",
            text = "Usage stored on this device and all web data in the app, including provider sign-ins, " +
                "are removed. You'll need to sign in to each provider again.",
            confirmLabel = "Delete all",
            onConfirm = { confirm = null; vm.deleteLocalHistory() },
            onDismiss = { confirm = null },
        )
    }
}

/**
 * While Android still battery-optimizes the app, background refresh gets delayed or skipped when the phone is idle.
 * Play doesn't allow asking for the exemption directly, so this opens the app's settings, where battery use can be
 * set to Unrestricted. Hidden once that's done; rechecked when returning to the app.
 */
@Composable
private fun BatteryOptimizationHint() {
    val context = LocalContext.current
    val power = remember { context.getSystemService(PowerManager::class.java) }
    var unrestricted by remember { mutableStateOf(power.isIgnoringBatteryOptimizations(context.packageName)) }
    LifecycleResumeEffect(Unit) {
        unrestricted = power.isIgnoringBatteryOptimizations(context.packageName)
        onPauseOrDispose {}
    }
    if (unrestricted) return
    InfoNote("Battery optimization is on for TokenWatch, so refreshes can be late or skipped while the phone is idle. Set battery use to Unrestricted to keep them on time.")
    PlateButton(
        "Open battery settings",
        {
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            )
        },
        Modifier.fillMaxWidth(),
        style = PlateStyle.OUTLINE,
    )
}

/** The accounts in the order every widget shows them, each with arrows to move it. */
@Composable
private fun WidgetOrder(accounts: List<AccountKey>, onMove: (index: Int, by: Int) -> Unit) {
    Text(
        "The order accounts appear in every widget, including ones already on your home screen.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Column {
        accounts.forEachIndexed { i, account ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(account.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                if (i > 0) GlyphButton(Glyph.CHEVRON, "Move ${account.displayName} up", { onMove(i, -1) }, Modifier.rotate(-90f))
                // The last row keeps the gap so every up arrow stays in one column.
                if (i < accounts.lastIndex) {
                    GlyphButton(Glyph.CHEVRON, "Move ${account.displayName} down", { onMove(i, 1) }, Modifier.rotate(90f))
                } else {
                    Spacer(Modifier.width(48.dp))
                }
            }
        }
    }
}

/** Picks a style and accounts, then asks the launcher to place a widget with them. */
@Composable
private fun CustomWidgetBuilder(accounts: List<AccountKey>) {
    val context = LocalContext.current
    if (!remember { CustomWidgets.canPin(context) }) {
        InfoNote("This home screen can't place widgets from an app. Add TokenWatch's Custom widget from its widget list instead.")
        return
    }
    var kind by rememberSaveable { mutableStateOf(WidgetKind.COMBINED) }
    var picked by rememberSaveable { mutableStateOf(AiProvider.entries.take(CustomWidgetConfig.MAX_SHOWN).map { AccountKey(it) }) }
    val config = CustomWidgetConfig(kind, accounts.filter { it in picked })
    val full = config.shown.size >= CustomWidgetConfig.MAX_SHOWN
    LabeledGroup("Style") {
        ScaleSelector(WidgetKind.entries, kind, { styleLabel(it) }, { kind = it })
    }
    accounts.forEach { account ->
        val included = account in picked
        ToggleRow(
            account.displayName,
            when {
                included && account.provider !in kind.providers -> "No session window, so not shown in this style"
                account in config.shown -> "Shown"
                full -> "Not shown. A widget fits ${CustomWidgetConfig.MAX_SHOWN} accounts, so turn one off first."
                else -> "Not shown"
            },
            included,
        ) { on -> if (!on || !full) picked = accounts.filter { if (it == account) on else it in picked } }
    }
    PlateButton(
        "Add widget",
        { CustomWidgets.requestPin(context, config) },
        Modifier.fillMaxWidth(),
        style = PlateStyle.OUTLINE,
        enabled = config.shown.isNotEmpty(),
    )
}

private fun styleLabel(kind: WidgetKind) = when (kind) {
    WidgetKind.SESSION -> "Session"
    WidgetKind.WEEKLY -> "Weekly"
    WidgetKind.COMBINED -> "Both"
}

/** A small label with its control directly under it, so the pair reads as one setting. */
@Composable
private fun LabeledGroup(label: String, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        content()
    }
}

/** The whole row is the toggle (48dp+), with the drawn lever at its end. */
@Composable
private fun ToggleRow(title: String, subtitle: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    val haptics = rememberHaptics()
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch) { haptics.tick(); onChange(it) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        GlassToggle(checked)
    }
}

private const val DEFAULT_REFRESH_MINUTES = 15
private const val MAX_REFRESH_MINUTES = 30
private val ALERT_OPTIONS = listOf(75, 80, 90, 95)

/** The alert choices (as percent used); a value saved before the list was trimmed stays visible and selected. */
private fun alertOptions(current: Int) = (ALERT_OPTIONS + current).distinct().sorted()

private fun minutesLabel(minutes: Int) = if (minutes == 1) "1 minute" else "$minutes minutes"

/** 1 to 30 minutes on a ruled scale. Saves when the drag ends, so each step doesn't reschedule. */
@Composable
private fun RefreshIntervalScale(minutes: Int, onChange: (Int) -> Unit) {
    var value by remember(minutes) { mutableIntStateOf(minutes) }
    Column {
        ScaleSlider(
            value = value,
            range = 1..MAX_REFRESH_MINUTES,
            onValueChange = { value = it },
            onValueChangeFinished = { if (value != minutes) onChange(value) },
            stateLabel = { "Every ${minutesLabel(it)}" },
        )
        Row {
            Text("1 min", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
            Text("$MAX_REFRESH_MINUTES min", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
