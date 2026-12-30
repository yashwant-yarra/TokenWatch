package com.tokenwatch.feature.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.tokenwatch.R
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.BoardRefreshIndicator
import com.tokenwatch.core.ui.components.EmptyBand
import com.tokenwatch.core.ui.components.ErrataSlip
import com.tokenwatch.core.ui.components.Glyph
import com.tokenwatch.core.ui.components.LoadingState
import com.tokenwatch.core.ui.components.LocalBottomBarPadding
import com.tokenwatch.core.ui.components.MessageState
import com.tokenwatch.core.ui.components.QuotaBand
import com.tokenwatch.core.ui.components.RollingText
import com.tokenwatch.core.ui.components.SignPlate
import com.tokenwatch.core.ui.components.TopLevelBar
import com.tokenwatch.core.ui.components.isPastLine
import com.tokenwatch.core.ui.components.leftPercent
import com.tokenwatch.core.ui.components.needsReconnect
import com.tokenwatch.core.ui.components.pullGap
import com.tokenwatch.core.ui.components.rememberHaptics
import com.tokenwatch.core.ui.theme.Concourse
import com.tokenwatch.core.ui.theme.FieldLabel
import com.tokenwatch.core.ui.theme.Monumental
import com.tokenwatch.core.ui.theme.ProviderColors
import com.tokenwatch.core.ui.theme.TokenWatchTheme
import com.tokenwatch.core.util.Format
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.QuotaWindow
import java.time.Instant
import java.util.Locale

@Composable
fun DashboardScreen(
    onProviderClick: (AccountKey) -> Unit,
    onOpenConnections: () -> Unit,
    onSignIn: (AccountKey) -> Unit,
    viewModel: DashboardViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    // Leaving the board counts as having seen it: changed rows hold until then.
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { if (state is DashboardUiState.Content) viewModel.markSeen() }
    DashboardContent(state, viewModel::refreshAll, onSignIn, onProviderClick, onOpenConnections)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardContent(
    state: DashboardUiState,
    onRefreshAll: () -> Unit,
    onSignIn: (AccountKey) -> Unit,
    onProviderClick: (AccountKey) -> Unit,
    onOpenConnections: () -> Unit,
) {
    val content = state as? DashboardUiState.Content
    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        topBar = {
            TopLevelBar(
                stringResource(R.string.app_name),
                // Names the oldest reading honestly: "all read" only while every reading is fresh.
                note = content?.lastUpdated?.let { (if (content.isStale) "oldest read " else "all read ") + Format.ago(it, content.now) },
            )
        },
    ) { padding ->
        val modifier = Modifier.padding(padding)
        when (state) {
            DashboardUiState.Loading -> LoadingState(modifier)
            DashboardUiState.Empty -> MessageState(
                glyph = Glyph.USAGE,
                title = "No accounts connected yet",
                message = "Connect Claude, Codex, Gemini, Copilot, Grok or Antigravity to see how much of each limit is left and when it comes back.",
                actionLabel = "Connect an account",
                onAction = onOpenConnections,
                modifier = modifier,
            )
            is DashboardUiState.Error -> MessageState(
                glyph = Glyph.ALERT,
                title = "Usage couldn't be read",
                message = state.message,
                actionLabel = "Open accounts",
                onAction = onOpenConnections,
                modifier = modifier,
            )
            is DashboardUiState.Content -> {
                val pull = rememberPullToRefreshState()
                // A soft knock when a pull's reading lands.
                val haptics = rememberHaptics()
                var wasRefreshing by remember { mutableStateOf(false) }
                LaunchedEffect(state.isRefreshing) {
                    if (wasRefreshing && !state.isRefreshing) haptics.confirm()
                    wasRefreshing = state.isRefreshing
                }
                val pass = state.rows.passWindow()
                // One slip per page that failed, not one for each side of Antigravity.
                val failures = state.providers.filter { it.isActive && it.lastFailure != null && it.account == it.account.source }
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = onRefreshAll,
                    state = pull,
                    modifier = modifier,
                    indicator = { BoardRefreshIndicator(pull, state.isRefreshing) },
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .pullGap(pull, state.isRefreshing),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp + LocalBottomBarPadding.current),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        item(key = "pass") {
                            // The header's "all read … ago" already carries how old the oldest reading is.
                            Box(Modifier.padding(bottom = 14.dp)) {
                                Pass(state, pass, onRefreshAll, onClick = { pass?.let { onProviderClick(it.account) } })
                            }
                        }
                        items(failures, key = { "slip-" + it.account.id }) { snapshot ->
                            val failure = snapshot.lastFailure ?: return@items
                            ErrataSlip(
                                account = snapshot.account,
                                failure = failure,
                                now = state.now,
                                actionLabel = if (failure.needsReconnect) "Sign in" else null,
                                onAction = { onSignIn(snapshot.account) },
                                modifier = Modifier.animateItem(),
                            )
                        }
                        item(key = "head") { BoardHead() }
                        var rank = 0
                        val ranks = state.rows.map { row -> if (row is BoardRow.Band && row.window.leftPercent != null) ++rank else null }
                        items(state.rows.size, key = { i -> state.rows[i].let { if (it is BoardRow.Band) it.window.key.toString() else "empty-" + it.account.id } }) { i ->
                            when (val row = state.rows[i]) {
                                is BoardRow.Band -> QuotaBand(
                                    window = row.window,
                                    now = state.now,
                                    limits = state.limits,
                                    rank = ranks[i],
                                    stale = row.stale,
                                    changed = row.window.key in state.changed,
                                    accountLabel = row.accountLabel,
                                    onClick = { onProviderClick(row.account) },
                                    // Re-ranking slides rows to their new place instead of jumping.
                                    modifier = Modifier.animateItem(),
                                )
                                is BoardRow.Empty -> EmptyBand(row.account, row.note, Modifier.animateItem(), onClick = { onProviderClick(row.account) })
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * The riskiest limit, issued as a pass in its provider's colour: what runs out next, its plan, when it
 * comes back and the user's line, with the percent left on a torn-off stub.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Pass(state: DashboardUiState.Content, band: BoardRow.Band?, onRefresh: () -> Unit, onClick: () -> Unit) {
    val windows = state.providers.filter { it.isActive }.flatMap { s -> s.quotaWindows.map { s.account to it } }
    val sentence = verdict(windows, state.limits, state.now)
    // The first thing a screen reader lands on; pulling is the only refresh gesture, so it's offered here too.
    val a11y = Modifier.semantics(mergeDescendants = true) {
        liveRegion = LiveRegionMode.Polite
        customActions = listOf(CustomAccessibilityAction("Refresh usage") { onRefresh(); true })
    }
    if (band == null) {
        Text(sentence, style = MaterialTheme.typography.bodyLarge, modifier = a11y.padding(vertical = 8.dp))
        return
    }
    val window = band.window
    val provider = window.provider
    val name = window.account.displayName
    val ink = Concourse.SignInk
    val ground = MaterialTheme.colorScheme.background
    val snapshot = state.providers.first { it.account == window.account }
    val line = state.limits?.forWindow(window)
    val past = window.isPastLine(state.limits)
    val stub = 124.dp
    Row(
        Modifier
            .fillMaxWidth()
            .background(ProviderColors.band(window.account))
            .clickable(onClickLabel = "Open $name", role = Role.Button, onClick = onClick)
            .drawWithContent {
                drawContent()
                // The perforation: two punched notches and a dashed tear line.
                val x = size.width - stub.toPx()
                val r = 7.dp.toPx()
                drawCircle(ground, r, Offset(x, 0f))
                drawCircle(ground, r, Offset(x, size.height))
                drawLine(
                    ink, Offset(x, r + 3.dp.toPx()), Offset(x, size.height - r - 3.dp.toPx()), strokeWidth = 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())),
                )
            }
            // No live region here: the sentence carries a countdown, which would re-announce every minute.
            .clearAndSetSemantics {
                contentDescription = sentence
                customActions = listOf(CustomAccessibilityAction("Refresh usage") { onRefresh(); true })
            },
    ) {
        Column(Modifier.weight(1f).padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                SignPlate(provider, 30.dp)
                Text(
                    "$name ${window.label.lowercase(Locale.getDefault())} runs out next",
                    // Balanced lines, so "next" never sits alone.
                    style = MaterialTheme.typography.titleLarge.copy(lineBreak = LineBreak.Heading),
                    color = ink,
                    modifier = Modifier.semantics { heading() },
                )
            }
            // Facts wrap under each other at large text sizes rather than clipping.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.connection.planName?.let { Fact("Plan", it) }
                Fact("Back", window.resetsAt?.let { Format.backLabel(it, state.now).removePrefix("back ") } ?: "not shown")
                Fact("Your line", line?.let { "${100 - it}% left" } ?: "alerts off")
            }
            val tag = when {
                band.stale -> "LAST READING"
                past -> if (state.limits == null) "NEARLY OUT" else "PAST YOUR LINE"
                window.isNearLine(state.limits) -> "NEAR YOUR LINE"
                else -> null
            }
            if (tag != null) {
                // The one place the alert rose fills a shape on this screen.
                Text(
                    tag,
                    style = FieldLabel,
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.background(MaterialTheme.colorScheme.error).padding(horizontal = 6.dp, vertical = 3.dp),
                )
            }
        }
        Column(
            Modifier.width(stub).align(Alignment.CenterVertically).padding(horizontal = 12.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.Center,
        ) {
            Text("LEFT", style = FieldLabel, color = ink)
            Row(verticalAlignment = Alignment.Bottom) {
                val figure = Format.percent(window.leftPercent ?: 0.0).removeSuffix("%")
                // Three digits only fit the stub a size down.
                RollingText(figure, style = if (figure.length > 2) Monumental.copy(fontSize = 46.sp) else Monumental, color = ink)
                Text("%", style = MaterialTheme.typography.headlineSmall, color = ink, modifier = Modifier.padding(start = 1.dp, bottom = 8.dp))
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Column {
        Text(label.uppercase(Locale.getDefault()), style = FieldLabel, color = Concourse.SignInk.copy(alpha = 0.72f))
        Text(value, style = MaterialTheme.typography.labelLarge, color = Concourse.SignInk)
    }
}

/** The board's column heads, as on a departures board. */
@Composable
private fun BoardHead() {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 12.dp, bottom = 2.dp).clearAndSetSemantics { }) {
        Text("#", style = FieldLabel, color = muted, modifier = Modifier.width(26.dp))
        Text("LIMIT", style = FieldLabel, color = muted, modifier = Modifier.weight(1f))
        Text("LEFT", style = FieldLabel, color = muted, textAlign = TextAlign.End)
    }
}

/** How close (in percentage points) a window may come to its alert line before it stops being "all clear". */
private const val NEAR_LINE_POINTS = 10

/** Within [NEAR_LINE_POINTS] of the user's alert line (or past it). False when alerts are off. */
internal fun QuotaWindow.isNearLine(limits: AlertLimits?): Boolean {
    val line = limits?.forWindow(this) ?: return false
    return (usedPercent ?: return false) >= line - NEAR_LINE_POINTS
}

/**
 * The dashboard's one-line answer to "can I keep going, and until when?". A window past its line
 * leads, then one close to it; otherwise it's all clear and names the lowest window. The reset
 * time is added only when the page gave one that is still ahead.
 */
internal fun verdict(windows: List<Pair<AccountKey, QuotaWindow>>, limits: AlertLimits?, now: Instant): String {
    val read = windows.filter { it.second.leftPercent != null }.sortedBy { it.second.leftPercent }
    if (read.isEmpty()) return "No readings yet. Pull down to read them."
    fun near(window: QuotaWindow) = window.isNearLine(limits)
    val (account, window) = read.firstOrNull { it.second.isPastLine(limits) } ?: read.firstOrNull { near(it.second) } ?: read.first()
    val name = "${account.displayName} ${window.label.lowercase(Locale.getDefault())}"
    val reading = "${Format.percent(window.leftPercent ?: 0.0)} left" +
        (window.resetsAt?.takeIf { it.isAfter(now) }?.let { ", " + Format.resetLabel(it, now).replaceFirstChar(Char::lowercaseChar) } ?: "")
    return when {
        window.isPastLine(limits) && limits == null -> "$name is nearly out: $reading."
        window.isPastLine(limits) -> "${name.replaceFirstChar(Char::uppercaseChar)} is past your line: $reading."
        near(window) -> "${name.replaceFirstChar(Char::uppercaseChar)} is close to your line: $reading."
        else -> "All clear. Lowest is $name, $reading."
    }
}

@Preview(name = "Dashboard, light")
@Preview(name = "Dashboard, dark", uiMode = android.content.res.Configuration.UI_MODE_NIGHT_YES)
@Composable
private fun DashboardEmptyPreview() {
    TokenWatchTheme(darkTheme = isSystemInDarkTheme(), tints = emptyMap()) {
        DashboardContent(DashboardUiState.Empty, {}, {}, {}, {})
    }
}
