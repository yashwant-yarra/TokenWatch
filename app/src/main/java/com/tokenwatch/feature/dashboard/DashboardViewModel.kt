package com.tokenwatch.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.core.ui.components.alertLimits
import com.tokenwatch.core.ui.components.lowestLeft
import com.tokenwatch.core.ui.components.message
import com.tokenwatch.core.util.clockTicker
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.repository.SettingsRepository
import com.tokenwatch.domain.repository.UsageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import com.tokenwatch.domain.model.QuotaWindow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn

sealed interface DashboardUiState {
    data object Loading : DashboardUiState

    data object Empty : DashboardUiState

    data class Error(val message: String, val isRefreshing: Boolean) : DashboardUiState

    data class Content(
        val providers: List<ProviderSnapshot>,
        val lastUpdated: Instant?,
        val isStale: Boolean,
        val isRefreshing: Boolean,
        /** Providers being re-read right now. */
        val refreshing: Set<AiProvider>,
        val now: Instant,
        /** The user's alert lines, ticked on every band; null when alerts are off. */
        val limits: AlertLimits?,
        /** Every window ranked by what runs out first, then providers with nothing to show. */
        val rows: List<BoardRow> = boardRows(providers, now),
        /** Windows that moved since the user last looked at the board. */
        val changed: Set<WindowKey> = emptySet(),
    ) : DashboardUiState
}

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val repository: UsageRepository,
    private val settingsRepository: SettingsRepository,
    private val clock: Clock,
) : ViewModel() {

    // The last look, with the readings needed to tell what moved since then.
    private val sinceLastLook = settingsRepository.lastSeen.flatMapLatest { seen ->
        if (seen == null) flowOf(null to emptyList()) else repository.historyAll(seen.minus(HISTORY_REACH)).map { seen to it }
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        repository.snapshots,
        repository.refreshing,
        repository.hasRefreshed,
        clockTicker(clock),
        combine(settingsRepository.settings, sinceLastLook) { settings, look -> settings.alertLimits() to look },
    ) { snapshots, refreshing, hasRefreshed, now, (limits, look) ->
        build(snapshots, refreshing, hasRefreshed, now, limits, look.first, look.second)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), DashboardUiState.Loading)

    /** Pull to refresh: re-reads every provider that has a sign-in. */
    fun refreshAll() {
        (uiState.value as? DashboardUiState.Content)?.providers
            ?.map { it.connection }
            ?.filter { it.status != ConnectionStatus.DISCONNECTED }
            ?.forEach { repository.requestRefresh(it.provider) }
    }

    /** The user has looked at the board: changed rows stop holding from the next visit. */
    fun markSeen() {
        viewModelScope.launch { settingsRepository.markSeen(clock.instant()) }
    }

    private fun build(
        snapshots: List<ProviderSnapshot>,
        refreshing: Set<AiProvider>,
        hasRefreshed: Boolean,
        now: Instant,
        limits: AlertLimits?,
        lastSeen: Instant?,
        history: List<QuotaWindow>,
    ): DashboardUiState {
        if (snapshots.isEmpty()) return DashboardUiState.Loading
        val isRefreshing = refreshing.isNotEmpty()
        val active = snapshots.filter { it.isActive }
        if (active.isEmpty()) {
            return if (isRefreshing && !hasRefreshed) DashboardUiState.Loading else DashboardUiState.Empty
        }
        val allFailedWithoutData = active.all { !it.hasData && it.lastFailure != null }
        if (allFailedWithoutData && !isRefreshing) {
            val first = active.first()
            val message = first.lastFailure?.message(first.provider, now) ?: "Usage couldn't be loaded."
            return DashboardUiState.Error(message, isRefreshing)
        }

        val lastUpdated = active.mapNotNull { it.fetchedAt }.minOrNull()
        val isStale = active.any { it.lastFailure != null } ||
            (lastUpdated != null && Duration.between(lastUpdated, now) > STALE_AFTER)

        return DashboardUiState.Content(
            // Danger first: the provider with the least left leads; unread and disconnected ones follow.
            providers = snapshots.sortedWith(
                compareBy<ProviderSnapshot> { it.connection.status == ConnectionStatus.DISCONNECTED }
                    .thenBy { it.lowestLeft ?: Double.MAX_VALUE },
            ),
            lastUpdated = lastUpdated,
            isStale = isStale,
            isRefreshing = isRefreshing,
            refreshing = refreshing,
            now = now,
            limits = limits,
            changed = changedWindows(active.flatMap { it.quotaWindows }, history, lastSeen),
        )
    }

    private companion object {
        // How far before the last look to search for a reading to compare with.
        val HISTORY_REACH: Duration = Duration.ofDays(35)
    }
}
