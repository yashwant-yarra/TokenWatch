package com.tokenwatch.core.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.tokenwatch.core.ui.theme.Concourse
import com.tokenwatch.core.ui.theme.FieldLabel
import com.tokenwatch.core.ui.theme.Numeral
import com.tokenwatch.core.ui.theme.ProviderColors
import com.tokenwatch.core.ui.theme.signColors
import com.tokenwatch.core.util.Format
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.QuotaWindow
import java.time.Instant
import java.util.Locale

/** A provider's mark on a black square plate, the way a pictogram sits on a sign. */
@Composable
fun SignPlate(provider: AiProvider, size: Dp = 26.dp, muted: Boolean = false) {
    Box(
        Modifier.size(size).background(Concourse.SignInk),
        contentAlignment = Alignment.Center,
    ) {
        // Not connected: the plate stays black and its mark dims.
        Box(Modifier.alpha(if (muted) 0.45f else 1f)) { ProviderMark(provider, size = size * 0.6f, tint = Color.White) }
    }
}

/**
 * One quota window as a hung sign band: the provider-coloured length is what's left, the empty track
 * what's used. Type is black over the colour and ground-coloured over the track, so it reads across
 * both in either theme. [changed] inverts the track until the user has seen the new reading; [stale]
 * keeps the last reading in a dashed band. [accountLabel] tells apart accounts of one provider.
 */
@Composable
fun QuotaBand(
    window: QuotaWindow,
    now: Instant,
    limits: AlertLimits?,
    modifier: Modifier = Modifier,
    rank: Int? = null,
    showProvider: Boolean = true,
    stale: Boolean = false,
    changed: Boolean = false,
    accountLabel: String? = null,
    onClick: (() -> Unit)? = null,
) {
    val provider = window.provider
    val name = window.account.displayName
    val left = window.leftPercent
    val target = ((left ?: 0.0) / 100.0).toFloat()
    // Bands carry mass: a new reading slides the fill there and lets it overshoot a little before settling.
    val fill = remember { Animatable(if (motionEnabled()) 0f else target) }
    LaunchedEffect(target) {
        if (motionEnabled()) fill.animateTo(target, spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessLow)) else fill.snapTo(target)
    }
    val colors = MaterialTheme.colorScheme
    // A changed row holds black in both themes, its type lit in the provider's colour, until it has been seen.
    val track = if (changed) Concourse.SignInk else signColors().track
    val onTrack = if (changed) ProviderColors.band(window.account) else colors.onSurface
    // Stale bands stay opaque so their type keeps its contrast; the dashed frame and the stamp carry "stale".
    val band = ProviderColors.band(window.account)
    val past = window.isPastLine(limits)
    val line = limits?.forWindow(window)
    val tick = if (past) colors.error else colors.outline
    val dash = colors.outline
    val reset = window.resetsAt?.let { Format.backLabel(it, now) }
    val title = if (showProvider) name else window.label
    val meta = listOfNotNull(
        window.label.takeIf { showProvider },
        "changed".takeIf { changed },
        reset,
        // How old a stale reading is, so 9 hours ago never passes for just now.
        "read ${Format.ago(window.observedAt, now)}".takeIf { stale },
        // Last, so a long address is what gets cut off.
        accountLabel,
    ).joinToString(" · ")
    val description = buildString {
        append(name).append(' ').append(window.label).append(": ")
        append(left?.let { "${Format.percent(it)} left" } ?: "percentage not reported")
        reset?.let { append(". ").append(it) }
        line?.let { append(". Alert line at ${100 - it}% left") }
        if (past) append(". Past the alert line")
        if (changed) append(". Changed since you last looked")
        accountLabel?.let { append(". Account ").append(it) }
        if (stale) append(". Last reading, from ${Format.ago(window.observedAt, now)}")
    }
    val text: @Composable (Color) -> Unit = { ink ->
        Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 12.dp, top = 9.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically) {
            if (rank != null) {
                Text(String.format(Locale.US, "%02d", rank), style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.7f), modifier = Modifier.width(26.dp))
            }
            if (showProvider) {
                SignPlate(provider, 26.dp)
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = ink, maxLines = 2)
                    if (stale) StaleStamp(Modifier.padding(start = 6.dp))
                }
                if (meta.isNotEmpty()) {
                    // Wraps rather than cutting off the reset time at large text sizes.
                    Text(meta, style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            RollingText(left?.let(Format::percent) ?: "–", style = Numeral, color = ink)
        }
    }
    Box(
        modifier
            .fillMaxWidth()
            // Grows with large text instead of cramping it.
            .heightIn(min = 56.dp)
            .background(track)
            .drawBehind {
                val w = size.width * fill.value.coerceIn(0f, 1f)
                drawRect(band, size = Size(w, size.height))
                // The user's alert line: rim ink while clear, alert rose once the reading is past it.
                line?.let { drawAlertTick(size.width * (100 - it) / 100f, tick) }
                if (stale) drawDashedFrame(dash)
            }
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open $name", onClick = onClick) else Modifier)
            .clearAndSetSemantics { contentDescription = description },
        contentAlignment = Alignment.CenterStart,
    ) {
        text(onTrack)
        Box(
            Modifier
                .matchParentSize()
                .drawWithContent { clipRect(right = size.width * fill.value.coerceIn(0f, 1f)) { this@drawWithContent.drawContent() } },
            contentAlignment = Alignment.CenterStart,
        ) { text(Concourse.SignInk) }
    }
}

/** An account with no band to hang: not connected, or nothing reported. A dashed frame with its note. */
@Composable
fun EmptyBand(account: AccountKey, note: String, modifier: Modifier = Modifier, onClick: (() -> Unit)? = null) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val dash = MaterialTheme.colorScheme.outline
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .drawBehind { drawDashedFrame(dash) }
            .then(if (onClick != null) Modifier.clickable(role = Role.Button, onClickLabel = "Open ${account.displayName}", onClick = onClick) else Modifier)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        SignPlate(account.provider, 26.dp, muted = true)
        Column(Modifier.weight(1f)) {
            Text(account.displayName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold, fontSize = 15.sp), color = muted)
            Text(note, style = MaterialTheme.typography.bodySmall, color = muted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Text("–", style = Numeral, color = muted)
    }
}

/** A provider's windows as stacked bands, in a fixed order so they don't swap places between reads. */
@Composable
fun BandStack(windows: List<QuotaWindow>, now: Instant, limits: AlertLimits?, stale: Boolean, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        windows.sortedBy { it.windowType }.forEach { QuotaBand(it, now, limits, showProvider = false, stale = stale) }
    }
}

/** A small band for lists: track plus the account's coloured fill, faded when the reading is stale. */
@Composable
fun MiniBand(left: Double?, account: AccountKey, stale: Boolean, modifier: Modifier = Modifier) {
    val band = ProviderColors.band(account).let { if (stale) it.copy(alpha = 0.45f) else it }
    Box(
        modifier
            .size(44.dp, 10.dp)
            .background(signColors().track)
            .drawBehind { left?.let { drawRect(band, size = Size(size.width * (it / 100.0).toFloat().coerceIn(0f, 1f), size.height)) } },
    )
}

/** A failed read's mark: the last reading stays on the board, stamped rather than removed. */
@Composable
fun StaleStamp(modifier: Modifier = Modifier) {
    val alert = MaterialTheme.colorScheme.error
    // On its own ground-coloured plate, so it reads over any band.
    Text(
        "STALE",
        style = FieldLabel,
        color = alert,
        modifier = modifier.background(MaterialTheme.colorScheme.background).border(1.dp, alert).padding(horizontal = 4.dp, vertical = 1.dp),
    )
}

// Notches at the band's top and bottom edges, like a gauge mark, so the line never runs through the type.
private fun DrawScope.drawAlertTick(x: Float, color: Color) {
    val w = 3.dp.toPx()
    val h = 9.dp.toPx()
    drawRect(color, topLeft = Offset(x - w / 2, 0f), size = Size(w, h))
    drawRect(color, topLeft = Offset(x - w / 2, size.height - h), size = Size(w, h))
}

private fun DrawScope.drawDashedFrame(color: Color) {
    val w = 1.5.dp.toPx()
    drawRect(
        color,
        topLeft = Offset(w / 2, w / 2),
        size = Size(size.width - w, size.height - w),
        style = Stroke(width = w, pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx()))),
    )
}
