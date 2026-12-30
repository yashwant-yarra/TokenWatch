package com.tokenwatch.domain.model

enum class ThemeMode(val label: String) { SYSTEM("System"), LIGHT("Light"), DARK("Dark") }

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    /** How often usage pages are re-read in the background. 0 means off. */
    val refreshIntervalMinutes: Int = 0,
    val usageAlertsEnabled: Boolean = false,
    /** Notify when a session (rolling or daily) window reaches this percent used. */
    val sessionAlertPercent: Int = 80,
    /** Notify when a weekly window reaches this percent used. */
    val weeklyAlertPercent: Int = 80,
    /** Notify once a session or weekly window has reset, confirmed by re-reading the page. */
    val resetAlertsEnabled: Boolean = false,
    /** Custom home-screen widgets by widget id, each as "STYLE|PROVIDER,PROVIDER" (see CustomWidgetConfig). */
    val customWidgets: Map<Int, String> = emptyMap(),
    /** The order every widget shows accounts in; accounts missing from it go last, in the app's usual order. */
    val widgetOrder: List<AccountKey> = emptyList(),
    /** Colors picked in Settings; an account missing from it keeps its provider's own. */
    val colors: Map<AccountKey, BandTint> = emptyMap(),
)

/** A picked color: [hue] in degrees and [saturation] in percent. How light it is follows from what has to be readable on it. */
data class BandTint(val hue: Int, val saturation: Int) {
    fun encode(): String = "$hue:$saturation"

    companion object {
        /** Reads [encode]'s form; null for anything else. */
        fun decode(value: String?): BandTint? {
            val parts = value?.split(":")?.map { it.toIntOrNull() ?: return null } ?: return null
            return if (parts.size == 2 && parts[0] in 0..359 && parts[1] in 0..100) BandTint(parts[0], parts[1]) else null
        }
    }
}
