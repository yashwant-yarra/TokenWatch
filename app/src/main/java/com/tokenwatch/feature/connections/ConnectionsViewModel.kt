package com.tokenwatch.feature.connections

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tokenwatch.core.util.clockTicker
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.repository.UsageRepository
import com.tokenwatch.feature.websession.separateSessionsSupported
import com.tokenwatch.feature.websession.signOutOfWebSession
import dagger.hilt.android.lifecycle.HiltViewModel
import java.time.Clock
import java.time.Instant
import javax.inject.Inject
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

sealed interface ConnectionsUiState {
    data object Loading : ConnectionsUiState

    data class Content(
        val connections: List<ProviderSnapshot>,
        val now: Instant,
        /** False when this phone's WebView can't keep a second sign-in apart from the first. */
        val canAdd: Boolean,
    ) : ConnectionsUiState
}

/**
 * The account "Add another" would connect: the lowest number not in use. Null while [provider]'s first
 * account is unconnected, because its own Connect button is the way to add one.
 */
internal fun nextAccount(connections: List<ProviderSnapshot>, provider: AiProvider): AccountKey? {
    val used = connections.filter { it.provider == provider && it.isActive }.map { it.account.number }
    return if (1 in used) AccountKey(provider, generateSequence(2) { it + 1 }.first { it !in used }) else null
}

@HiltViewModel
class ConnectionsViewModel @Inject constructor(
    private val repository: UsageRepository,
    clock: Clock,
) : ViewModel() {

    val uiState: StateFlow<ConnectionsUiState> = combine(
        repository.snapshots,
        clockTicker(clock),
    ) { snapshots, now ->
        if (snapshots.isEmpty()) ConnectionsUiState.Loading else ConnectionsUiState.Content(snapshots.filter { it.account == it.account.source }, now, separateSessionsSupported())
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionsUiState.Loading)

    fun signOut(account: AccountKey) {
        signOutOfWebSession(account)
        viewModelScope.launch { repository.disconnect(account) }
    }
}
