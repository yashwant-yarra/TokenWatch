package com.tokenwatch.core.ui.components

import com.tokenwatch.domain.model.AppSettings
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.QuotaWindow

/** The user's alert limits (percent used), drawn as a tick on every band. Null when alerts are off. */
data class AlertLimits(val session: Int, val weekly: Int) {
    fun forWindow(window: QuotaWindow): Int = if (window.windowType.usesWeeklyLimit) weekly else session
}

fun AppSettings.alertLimits(): AlertLimits? =
    if (usageAlertsEnabled) AlertLimits(sessionAlertPercent, weeklyAlertPercent) else null

val QuotaWindow.leftPercent: Double? get() = usedPercent?.let { (100.0 - it).coerceIn(0.0, 100.0) }

/** The least left in any of this provider's windows; null when nothing was reported. */
val ProviderSnapshot.lowestLeft: Double? get() = quotaWindows.mapNotNull { it.leftPercent }.minOrNull()

/** Without alert limits, a window this full still reads as close to its limit. */
private const val DEFAULT_WARN_USED = 90

/** True when a window has crossed the user's alert line (or is nearly full when alerts are off). */
fun QuotaWindow.isPastLine(limits: AlertLimits?): Boolean {
    val used = usedPercent ?: return false
    return used >= (limits?.forWindow(this) ?: DEFAULT_WARN_USED)
}
