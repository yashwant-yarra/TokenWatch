package com.tokenwatch.domain.repository

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AppSettings
import com.tokenwatch.domain.model.BandTint
import com.tokenwatch.domain.model.ThemeMode
import java.time.Instant
import kotlinx.coroutines.flow.Flow

interface SettingsRepository {
    val settings: Flow<AppSettings>

    suspend fun setThemeMode(mode: ThemeMode)

    suspend fun setRefreshIntervalMinutes(minutes: Int)

    suspend fun setUsageAlertsEnabled(enabled: Boolean)

    suspend fun setSessionAlertPercent(percent: Int)

    suspend fun setWeeklyAlertPercent(percent: Int)

    suspend fun setResetAlertsEnabled(enabled: Boolean)

    /** Saves a custom widget's config under its widget id; null forgets it (the widget was removed). */
    suspend fun setCustomWidget(id: Int, config: String?)

    suspend fun setWidgetOrder(accounts: List<AccountKey>)

    /** Null goes back to the provider's own color. */
    suspend fun setColor(account: AccountKey, tint: BandTint?)

    /** When the user last looked at the Usage board; readings that moved since then show as changed. Null before the first look. */
    val lastSeen: Flow<Instant?>

    suspend fun markSeen(at: Instant)
}
