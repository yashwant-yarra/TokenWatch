package com.tokenwatch.feature.dashboard

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.IntegrationStatus
import com.tokenwatch.domain.model.ProviderCapabilities
import com.tokenwatch.domain.model.ProviderConnection
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.QuotaWindow
import com.tokenwatch.domain.model.QuotaWindowType
import com.tokenwatch.domain.model.UsageSource
import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Test

class BoardRowsTest {
    private val now = Instant.parse("2026-12-09T10:00:00Z")

    private fun window(provider: AiProvider, id: String, used: Double?, at: Instant = now) = QuotaWindow(
        provider = provider, windowId = id, label = id, windowType = QuotaWindowType.WEEKLY,
        usedPercent = used, observedAt = at, source = UsageSource.WEB_PAGE,
    )

    private fun snapshot(provider: AiProvider, vararg windows: QuotaWindow, status: ConnectionStatus = ConnectionStatus.CONNECTED) = ProviderSnapshot(
        connection = ProviderConnection(provider, status, IntegrationStatus.PARTIAL_SUPPORT, ProviderCapabilities.NONE),
        quotaWindows = windows.toList(),
    )

    @Test
    fun windowsRankAcrossProvidersByWhatRunsOutFirst() {
        val rows = boardRows(
            listOf(
                snapshot(AiProvider.CLAUDE, window(AiProvider.CLAUDE, "session", 20.0), window(AiProvider.CLAUDE, "weekly", null)),
                snapshot(AiProvider.GROK, window(AiProvider.GROK, "weekly", 90.0)),
                snapshot(AiProvider.CODEX, window(AiProvider.CODEX, "weekly", 50.0)),
                snapshot(AiProvider.COPILOT, status = ConnectionStatus.DISCONNECTED),
            ),
            now,
        )
        assertEquals(
            listOf("GROK weekly", "CODEX weekly", "CLAUDE session", "CLAUDE weekly", "COPILOT"),
            rows.map { if (it is BoardRow.Band) "${it.account.id} ${it.window.windowId}" else it.account.id },
        )
        assertEquals("GROK", rows.passWindow()?.account?.id)
    }

    @Test
    fun accountsOfOneProviderRankApartAndNameTheirAddress() {
        fun claude(number: Int, used: Double, email: String) = snapshot(AiProvider.CLAUDE, window(AiProvider.CLAUDE, "weekly", used).copy(accountNumber = number))
            .let { it.copy(connection = it.connection.copy(accountNumber = number, accountLabel = email)) }
        val codex = snapshot(AiProvider.CODEX, window(AiProvider.CODEX, "weekly", 10.0)).let { it.copy(connection = it.connection.copy(accountLabel = "c@example.com")) }
        val rows = boardRows(listOf(claude(1, 20.0, "a@example.com"), claude(2, 80.0, "b@example.com"), codex), now).filterIsInstance<BoardRow.Band>()
        // Codex has one account, so its address would say nothing new.
        assertEquals(listOf("CLAUDE-2" to "b@example.com", "CLAUDE" to "a@example.com", "CODEX" to null), rows.map { it.account.id to it.accountLabel })
        assertEquals(3, rows.map { it.window.key }.toSet().size)
    }

    @Test
    fun anUnconnectedFirstAccountIsLeftOutWhileAnotherIsConnected() {
        val second = snapshot(AiProvider.CLAUDE, window(AiProvider.CLAUDE, "weekly", 5.0).copy(accountNumber = 2))
            .let { it.copy(connection = it.connection.copy(accountNumber = 2)) }
        val rows = boardRows(
            listOf(snapshot(AiProvider.CLAUDE, status = ConnectionStatus.DISCONNECTED), second, snapshot(AiProvider.GROK, status = ConnectionStatus.DISCONNECTED)),
            now,
        )
        assertEquals(listOf("CLAUDE-2", "GROK"), rows.map { it.account.id })
    }

    @Test
    fun oldReadingsAndPassedResetsAreStale() {
        val fresh = snapshot(AiProvider.CODEX, window(AiProvider.CODEX, "weekly", 50.0)).copy(fetchedAt = now.minusSeconds(600))
        val old = snapshot(AiProvider.CLAUDE, window(AiProvider.CLAUDE, "weekly", 50.0)).copy(fetchedAt = now.minusSeconds(9 * 3600))
        val reset = snapshot(
            AiProvider.GEMINI,
            window(AiProvider.GEMINI, "session", 50.0).copy(resetsAt = now.minusSeconds(60)),
        ).copy(fetchedAt = now.minusSeconds(600))
        val stale = boardRows(listOf(fresh, old, reset), now).filterIsInstance<BoardRow.Band>().associate { it.account.provider to it.stale }
        assertEquals(mapOf(AiProvider.CODEX to false, AiProvider.CLAUDE to true, AiProvider.GEMINI to true), stale)
    }

    @Test
    fun aWindowIsChangedOnlyWhenItMovedSinceTheLastLook() {
        val seen = now.minusSeconds(3600)
        val history = listOf(
            window(AiProvider.CODEX, "weekly", 40.0, seen.minusSeconds(60)),
            window(AiProvider.GROK, "weekly", 90.0, seen.minusSeconds(60)),
        )
        val current = listOf(
            window(AiProvider.CODEX, "weekly", 50.0),
            window(AiProvider.GROK, "weekly", 90.4),
            // No reading from before the last look: nothing to compare with.
            window(AiProvider.CLAUDE, "weekly", 10.0),
        )
        assertEquals(setOf(WindowKey(AccountKey(AiProvider.CODEX), "weekly")), changedWindows(current, history, seen))
        assertEquals(emptySet<WindowKey>(), changedWindows(current, history, null))
    }
}
