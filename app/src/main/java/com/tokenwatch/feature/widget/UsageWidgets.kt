package com.tokenwatch.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.view.View
import android.widget.RemoteViews
import com.tokenwatch.MainActivity
import com.tokenwatch.R
import androidx.core.content.res.ResourcesCompat
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.alertLimits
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
    // Copilot and Grok have no session window, so they would always be empty bands here.
    SESSION(
        "Current session",
        { it == QuotaWindowType.ROLLING_HOURS || it == QuotaWindowType.DAILY },
        AiProvider.entries - AiProvider.COPILOT - AiProvider.GROK,
    ),
    WEEKLY("Weekly", { it.usesWeeklyLimit }, AiProvider.entries),
    // Session as the band and weekly as a thin band; see combinedMeters.
    COMBINED("Current session", SESSION.includes, AiProvider.entries),
}

/**
 * One band. A null percent means not connected or not reported, shown as an empty track, never as 0%.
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

/** One meter per provider, always in the same order, so bands never swap places. */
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
        val views = RemoteViews(context.packageName, R.layout.widget_usage)
        val kind = config.kind
        val meters = if (kind == WidgetKind.COMBINED) {
            combinedMeters(snapshots, limits, config.shown)
        } else {
            widgetMeters(snapshots, kind, limits, config.shown).map { it to null }
        }
        columnIds.forEachIndexed { i, column -> views.setViewVisibility(column, if (i < meters.size) View.VISIBLE else View.GONE) }
        meters.forEachIndexed { i, (meter, bar) ->
            views.setImageViewBitmap(meterIds[i], bandBitmap(context, meter, bar))
            views.setContentDescription(
                meterIds[i],
                meter.provider.displayName + " " + describe(meter, kind.title) +
                    // Copilot's two bands are the same window, so it's read once.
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

    // A sign band and its reading in one bitmap, drawn for the theme at render time; a light/dark switch
    // shows on the next usage update. With [bar], the weekly window hangs as a thin second band.
    private fun bandBitmap(context: Context, meter: WidgetMeter, bar: WidgetMeter? = null): Bitmap {
        val dm = context.resources.displayMetrics
        val d = dm.density
        val bitmap = Bitmap.createBitmap((72 * d).toInt(), (42 * d).toInt(), Bitmap.Config.ARGB_8888)
        val draw = Canvas(bitmap)
        val left = meter.leftPercent
        val text = context.getColor(R.color.widget_text)
        val track = context.getColor(R.color.widget_track)
        val error = context.getColor(R.color.widget_error)
        val width = 68 * d
        // Provider mark on its black plate, as on the app's board, with the reading beside it.
        val plate = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF111111.toInt() }
        draw.drawRect(0f, 0f, 22 * d, 22 * d, plate)
        val logo = context.getDrawable(logoFor(meter.provider))!!.mutate()
        if (meter.provider in setOf(AiProvider.CODEX, AiProvider.COPILOT, AiProvider.GROK)) logo.setTint(0xFFFFFFFF.toInt())
        logo.setBounds((4 * d).toInt(), (4 * d).toInt(), (18 * d).toInt(), (18 * d).toInt())
        logo.draw(draw)
        // Past the user's alert line (or nearly full when alerts are off) the numeral turns to the alert color.
        val numeral = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = ResourcesCompat.getFont(context, R.font.inter_bold)
            textSize = 16 * dm.scaledDensity
            color = if (meter.pastLine) error else text
        }
        val reading = left?.let(Format::percent) ?: "–"
        val x = 26 * d
        // Large system font sizes would push "100%" off the edge, so the numeral shrinks to fit.
        numeral.measureText(reading).let { w -> if (w > bitmap.width - x) numeral.textSize *= (bitmap.width - x) / w }
        draw.drawText(reading, x, 12 * d, numeral)
        // "left" sits flush with the numeral's right edge, but never starts left of the numeral (a bare "–").
        val label = if (left == null) "n/a" else "left"
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = 10 * dm.scaledDensity; color = context.getColor(R.color.widget_muted) }
        draw.drawText(label, x + (numeral.measureText(reading) - small.measureText(label)).coerceAtLeast(0f), 22 * d, small)
        fun band(m: WidgetMeter, top: Float, height: Float) {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = track }
            draw.drawRect(0f, top, width, top + height, paint)
            // The fill only when the window is known, so a missing reading never reads as 0%.
            m.leftPercent?.let { l ->
                paint.color = ProviderColors.bandArgb(m.provider)
                draw.drawRect(0f, top, width * (l / 100.0).toFloat(), top + height, paint)
            }
            // The user's alert line, ticked the same way as in the app.
            m.alertUsed?.let { used ->
                paint.color = if (m.pastLine) error else text
                val x = width * (100 - used) / 100f
                draw.drawRect(x - d, top, x + d, top + height, paint)
            }
        }
        if (bar != null) {
            band(meter, 27 * d, 8 * d)
            band(bar, 37 * d, 4 * d)
        } else {
            band(meter, 28 * d, 10 * d)
        }
        return bitmap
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
