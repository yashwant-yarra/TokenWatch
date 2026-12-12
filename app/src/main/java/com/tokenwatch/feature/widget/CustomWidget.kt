package com.tokenwatch.feature.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.ProviderSnapshot
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** These accounts in the user's widget [order]; ones missing from it go last, in the app's account order. */
fun List<AccountKey>.inOrder(order: List<AccountKey>): List<AccountKey> =
    sortedWith(compareBy({ account -> order.indexOf(account).takeIf { it >= 0 } ?: order.size }, { it }))

/** What a widget shows: a style (which windows) and the chosen accounts, put in the user's order when drawn. */
data class CustomWidgetConfig(val kind: WidgetKind, val accounts: List<AccountKey>) {
    /** The accounts drawn: a session-only widget leaves out the ones without a session window. */
    val shown: List<AccountKey> get() = accounts.filter { it.provider in kind.providers }.take(MAX_SHOWN)

    fun encode(): String = kind.name + "|" + accounts.joinToString(",") { it.id }

    companion object {
        /** The meters a widget's layout has room for. */
        const val MAX_SHOWN = 5

        /**
         * One account per provider: what the built-in widgets show, and a custom one that arrived without a config.
         * There are more providers than meters, so connected ones are kept first, then put back in [order].
         */
        fun of(kind: WidgetKind, snapshots: List<ProviderSnapshot>, order: List<AccountKey> = emptyList()): CustomWidgetConfig {
            val active = snapshots.filter { it.isActive }.map { it.account }
            return CustomWidgetConfig(
                kind,
                firstAccounts(snapshots).filter { it.provider in kind.providers }.inOrder(order)
                    .sortedBy { it !in active }.take(MAX_SHOWN).inOrder(order),
            )
        }

        /** Reads [encode]'s form; null for anything unreadable or without a known account. */
        fun decode(value: String?): CustomWidgetConfig? {
            val parts = value?.split("|") ?: return null
            val kind = WidgetKind.entries.firstOrNull { it.name == parts[0] } ?: return null
            val accounts = parts.getOrNull(1)?.split(",").orEmpty().mapNotNull(AccountKey::parse).distinct().sorted()
            return if (accounts.isEmpty()) null else CustomWidgetConfig(kind, accounts)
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

/** A widget with the style and accounts picked in Settings. Saving the config redraws it (see TokenWatchApp). */
@AndroidEntryPoint
class CustomWidgetReceiver : UsageWidgetReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        if (intent.action != CustomWidgets.ACTION_PINNED) return
        val id = intent.getIntExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, AppWidgetManager.INVALID_APPWIDGET_ID)
        val config = CustomWidgetConfig.decode(intent.getStringExtra(CustomWidgets.EXTRA_CONFIG))
        if (id == AppWidgetManager.INVALID_APPWIDGET_ID || config == null) return
        save { settingsRepository.setCustomWidget(id, config.encode()) }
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
