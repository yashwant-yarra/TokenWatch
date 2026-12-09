package com.tokenwatch.feature.dashboard

import com.tokenwatch.core.ui.components.leftPercent
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.QuotaWindow
import java.time.Duration
import java.time.Instant
import kotlin.math.abs

/** A window's identity across reads. */
data class WindowKey(val provider: AiProvider, val windowId: String)

val QuotaWindow.key: WindowKey get() = WindowKey(provider, windowId)

/** One line of the departures board: a window to hang as a band, or a provider with nothing to show. */
sealed interface BoardRow {
    val provider: AiProvider

    data class Band(val window: QuotaWindow, val stale: Boolean) : BoardRow {
        override val provider get() = window.provider
    }

    data class Empty(override val provider: AiProvider, val note: String) : BoardRow
}

/** A reading older than this is shown as stale even when the read itself succeeded. */
val STALE_AFTER: Duration = Duration.ofHours(1)

/**
 * Every window of every provider on one board, ranked by what runs out first. Windows with no reported
 * percent follow the ranked ones (they are never treated as 0%), then providers with nothing to show.
 */
fun boardRows(providers: List<ProviderSnapshot>, now: Instant): List<BoardRow> {
    val bands = providers
        .filter { it.isActive }
        .flatMap { snapshot ->
            val stale = snapshot.lastFailure != null || snapshot.connection.status != ConnectionStatus.CONNECTED ||
                snapshot.fetchedAt?.let { Duration.between(it, now) > STALE_AFTER } == true
            // A window whose reset has passed since it was read no longer says what's left now.
            snapshot.quotaWindows.map { BoardRow.Band(it, stale || it.resetsAt?.isBefore(now) == true) }
        }
        .sortedWith(compareBy<BoardRow.Band> { it.window.leftPercent ?: Double.MAX_VALUE }.thenBy { it.provider.ordinal })
    val empty = providers
        .filter { !it.isActive || it.quotaWindows.isEmpty() }
        .sortedBy { !it.isActive }
        .map {
            BoardRow.Empty(
                it.provider,
                when {
                    !it.isActive -> "Not connected"
                    it.lastFailure != null -> "Couldn't read usage"
                    else -> "Nothing reported yet"
                },
            )
        }
    return bands + empty
}

/** The window the pass is issued for: the first ranked band with a real reading. */
fun List<BoardRow>.passWindow(): BoardRow.Band? = filterIsInstance<BoardRow.Band>().firstOrNull { it.window.leftPercent != null }

/**
 * Windows whose percent left moved by at least a point since [lastSeen]: compared with the last stored
 * reading at or before that moment. A window with no reading from before then is not called changed,
 * because there is nothing honest to compare it with.
 */
fun changedWindows(current: List<QuotaWindow>, history: List<QuotaWindow>, lastSeen: Instant?): Set<WindowKey> {
    if (lastSeen == null) return emptySet()
    val before = history.filter { !it.observedAt.isAfter(lastSeen) }.groupBy { it.key }.mapValues { (_, r) -> r.maxBy { it.observedAt } }
    return current.filter { window ->
        val now = window.leftPercent ?: return@filter false
        val then = before[window.key]?.leftPercent ?: return@filter false
        window.observedAt.isAfter(lastSeen) && abs(now - then) >= 1.0
    }.map { it.key }.toSet()
}
