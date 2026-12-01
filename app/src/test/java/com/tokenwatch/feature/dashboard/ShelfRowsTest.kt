package com.tokenwatch.feature.dashboard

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

class ShelfRowsTest {
    private val now = Instant.parse("2026-10-20T10:00:00Z")

    private fun shelf(provider: AiProvider, glasses: Int, status: ConnectionStatus = ConnectionStatus.CONNECTED) = ProviderSnapshot(
        connection = ProviderConnection(provider, status, IntegrationStatus.PARTIAL_SUPPORT, ProviderCapabilities.NONE),
        quotaWindows = List(glasses) {
            QuotaWindow(
                provider = provider, windowId = "w$it", label = "w$it", windowType = QuotaWindowType.WEEKLY,
                usedPercent = 50.0, resetsAt = null, observedAt = now, source = UsageSource.WEB_PAGE,
            )
        },
    )

    private fun names(rows: List<List<ProviderSnapshot>>) = rows.map { row -> row.map { it.provider } }

    @Test
    fun neighbouringSingleGlassesShareARowButTheLeadStaysAlone() {
        val rows = shelfRows(
            listOf(
                shelf(AiProvider.COPILOT, 1), // lead: keeps its tall glass
                shelf(AiProvider.GROK, 1),
                shelf(AiProvider.GEMINI, 1),
                shelf(AiProvider.CLAUDE, 2),
                shelf(AiProvider.CODEX, 1),
            ),
        )
        assertEquals(
            listOf(listOf(AiProvider.COPILOT), listOf(AiProvider.GROK, AiProvider.GEMINI), listOf(AiProvider.CLAUDE), listOf(AiProvider.CODEX)),
            names(rows),
        )
    }

    @Test
    fun disconnectedProvidersAreNotPaired() {
        val rows = shelfRows(
            listOf(
                shelf(AiProvider.CLAUDE, 2),
                shelf(AiProvider.GROK, 1),
                shelf(AiProvider.COPILOT, 1, ConnectionStatus.DISCONNECTED),
            ),
        )
        assertEquals(3, rows.size)
    }
}
