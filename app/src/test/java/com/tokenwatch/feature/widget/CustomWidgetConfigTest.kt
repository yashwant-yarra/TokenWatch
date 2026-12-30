package com.tokenwatch.feature.widget

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CustomWidgetConfigTest {
    @Test
    fun roundTripsInProviderOrder() {
        val config = CustomWidgetConfig.decode("WEEKLY|GROK,CLAUDE")
        assertEquals(CustomWidgetConfig(WidgetKind.WEEKLY, listOf(AccountKey(AiProvider.CLAUDE), AccountKey(AiProvider.GROK))), config)
        assertEquals(config, CustomWidgetConfig.decode(config!!.encode()))
    }

    @Test
    fun unreadableOrEmptyConfigIsNull() {
        listOf(null, "", "NOPE|CLAUDE", "SESSION|", "SESSION|UNKNOWN", "SESSION|CLAUDE-x").forEach {
            assertNull(it, CustomWidgetConfig.decode(it))
        }
    }

    @Test
    fun sessionStyleLeavesOutProvidersWithoutASessionWindow() {
        val config = CustomWidgetConfig(WidgetKind.SESSION, listOf(AiProvider.CLAUDE, AiProvider.COPILOT, AiProvider.GROK).map { AccountKey(it) })
        assertEquals(listOf(AccountKey(AiProvider.CLAUDE)), config.shown)
    }

    @Test
    fun accountsAreKeptApartAndCappedAtWhatTheLayoutHolds() {
        val config = CustomWidgetConfig.decode("COMBINED|CLAUDE-2,CODEX,CLAUDE,CODEX-3,GEMINI,GROK")!!
        assertEquals(listOf("CLAUDE", "CLAUDE-2", "CODEX", "CODEX-3", "GEMINI"), config.shown.map { it.id })
    }

    @Test
    fun ordersAccountsByTheUsersOrderWithUnplacedOnesLast() {
        val accounts = listOf("GROK", "CODEX", "CLAUDE-2", "CLAUDE").map { AccountKey.parse(it)!! }
        assertEquals(listOf("CLAUDE", "CLAUDE-2", "CODEX", "GROK"), accounts.inOrder(emptyList()).map { it.id })
        // Gemini is in the order but not among these accounts, so it's ignored.
        val order = listOf("GROK", "GEMINI", "CLAUDE-2").map { AccountKey.parse(it)!! }
        assertEquals(listOf("GROK", "CLAUDE-2", "CLAUDE", "CODEX"), accounts.inOrder(order).map { it.id })
    }

    @Test
    fun builtInWidgetsFollowTheOrderAndLeaveOutTheLast() {
        val order = AiProvider.entries.filter { it == it.source }.reversed().map { AccountKey(it) }
        // Nothing is connected, so the order alone decides who gets the room.
        assertEquals(order.take(CustomWidgetConfig.MAX_SHOWN), CustomWidgetConfig.of(WidgetKind.WEEKLY, emptyList(), order).shown)
    }
}
