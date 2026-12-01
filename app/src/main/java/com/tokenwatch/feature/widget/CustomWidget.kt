package com.tokenwatch.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tokenwatch.domain.model.AiProvider
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** What a widget shows: a style (which windows) and the chosen providers, kept in the app's provider order. */
data class CustomWidgetConfig(val kind: WidgetKind, val providers: List<AiProvider>) {
    /** The providers drawn: a session-only widget leaves out the ones without a session window. */
    val shown: List<AiProvider> get() = providers.filter { it in kind.providers }

    fun encode(): String = kind.name + "|" + providers.joinToString(",") { it.name }

    companion object {
        /** For a custom widget added from the launcher's own list, which arrives without a config. */
        val DEFAULT = CustomWidgetConfig(WidgetKind.COMBINED, AiProvider.entries)

        fun of(kind: WidgetKind) = CustomWidgetConfig(kind, kind.providers)

        /** Reads [encode]'s form; anything unreadable or without a known provider gives [DEFAULT]. */
        fun decode(value: String?): CustomWidgetConfig {
            val parts = value?.split("|") ?: return DEFAULT
            val kind = WidgetKind.entries.firstOrNull { it.name == parts[0] } ?: return DEFAULT
            val names = parts.getOrNull(1)?.split(",").orEmpty()
            val providers = AiProvider.entries.filter { it.name in names }
            return if (providers.isEmpty()) DEFAULT else CustomWidgetConfig(kind, providers)
        }
    }
}

object CustomWidgets {
    const val ACTION_PINNED = "com.tokenwatch.action.CUSTOM_WIDGET_PINNED"
    const val EXTRA_CONFIG = "com.tokenwatch.extra.CUSTOM_WIDGET_CONFIG"

    fun canPin(context: Context): Boolean = AppWidgetManager.getInstance(context).isRequestPinAppWidgetSupported

    /**
     * Asks the launcher to place a custom widget. The config rides in the callback, which the launcher
     * sends back with the new widget's id once it's placed. False when the launcher can't pin widgets.
     */
    fun requestPin(context: Context, config: CustomWidgetConfig): Boolean {
        val manager = AppWidgetManager.getInstance(context)
        if (!manager.isRequestPinAppWidgetSupported) return false
        // Mutable so the launcher can add the widget id; explicit, so only this app's receiver gets it.
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        val callback = PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, CustomWidgetReceiver::class.java).setAction(ACTION_PINNED).putExtra(EXTRA_CONFIG, config.encode()),
            mutable or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return manager.requestPinAppWidget(ComponentName(context, CustomWidgetReceiver::class.java), null, callback)
    }
}

/** A widget with the style and providers picked in Settings. Saving the config redraws it (see TokenWatchApp). */
@AndroidEntryPoint
class CustomWidgetReceiver : UsageWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != CustomWidgets.ACTION_PINNED) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val config = intent.getStringExtra(CustomWidgets.EXTRA_CONFIG)
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || config == null) return
        save { settingsRepository.setCustomWidget(id, CustomWidgetConfig.decode(config).encode()) }
    }

    override fun onDeleted(context: Context, ids: IntArray) {
        save { ids.forEach { settingsRepository.setCustomWidget(it, null) } }
    }

    private fun save(block: suspend () -> Unit) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                block()
            } finally {
                pending.finish()
            }
        }
    }
}
