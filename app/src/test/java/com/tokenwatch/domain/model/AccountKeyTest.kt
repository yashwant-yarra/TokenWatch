package com.tokenwatch.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AccountKeyTest {
    @Test
    fun theFirstAccountKeepsTheBareProviderName() {
        val first = AccountKey(AiProvider.CLAUDE)
        val second = AccountKey(AiProvider.CLAUDE, 2)
        assertEquals("CLAUDE" to "Claude", first.id to first.displayName)
        assertEquals("CLAUDE-2" to "Claude 2", second.id to second.displayName)
        listOf(first, second).forEach { assertEquals(it, AccountKey.parse(it.id)) }
    }

    @Test
    fun unreadableIdsAreRefused() {
        listOf(null, "", "NOPE", "NOPE-2", "CLAUDE-", "CLAUDE-x", "CLAUDE-0", "CLAUDE-1", "CLAUDE--2").forEach { assertNull(it, AccountKey.parse(it)) }
    }
}
