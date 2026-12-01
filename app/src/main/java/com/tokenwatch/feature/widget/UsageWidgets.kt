package com.tokenwatch.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.tokenwatch.MainActivity
import com.tokenwatch.R
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.GlassLook
import com.tokenwatch.core.ui.components.alertLimits
import com.tokenwatch.core.ui.components.drawGlass
import com.tokenwatch.core.ui.components.isPastLine
import com.tokenwatch.core.ui.theme.ProviderColors
import com.tokenwatch.core.util.Format
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.AppSettings
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.QuotaWindowType
import com.tokenwatch.domain.repository.SettingsRepository
import com.tokenwatch.domain.repository.UsageRepository
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/** Long windows (weekly or monthly) share a widget, grouped the way alert limits are. */
enum class WidgetKind(val title: String, val includes: (QuotaWindowType) -> Boolean, val providers: List<AiProvider>) {
    // Copilot and Grok have no session window, so they would always be empty glasses here.
    SESSION(
        "Current session",
        { it == QuotaWindowType.ROLLING_HOURS || it == QuotaWindowType.DAILY },
        AiProvider.entries - AiProvider.COPILOT - AiProvider.GROK,
    ),
    WEEKLY("Weekly", { it.usesWeeklyLimit }, AiProvider.entries),
    // Session as the glass and weekly as a bar; see combinedMeters.
    COMBINED("Current session", SESSION.includes, AiProvider.entries),
}

/**
 * One glass. A null percent means not connected or not reported, shown as an empty dashed glass, never as 0%.
 * [windowLabel] is the page's own name for the window ("Monthly credits"), when there is one.
 * [alertUsed] is the user's alert line for this window (null when alerts are off) and [pastLine] whether
 * usage has crossed it, by the same rule as the app ([isPastLine]).
 */
data class WidgetMeter(
    val provider: AiProvider,
    val usedPercent: Double?,
    val windowLabel: String? = null,
    val alertUsed: Int? = null,
    val pastLine: Boolean = false,
) {
    val leftPercent: Double? get() = usedPercent?.let { (100.0 - it).coerceIn(0.0, 100.0) }
}

/** One meter per provider, always in the same order, so glasses never swap places. */
fun widgetMeters(
    snapshots: List<ProviderSnapshot>,
    kind: WidgetKind,
    limits: AlertLimits? = null,
    providers: List<AiProvider> = kind.providers,
): List<WidgetMeter> =
    providers.map { provider ->
        val snapshot = snapshots.firstOrNull { it.provider == provider }?.takeIf { it.isActive }
        val window = snapshot?.quotaWindows?.firstOrNull { kind.includes(it.windowType) }
        WidgetMeter(provider, window?.usedPercent, window?.label, window?.let { limits?.forWindow(it) }, window?.isPastLine(limits) == true)
    }

/**
 * The combined widget's (glass, bar) per provider: the session window as the glass and the weekly one as
 * the bar. A provider without a session window (Copilot's monthly credits) shows its long window in both.
 */
fun combinedMeters(
    snapshots: List<ProviderSnapshot>,
    limits: AlertLimits? = null,
    providers: List<AiProvider> = WidgetKind.COMBINED.providers,
): List<Pair<WidgetMeter, WidgetMeter>> =
    widgetMeters(snapshots, WidgetKind.COMBINED, limits, providers).zip(widgetMeters(snapshots, WidgetKind.WEEKLY, limits, providers)) { session, weekly ->
        (if (session.windowLabel != null) session else weekly) to weekly
    }

object UsageWidgets {
    private val meterIds = listOf(R.id.meter_0, R.id.meter_1, R.id.meter_2, R.id.meter_3, R.id.meter_4)
    private val columnIds = listOf(R.id.meter_column_0, R.id.meter_column_1, R.id.meter_column_2, R.id.meter_column_3, R.id.meter_column_4)

    /** The built-in widgets; the custom one takes its kind from each widget's saved config. */
    private val fixed = mapOf(
        SessionWidgetReceiver::class.java to WidgetKind.SESSION,
        WeeklyWidgetReceiver::class.java to WidgetKind.WEEKLY,
        CombinedWidgetReceiver::class.java to WidgetKind.COMBINED,
    )

    /** Redraws every placed widget of every kind. Called whenever cached usage, alert limits or custom widgets change. */
    fun updateAll(context: Context, snapshots: List<ProviderSnapshot>, settings: AppSettings) {
        val manager = AppWidgetManager.getInstance(context)
        (fixed.keys + CustomWidgetReceiver::class.java).forEach { receiver ->
            draw(context, manager, receiver, manager.getAppWidgetIds(ComponentName(context, receiver)), snapshots, settings)
        }
    }

    fun draw(context: Context, manager: AppWidgetManager, receiver: Class<*>, ids: IntArray, snapshots: List<ProviderSnapshot>, settings: AppSettings) {
        val limits = settings.alertLimits()
        ids.forEach { id ->
            val config = fixed[receiver]?.let(CustomWidgetConfig::of) ?: CustomWidgetConfig.decode(settings.customWidgets[id])
            manager.updateAppWidget(id, render(context, config, snapshots, limits))
        }
    }

    fun render(context: Context, config: CustomWidgetConfig, snapshots: List<ProviderSnapshot>, limits: AlertLimits?): RemoteViews {
        val isDark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val views = RemoteViews(context.packageName, R.layout.widget_usage)
        val kind = config.kind
        val meters = if (kind == WidgetKind.COMBINED) {
            combinedMeters(snapshots, limits, config.shown)
        } else {
            widgetMeters(snapshots, kind, limits, config.shown).map { it to null }
        }
        columnIds.forEachIndexed { i, column -> views.setViewVisibility(column, if (i < meters.size) View.VISIBLE else View.GONE) }
        meters.forEachIndexed { i, (meter, bar) ->
            views.setImageViewBitmap(meterIds[i], glass(context, meter, isDark, bar))
            views.setContentDescription(
                meterIds[i],
                meter.provider.displayName + " " + describe(meter, kind.title) +
                    // Copilot's glass and bar are the same window, so it's read once.
                    (bar?.takeIf { it !== meter }?.let { ", " + describe(it, WidgetKind.WEEKLY.title) } ?: ""),
            )
        }
        val open = PendingIntent.getActivity(
            context,
            0,
            Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        views.setOnClickPendingIntent(R.id.widget_root, open)
        return views
    }

    private fun describe(meter: WidgetMeter, fallback: String) =
        "${(meter.windowLabel ?: fallback).lowercase()}: " + (meter.leftPercent?.let { "${Format.percent(it)} left" } ?: "not available")

    // A glass and its reading in one bitmap, drawn for the theme at render time with the app's own
    // glass drawing; a light/dark switch shows on the next usage update. With [bar], the weekly bar
    // takes the place of the "left" line.
    private fun glass(context: Context, meter: WidgetMeter, isDark: Boolean, bar: WidgetMeter? = null): Bitmap {
        val density = context.resources.displayMetrics.density
        val bitmap = ImageBitmap((64 * density).toInt(), (56 * density).toInt())
        val canvas = ComposeCanvas(bitmap)
        val left = meter.leftPercent
        val look = GlassLook.of(
            dark = isDark,
            rim = Color(context.getColor(R.color.widget_glass)),
            ink = Color(context.getColor(R.color.widget_text)),
            alert = Color(context.getColor(R.color.widget_error)),
        )
        canvas.save()
        canvas.translate(0f, 4 * density)
        CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, canvas, Size(22 * density, 48 * density)) {
            drawGlass(
                left = left?.let { (it / 100.0).toFloat().coerceIn(0f, 1f) },
                sand = Color(ProviderColors.argb(meter.provider, isDark)),
                look = look,
                // The user's alert line, drawn the same way as on the app's glasses.
                alertLeft = meter.alertUsed?.let { (100 - it) / 100f },
                stale = left == null,
            )
        }
        canvas.restore()

        val android = bitmap.asAndroidBitmap()
        val draw = Canvas(android)
        val x = 28 * density
        // Provider mark above the numeral. The OpenAI, Copilot and Grok marks are monochrome, so they follow the text color.
        val logo = context.getDrawable(logoFor(meter.provider))!!.mutate()
        if (meter.provider in setOf(AiProvider.CODEX, AiProvider.COPILOT, AiProvider.GROK)) logo.setTint(context.getColor(R.color.widget_text))
        logo.setBounds(x.toInt(), (4 * density).toInt(), (x + 13 * density).toInt(), (17 * density).toInt())
        logo.draw(draw)
        val engraved = ResourcesCompat.getFont(context, R.font.barlow_condensed_semibold)
        // Past the user's alert line (or nearly full when alerts are off) the numeral turns to the alert color.
        val nearLimit = meter.pastLine
        draw.drawText(
            left?.let(Format::percent) ?: "–",
            x,
            38 * density,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                typeface = engraved
                textSize = 21 * context.resources.displayMetrics.scaledDensity
                color = context.getColor(if (nearLimit) R.color.widget_error else R.color.widget_text)
            },
        )
        if (bar != null) {
            // Track always; the fill only when weekly is known, so a missing reading never reads as 0%.
            val top = 44 * density
            val width = 32 * density
            val radius = 2 * density
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = context.getColor(R.color.widget_muted); alpha = 90 }
            draw.drawRoundRect(x, top, x + width, top + 4 * density, radius, radius, paint)
            bar.leftPercent?.let { weeklyLeft ->
                paint.color = if (bar.pastLine) context.getColor(R.color.widget_error) else ProviderColors.argb(bar.provider, isDark)
                draw.drawRoundRect(x, top, x + width * (weeklyLeft / 100.0).toFloat(), top + 4 * density, radius, radius, paint)
            }
        } else {
            draw.drawText(
                if (left == null) "n/a" else "left",
                x,
                50 * density,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    textSize = 10 * context.resources.displayMetrics.scaledDensity
                    color = context.getColor(R.color.widget_muted)
                },
            )
        }
        return android
    }

    private fun logoFor(provider: AiProvider) = when (provider) {
        AiProvider.CLAUDE -> R.drawable.ic_provider_claude
        AiProvider.CODEX -> R.drawable.ic_provider_codex
        AiProvider.GEMINI -> R.drawable.ic_provider_gemini
        AiProvider.COPILOT -> R.drawable.ic_provider_copilot
        AiProvider.GROK -> R.drawable.ic_provider_grok
    }
}

/** Draws a newly placed widget from the cache; later changes arrive through [UsageWidgets.updateAll]. */
abstract class UsageWidgetReceiver : AppWidgetProvider() {
    @Inject lateinit var repository: UsageRepository
    @Inject lateinit var settingsRepository: SettingsRepository

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                UsageWidgets.draw(context, manager, javaClass, ids, repository.snapshots.first(), settingsRepository.settings.first())
            } finally {
                pending.finish()
            }
        }
    }
}

@AndroidEntryPoint
class SessionWidgetReceiver : UsageWidgetReceiver()

@AndroidEntryPoint
class WeeklyWidgetReceiver : UsageWidgetReceiver()

@AndroidEntryPoint
class CombinedWidgetReceiver : UsageWidgetReceiver()
