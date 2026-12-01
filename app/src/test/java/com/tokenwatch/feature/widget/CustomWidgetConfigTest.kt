package com.tokenwatch.feature.widget

import com.tokenwatch.domain.model.AiProvider
import org.junit.Assert.assertEquals
import org.junit.Test

class CustomWidgetConfigTest {
    @Test
    fun roundTripsInProviderOrder() {
        val config = CustomWidgetConfig.decode("WEEKLY|GROK,CLAUDE")
        assertEquals(CustomWidgetConfig(WidgetKind.WEEKLY, listOf(AiProvider.CLAUDE, AiProvider.GROK)), config)
        assertEquals(config, CustomWidgetConfig.decode(config.encode()))
    }

    @Test
    fun unreadableOrEmptyConfigFallsBackToTheDefault() {
        listOf(null, "", "NOPE|CLAUDE", "SESSION|", "SESSION|UNKNOWN").forEach {
            assertEquals(it, CustomWidgetConfig.DEFAULT, CustomWidgetConfig.decode(it))
        }
    }

    @Test
    fun sessionStyleLeavesOutProvidersWithoutASessionWindow() {
        val config = CustomWidgetConfig(WidgetKind.SESSION, listOf(AiProvider.CLAUDE, AiProvider.COPILOT, AiProvider.GROK))
        assertEquals(listOf(AiProvider.CLAUDE), config.shown)
    }
}
