package com.tokenwatch.data.repository

import com.tokenwatch.data.local.ReadingDao
import com.tokenwatch.data.local.ReadingEntity
import com.tokenwatch.data.local.SnapshotDao
import com.tokenwatch.data.local.SnapshotEntity
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.UsageFailure
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Antigravity is one sign-in and one stored snapshot, shown as "Antigravity" (Gemini) and "Antigravity Claude". */
class AntigravitySplitTest {
    private val now = Instant.parse("2026-12-30T10:00:00Z")
    private val gemini = AccountKey(AiProvider.ANTIGRAVITY)
    private val claude = AccountKey(AiProvider.ANTIGRAVITY_CLAUDE)

    private val rows = MutableStateFlow<Map<String, SnapshotEntity>>(emptyMap())
    private val stored = MutableStateFlow<List<ReadingEntity>>(emptyList())
    private val alerted = mutableListOf<Pair<Double?, String>>()

    private val repository = UsageRepositoryImpl(
        dao = object : SnapshotDao {
            override fun observeAll() = rows.map { it.values.toList() }
            override suspend fun get(provider: String) = rows.value[provider]
            override suspend fun upsert(entity: SnapshotEntity) = rows.update { it + (entity.provider to entity) }
            override suspend fun delete(provider: String) = rows.update { it - provider }
            override suspend fun clear() = rows.update { emptyMap() }
        },
        readings = object : ReadingDao {
            override suspend fun insertAll(readings: List<ReadingEntity>) = stored.update { it + readings }
            override fun observeSince(provider: String, sinceMillis: Long): Flow<List<ReadingEntity>> =
                stored.map { all -> all.filter { it.provider == provider } }
            override fun observeAllSince(sinceMillis: Long): Flow<List<ReadingEntity>> = stored
            override suspend fun deleteOlderThan(cutoffMillis: Long) = Unit
            override suspend fun deleteProvider(provider: String) = stored.update { all -> all.filter { it.provider != provider } }
            override suspend fun clear() = stored.update { emptyList() }
        },
        json = Json { ignoreUnknownKeys = true },
        clock = Clock.fixed(now, ZoneOffset.UTC),
        alerts = { old, new -> alerted += old?.quotaWindows?.singleOrNull()?.usedPercent to "${new.account.id} ${new.quotaWindows.single().usedPercent}" },
    )

    private fun payload(geminiUsed: Int, claudeUsed: Int) = """{"schemaVersion":1,"windows":[
        {"windowId":"gemini_weekly","label":"Gemini weekly","windowType":"WEEKLY","percent":$geminiUsed,"percentMeaning":"USED","resetsAt":"2027-01-02T00:00:00Z"},
        {"windowId":"claude_and_gpt_weekly","label":"Claude and GPT weekly","windowType":"WEEKLY","percent":$claudeUsed,"percentMeaning":"USED"}]}"""

    private suspend fun shown() = repository.snapshots.first().filter { it.provider.source == AiProvider.ANTIGRAVITY }

    @Test
    fun oneReadIsShownAsTwoEntriesWithTheirOwnLimitsHistoryAndAlerts() = runTest {
        repository.saveWebPayload(gemini, payload(10, 40), signIn = true)
        // A read asked for by the Claude side saves the whole page too.
        repository.saveWebPayload(claude, payload(20, 80))

        assertEquals(setOf("ANTIGRAVITY"), rows.value.keys)
        assertEquals(listOf(gemini to listOf(20.0), claude to listOf(80.0)), shown().map { s -> s.account to s.quotaWindows.map { it.usedPercent } })
        assertEquals(listOf(true, false), shown().map { it.connection.capabilities.resetTimes })
        assertEquals(listOf(10.0, 20.0), repository.history(gemini, Instant.EPOCH).first().map { it.usedPercent })
        assertEquals(listOf(40.0, 80.0), repository.history(claude, Instant.EPOCH).first().map { it.usedPercent })
        assertEquals(setOf(gemini, claude), repository.historyAll(Instant.EPOCH).first().map { it.account }.toSet())
        assertEquals(
            listOf(null to "ANTIGRAVITY 10.0", null to "ANTIGRAVITY_CLAUDE 40.0", 10.0 to "ANTIGRAVITY 20.0", 40.0 to "ANTIGRAVITY_CLAUDE 80.0"),
            alerted,
        )
    }

    @Test
    fun refreshingEitherSideIsOneReadAndItsFailureMarksBoth() = runTest {
        repository.saveWebPayload(gemini, payload(10, 40), signIn = true)
        repository.requestRefresh(gemini)
        repository.requestRefresh(claude)
        assertEquals(setOf(gemini), repository.refreshing.value)
        repository.finishRefresh(claude, UsageFailure.AuthExpired)
        assertEquals(emptySet<AccountKey>(), repository.refreshing.value)
        assertEquals(listOf(ConnectionStatus.EXPIRED, ConnectionStatus.EXPIRED), shown().map { it.connection.status })
    }

    @Test
    fun signingOutOfTheClaudeSideSignsOutOfAntigravity() = runTest {
        repository.refreshAll()
        repository.saveWebPayload(gemini, payload(10, 40), signIn = true)
        repository.disconnect(claude)
        assertEquals(listOf(gemini to ConnectionStatus.DISCONNECTED), shown().map { it.account to it.connection.status })
        assertEquals(emptyList<ReadingEntity>(), stored.value)
    }
}
