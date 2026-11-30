package com.tokenwatch.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.alertLimits
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.repository.SettingsRepository
import com.tokenwatch.domain.repository.UsageRepository
import dagger.hilt.android.AndroidEntryPoint
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** What a custom widget shows: one of the built-in widget looks, for the providers the user picked. */
enum class CustomWidgetStyle(val label: String, val kind: WidgetKind) {
    SESSION("Session", WidgetKind.SESSION),
    WEEKLY("Weekly", WidgetKind.WEEKLY),
    BOTH("Both", WidgetKind.COMBINED),
}

data class CustomWidgetConfig(val style: CustomWidgetStyle, val providers: List<AiProvider>) {
    /** The picked providers in the app's own order, without any this style can't show (no session window). */
    fun normalized(): CustomWidgetConfig = copy(providers = style.kind.providers.filter { it in providers })

    fun encode(): String = style.name + "|" + providers.joinToString(",") { it.name }

    companion object {
        /** For a custom widget placed from the launcher's widget list rather than built in the app. */
        val DEFAULT = CustomWidgetConfig(CustomWidgetStyle.BOTH, AiProvider.entries)

        /** Null for text this build can't read; providers it doesn't know (from a later build) are skipped. */
        fun decode(text: String?): CustomWidgetConfig? {
            val (style, providers) = text?.split("|", limit = 2)?.takeIf { it.size == 2 } ?: return null
            val parsedStyle = CustomWidgetStyle.entries.firstOrNull { it.name == style } ?: return null
            val parsed = providers.split(",").mapNotNull { name -> AiProvider.entries.firstOrNull { it.name == name } }
            return CustomWidgetConfig(parsedStyle, parsed).normalized().takeIf { it.providers.isNotEmpty() }
        }
    }
}

/** Each placed custom widget's config, by app widget id. Kept in the settings DataStore. */
@Singleton
class CustomWidgetStore @Inject constructor(private val dataStore: DataStore<Preferences>) {
    val configs: Flow<Map<Int, CustomWidgetConfig>> = dataStore.data
        .catch { e -> if (e is IOException) emit(emptyPreferences()) else throw e }
        .map { prefs ->
            prefs.asMap().mapNotNull { (key, value) ->
                val id = key.name.removePrefix(PREFIX).takeIf { key.name.startsWith(PREFIX) }?.toIntOrNull()
                val config = CustomWidgetConfig.decode(value as? String)
                if (id != null && config != null) id to config else null
            }.toMap()
        }

    suspend fun save(id: Int, config: CustomWidgetConfig) {
        dataStore.edit { it[key(id)] = config.encode() }
    }

    suspend fun remove(ids: IntArray) {
        dataStore.edit { prefs -> ids.forEach { prefs.remove(key(it)) } }
    }

    private fun key(id: Int) = stringPreferencesKey(PREFIX + id)

    private companion object {
        const val PREFIX = "custom_widget_"
    }
}

object CustomWidgets {
    internal const val ACTION_PINNED = "com.tokenwatch.action.CUSTOM_WIDGET_PINNED"
    internal const val EXTRA_CONFIG = "com.tokenwatch.extra.CUSTOM_WIDGET_CONFIG"

    fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /**
     * Asks the launcher to place a custom widget with [config], showing [snapshots] in its confirmation.
     * The launcher reports the new widget's id to [CustomWidgetReceiver], which saves the config under it.
     * False when the launcher can't place widgets for apps.
     */
    fun requestPin(context: Context, config: CustomWidgetConfig, snapshots: List<ProviderSnapshot>, limits: AlertLimits?): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        val callback = PendingIntent.getBroadcast(
            context,
            config.encode().hashCode(),
            Intent(context, CustomWidgetReceiver::class.java).setAction(ACTION_PINNED).putExtra(EXTRA_CONFIG, config.encode()),
            // Mutable so the launcher can add the new widget's id; the intent is explicit, so nothing else can claim it.
            PendingIntent.FLAG_UPDATE_CURRENT or if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0,
        )
        val preview = Bundle().apply {
            putParcelable(AppWidgetManager.EXTRA_APPWIDGET_PREVIEW, UsageWidgets.render(context, config, snapshots, limits))
        }
        return manager.requestPinAppWidget(ComponentName(context, CustomWidgetReceiver::class.java), preview, callback)
    }
}

/** Custom widgets: placed from the app (with the user's picks) or from the launcher's list (with [CustomWidgetConfig.DEFAULT]). */
@AndroidEntryPoint
class CustomWidgetReceiver : AppWidgetProvider() {
    @Inject lateinit var repository: UsageRepository
    @Inject lateinit var settingsRepository: SettingsRepository
    @Inject lateinit var store: CustomWidgetStore

    override fun onReceive(context: Context, intent: Intent) {
        // First, so Hilt has injected the fields.
        super.onReceive(context, intent)
        if (intent.action != CustomWidgets.ACTION_PINNED) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val config = CustomWidgetConfig.decode(intent.getStringExtra(CustomWidgets.EXTRA_CONFIG))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || config == null) return
        draw(context, AppWidgetManager.getInstance(context), intArrayOf(id)) { store.save(id, config) }
    }

    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    override fun onDeleted(context: Context, ids: IntArray) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try { store.remove(ids) } finally { pending.finish() }
        }
    }

    private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray, before: suspend () -> Unit = {}) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                before()
                val configs = store.configs.first()
                val snapshots = repository.snapshots.first()
                val limits = settingsRepository.settings.first().alertLimits()
                ids.forEach { id ->
                    manager.updateAppWidget(id, UsageWidgets.render(context, configs[id] ?: CustomWidgetConfig.DEFAULT, snapshots, limits))
                }
            } finally {
                pending.finish()
            }
        }
    }
}
