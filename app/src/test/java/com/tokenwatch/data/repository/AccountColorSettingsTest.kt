package com.tokenwatch.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.BandTint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

class AccountColorSettingsTest {
    private val claude2 = AccountKey(AiProvider.CLAUDE, 2)
    private val antigravityClaude = AccountKey(AiProvider.ANTIGRAVITY_CLAUDE)

    private fun repository(vararg stored: Pair<String, String>) = SettingsRepositoryImpl(
        object : DataStore<Preferences> {
            override val data = MutableStateFlow(preferencesOf(*stored.map { (k, v) -> stringPreferencesKey(k) to v }.toTypedArray()))
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences) = transform(data.value).also { data.value = it }
        },
    )

    @Test
    fun eachAccountKeepsItsOwnColorUntilItGoesBackToTheDefault() = runTest {
        val settings = repository()
        settings.setColor(claude2, BandTint(210, 80))
        settings.setColor(antigravityClaude, BandTint(0, 0))
        assertEquals(mapOf(claude2 to BandTint(210, 80), antigravityClaude to BandTint(0, 0)), settings.settings.first().colors)
        settings.setColor(claude2, null)
        assertEquals(mapOf(antigravityClaude to BandTint(0, 0)), settings.settings.first().colors)
    }

    @Test
    fun unreadableColorsFallBackToTheDefault() = runTest {
        val settings = repository("color_CLAUDE" to "360:50", "color_CODEX" to "blue", "color_GEMINI" to "10", "color_NOPE" to "10:50")
        assertEquals(emptyMap<AccountKey, BandTint>(), settings.settings.first().colors)
    }
}
