package com.tokenwatch.feature.widget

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
import org.junit.Assert.assertNull
import org.junit.Test

class CustomWidgetConfigTest {
    @Test
    fun configSurvivesStorage() {
        val config = CustomWidgetConfig(CustomWidgetStyle.WEEKLY, listOf(AiProvider.CLAUDE, AiProvider.GROK))
        assertEquals(config, CustomWidgetConfig.decode(config.encode()))
    }

    @Test
    fun providersKeepTheAppsOrderAndSessionDropsThoseWithoutASessionWindow() {
        val picked = listOf(AiProvider.GROK, AiProvider.COPILOT, AiProvider.GEMINI, AiProvider.CLAUDE)
        assertEquals(
            listOf(AiProvider.CLAUDE, AiProvider.GEMINI, AiProvider.COPILOT, AiProvider.GROK),
            CustomWidgetConfig(CustomWidgetStyle.BOTH, picked).normalized().providers,
        )
        assertEquals(
            listOf(AiProvider.CLAUDE, AiProvider.GEMINI),
            CustomWidgetConfig(CustomWidgetStyle.SESSION, picked).normalized().providers,
        )
    }

    @Test
    fun unreadableOrEmptyConfigsAreDropped() {
        assertNull(CustomWidgetConfig.decode(null))
        assertNull(CustomWidgetConfig.decode("garbage"))
        assertNull(CustomWidgetConfig.decode("SPARKLINE|CLAUDE"))
        // A provider from a later build is skipped; with nothing left the config is unusable.
        assertEquals(listOf(AiProvider.CODEX), CustomWidgetConfig.decode("WEEKLY|PERPLEXITY,CODEX")!!.providers)
        assertNull(CustomWidgetConfig.decode("SESSION|COPILOT"))
    }

    @Test
    fun customMetersShowOnlyThePickedProviders() {
        val claude = ProviderSnapshot(
            connection = ProviderConnection(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, IntegrationStatus.PARTIAL_SUPPORT, ProviderCapabilities.NONE),
            quotaWindows = listOf(
                QuotaWindow(AiProvider.CLAUDE, "s", "s", QuotaWindowType.ROLLING_HOURS, usedPercent = 10.0, observedAt = Instant.EPOCH, source = UsageSource.WEB_PAGE),
                QuotaWindow(AiProvider.CLAUDE, "w", "w", QuotaWindowType.WEEKLY, usedPercent = 30.0, observedAt = Instant.EPOCH, source = UsageSource.WEB_PAGE),
            ),
        )
        val picked = listOf(AiProvider.CLAUDE, AiProvider.GROK)
        assertEquals(listOf(30.0, null), widgetMeters(listOf(claude), WidgetKind.WEEKLY, providers = picked).map { it.usedPercent })
        assertEquals(listOf(10.0 to 30.0, null to null), combinedMeters(listOf(claude), providers = picked).map { (g, b) -> g.usedPercent to b.usedPercent })
    }
}
