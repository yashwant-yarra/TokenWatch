package com.tokenwatch.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AppSettings
import com.tokenwatch.domain.model.BandTint
import com.tokenwatch.domain.model.ThemeMode
import com.tokenwatch.domain.repository.SettingsRepository
import java.io.IOException
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map

@Singleton
class SettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>,
) : SettingsRepository {

    private val defaults = AppSettings()

    override val settings: Flow<AppSettings> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { p ->
            AppSettings(
                themeMode = enumOrNull<ThemeMode>(p[THEME]) ?: defaults.themeMode,
                refreshIntervalMinutes = p[REFRESH_MINUTES] ?: defaults.refreshIntervalMinutes,
                usageAlertsEnabled = p[USAGE_ALERTS] ?: defaults.usageAlertsEnabled,
                sessionAlertPercent = p[SESSION_ALERT] ?: defaults.sessionAlertPercent,
                weeklyAlertPercent = p[WEEKLY_ALERT] ?: defaults.weeklyAlertPercent,
                resetAlertsEnabled = p[RESET_ALERTS] ?: defaults.resetAlertsEnabled,
                customWidgets = p.asMap().mapNotNull { (key, value) ->
                    key.name.removePrefix(CUSTOM_WIDGET_PREFIX).takeIf { key.name.startsWith(CUSTOM_WIDGET_PREFIX) }
                        ?.toIntOrNull()?.let { id -> (value as? String)?.let { id to it } }
                }.toMap(),
                widgetOrder = p[WIDGET_ORDER]?.split(",").orEmpty().mapNotNull(AccountKey::parse),
                colors = p.asMap().mapNotNull { (key, value) ->
                    key.name.removePrefix(COLOR_PREFIX).takeIf { key.name.startsWith(COLOR_PREFIX) }
                        ?.let(AccountKey::parse)?.let { account -> BandTint.decode(value as? String)?.let { account to it } }
                }.toMap(),
            )
        }

    override suspend fun setThemeMode(mode: ThemeMode) = set(THEME, mode.name)

    override suspend fun setRefreshIntervalMinutes(minutes: Int) = set(REFRESH_MINUTES, minutes)

    override suspend fun setUsageAlertsEnabled(enabled: Boolean) = set(USAGE_ALERTS, enabled)

    override suspend fun setSessionAlertPercent(percent: Int) = set(SESSION_ALERT, percent)

    override suspend fun setWeeklyAlertPercent(percent: Int) = set(WEEKLY_ALERT, percent)

    override suspend fun setResetAlertsEnabled(enabled: Boolean) = set(RESET_ALERTS, enabled)

    override suspend fun setCustomWidget(id: Int, config: String?) {
        val key = stringPreferencesKey(CUSTOM_WIDGET_PREFIX + id)
        dataStore.edit { if (config == null) it.remove(key) else it[key] = config }
    }

    override suspend fun setWidgetOrder(accounts: List<AccountKey>) = set(WIDGET_ORDER, accounts.joinToString(",") { it.id })

    override suspend fun setColor(account: AccountKey, tint: BandTint?) {
        val key = stringPreferencesKey(COLOR_PREFIX + account.id)
        dataStore.edit { if (tint == null) it.remove(key) else it[key] = tint.encode() }
    }

    override val lastSeen: Flow<Instant?> = dataStore.data
        .catch { if (it is IOException) emit(emptyPreferences()) else throw it }
        .map { prefs -> prefs[LAST_SEEN]?.let(Instant::ofEpochMilli) }

    override suspend fun markSeen(at: Instant) = set(LAST_SEEN, at.toEpochMilli())

    private suspend fun <T> set(key: Preferences.Key<T>, value: T) {
        dataStore.edit { it[key] = value }
    }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? =
        name?.let { runCatching { enumValueOf<E>(it) }.getOrNull() }

    private companion object {
        val THEME = stringPreferencesKey("theme")
        // New key names: the old ones held values from settings that were never wired up.
        val REFRESH_MINUTES = intPreferencesKey("background_refresh_minutes")
        val USAGE_ALERTS = booleanPreferencesKey("usage_limit_alerts")
        val SESSION_ALERT = intPreferencesKey("session_alert_percent")
        val WEEKLY_ALERT = intPreferencesKey("weekly_alert_percent")
        val RESET_ALERTS = booleanPreferencesKey("reset_alerts")
        val LAST_SEEN = longPreferencesKey("dashboard_last_seen")
        val WIDGET_ORDER = stringPreferencesKey("widget_order")
        const val CUSTOM_WIDGET_PREFIX = "custom_widget_"
        const val COLOR_PREFIX = "color_"
    }
}
