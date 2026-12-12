package com.tokenwatch.feature.connections

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.IntegrationStatus
import com.tokenwatch.domain.model.ProviderCapabilities
import com.tokenwatch.domain.model.ProviderConnection
import com.tokenwatch.domain.model.ProviderSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NextAccountTest {
    private fun claude(number: Int, status: ConnectionStatus = ConnectionStatus.CONNECTED) = ProviderSnapshot(
        ProviderConnection(AiProvider.CLAUDE, status, IntegrationStatus.PARTIAL_SUPPORT, ProviderCapabilities.NONE, accountNumber = number),
    )

    @Test
    fun takesTheLowestFreeNumber() {
        assertEquals(AccountKey(AiProvider.CLAUDE, 2), nextAccount(listOf(claude(1)), AiProvider.CLAUDE))
        assertEquals(AccountKey(AiProvider.CLAUDE, 2), nextAccount(listOf(claude(1), claude(3)), AiProvider.CLAUDE))
        // An expired account is still there to reconnect, so its number is taken.
        assertEquals(AccountKey(AiProvider.CLAUDE, 3), nextAccount(listOf(claude(1), claude(2, ConnectionStatus.EXPIRED)), AiProvider.CLAUDE))
    }

    @Test
    fun theFirstAccountIsConnectedBeforeAnotherIsAdded() {
        assertNull(nextAccount(listOf(claude(1, ConnectionStatus.DISCONNECTED), claude(2)), AiProvider.CLAUDE))
    }
}
