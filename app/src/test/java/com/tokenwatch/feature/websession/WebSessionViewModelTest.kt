package com.tokenwatch.feature.websession

import androidx.lifecycle.SavedStateHandle
import com.tokenwatch.data.local.ReadingDao
import com.tokenwatch.data.local.ReadingEntity
import com.tokenwatch.data.local.SnapshotDao
import com.tokenwatch.data.local.SnapshotEntity
import com.tokenwatch.data.repository.UsageRepositoryImpl
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.UsageFailure
import com.tokenwatch.domain.model.ProviderSnapshot
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

/** Covers saving page reads and the refresh bookkeeping behind them, through the real repository. */
@OptIn(ExperimentalCoroutinesApi::class)
class WebSessionViewModelTest {
    private val rows = mutableMapOf<String, SnapshotEntity>()
    private val dao = object : SnapshotDao {
        override fun observeAll() = MutableStateFlow(rows.values.toList())
        override suspend fun get(provider: String) = rows[provider]
        override suspend fun upsert(entity: SnapshotEntity) { rows[entity.provider] = entity }
        override suspend fun delete(provider: String) { rows.remove(provider) }
        override suspend fun clear() = rows.clear()
    }
    private val history = MutableStateFlow<List<ReadingEntity>>(emptyList())
    private val readings = object : ReadingDao {
        override suspend fun insertAll(readings: List<ReadingEntity>) { history.value = history.value + readings }
        override fun observeSince(provider: String, sinceMillis: Long) =
            history.map { all -> all.filter { it.provider == provider && it.observedAtMillis >= sinceMillis } }
        override fun observeAllSince(sinceMillis: Long) = history.map { all -> all.filter { it.observedAtMillis >= sinceMillis } }
        override suspend fun deleteOlderThan(cutoffMillis: Long) { history.value = history.value.filter { it.observedAtMillis >= cutoffMillis } }
        override suspend fun deleteProvider(provider: String) { history.value = history.value.filter { it.provider != provider } }
        override suspend fun clear() { history.value = emptyList() }
    }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val clock = Clock.fixed(Instant.parse("2026-09-18T12:00:00Z"), ZoneOffset.UTC)
    private val alertReads = mutableListOf<Pair<Double?, Double?>>()
    private val repository = UsageRepositoryImpl(dao, readings, json, clock) { old, new ->
        alertReads += old?.quotaWindows?.single()?.usedPercent to new.quotaWindows.single().usedPercent
    }

    private fun stored(account: AccountKey = AccountKey(AiProvider.CLAUDE)) =
        rows[account.id]?.let { json.decodeFromString(ProviderSnapshot.serializer(), it.json) }

    private fun viewModel() = WebSessionViewModel(
        SavedStateHandle(mapOf(WebSessionViewModel.ARG_ACCOUNT to AccountKey(AiProvider.CLAUDE).id)),
        repository,
        clock,
    )

    @Before
    fun setUp() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @After
    fun tearDown() = Dispatchers.resetMain()

    @Test
    fun automaticReadWithNoValuesStaysSilent() {
        val vm = viewModel()
        vm.save(EMPTY, manual = false)
        assertNull(vm.uiState.value.message)
        assertEquals(false, vm.uiState.value.saving)
    }

    @Test
    fun manualReadWithNoValuesExplainsWhatToDo() {
        val vm = viewModel()
        vm.save(EMPTY, manual = true)
        assertNotNull(vm.uiState.value.message)
        assertEquals(false, vm.uiState.value.saving)
    }

    @Test
    fun validReadIsSavedOnce() {
        val vm = viewModel()
        vm.save(VALID, manual = false)
        vm.save(VALID, manual = false)
        assertNotNull(vm.uiState.value.savedAt)
        assertEquals(40.0, stored()!!.quotaWindows.single().usedPercent!!, 0.0)
    }

    @Test
    fun expiredRefreshKeepsUsageAndAsksToSignIn() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        repository.requestRefresh(AccountKey(AiProvider.CLAUDE))
        repository.finishRefresh(AccountKey(AiProvider.CLAUDE), UsageFailure.AuthExpired)

        val snapshot = stored()!!
        assertEquals(ConnectionStatus.EXPIRED, snapshot.connection.status)
        assertEquals(UsageFailure.AuthExpired, snapshot.lastFailure)
        assertEquals(1, snapshot.quotaWindows.size)
        assertTrue(repository.refreshing.value.isEmpty())
    }

    @Test
    fun alertsSeeThePreviousAndTheNewReading() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID.replace("\"percent\":40", "\"percent\":85"), signIn = true)

        assertEquals(listOf<Pair<Double?, Double?>>(null to 40.0, 40.0 to 85.0), alertReads)
    }

    @Test
    fun successfulRefreshClearsTheFailure() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        repository.finishRefresh(AccountKey(AiProvider.CLAUDE), UsageFailure.AuthExpired)
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)

        assertEquals(ConnectionStatus.CONNECTED, stored()!!.connection.status)
        assertNull(stored()!!.lastFailure)
    }

    @Test
    fun everyReadIsKeptForHistory() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID.replace("\"percent\":40", "\"percent\":55"), signIn = true)

        val kept = repository.history(AccountKey(AiProvider.CLAUDE), Instant.EPOCH).first()
        assertEquals(listOf(40.0, 55.0), kept.map { it.usedPercent })
        assertEquals("weekly", kept.first().windowId)
    }

    @Test
    fun signingOutDeletesThatProvidersHistory() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        repository.saveWebPayload(AccountKey(AiProvider.CODEX), VALID, signIn = true)
        repository.disconnect(AccountKey(AiProvider.CLAUDE))

        assertTrue(repository.history(AccountKey(AiProvider.CLAUDE), Instant.EPOCH).first().isEmpty())
        assertEquals(1, repository.history(AccountKey(AiProvider.CODEX), Instant.EPOCH).first().size)
    }

    @Test
    fun readingsOlderThan35DaysAreDropped() = runTest {
        history.value = listOf(ReadingEntity(provider = "CLAUDE", windowId = "old", label = "Old", windowType = "WEEKLY", usedPercent = 10.0, resetsAtMillis = null, observedAtMillis = 0))
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)

        assertEquals(listOf("weekly"), repository.history(AccountKey(AiProvider.CLAUDE), Instant.EPOCH).first().map { it.windowId })
    }

    @Test
    fun accountsOfOneProviderAreStoredApart() = runTest {
        val first = AccountKey(AiProvider.CLAUDE)
        val second = AccountKey(AiProvider.CLAUDE, 2)
        repository.saveWebPayload(first, VALID, signIn = true)
        repository.saveWebPayload(second, VALID.replace("\"percent\":40", "\"percent\":90"), signIn = true)

        assertEquals(second, stored(second)!!.account)
        assertEquals(40.0, stored(first)!!.quotaWindows.single().usedPercent!!, 0.0)
        assertEquals(listOf(second to 90.0), repository.history(second, Instant.EPOCH).first().map { it.account to it.usedPercent })
        // The second account's first read has nothing to compare with, not the first account's.
        assertEquals(listOf<Pair<Double?, Double?>>(null to 40.0, null to 90.0), alertReads)

        repository.disconnect(second)
        assertNull(stored(second))
        assertTrue(repository.history(second, Instant.EPOCH).first().isEmpty())
        assertEquals(1, repository.history(first, Instant.EPOCH).first().size)
        // A provider's first account stays listed, so it can be connected again.
        repository.disconnect(first)
        assertEquals(ConnectionStatus.DISCONNECTED, stored(first)!!.connection.status)
    }

    @Test
    fun aReadStillRunningAtSignOutCannotBringTheAccountBack() = runTest {
        listOf(AccountKey(AiProvider.CLAUDE), AccountKey(AiProvider.CLAUDE, 2)).forEach { account ->
            repository.saveWebPayload(account, VALID, signIn = true)
            repository.requestRefresh(account)
            repository.disconnect(account)
            assertTrue(repository.refreshing.value.isEmpty())

            assertTrue(runCatching { repository.saveWebPayload(account, VALID) }.isFailure)
            repository.finishRefresh(account, UsageFailure.AuthExpired)
            assertTrue(stored(account)?.isActive != true)
            assertTrue(repository.history(account, Instant.EPOCH).first().isEmpty())
        }
    }

    @Test
    fun usageSavedBeforeAccountsWereNumberedIsAccountOne() = runTest {
        repository.saveWebPayload(AccountKey(AiProvider.CLAUDE), VALID, signIn = true)
        val row = rows.getValue("CLAUDE")
        val before = row.json.replace(Regex(",\"accountNumber\":1"), "")
        assertTrue(before != row.json)
        rows["CLAUDE"] = row.copy(json = before)

        assertEquals(AccountKey(AiProvider.CLAUDE), stored()!!.account)
        assertEquals(AccountKey(AiProvider.CLAUDE), stored()!!.quotaWindows.single().account)
    }

    private companion object {
        const val EMPTY = """{"schemaVersion":1,"planName":null,"windows":[]}"""
        const val VALID = """{"schemaVersion":1,"windows":[{"windowId":"weekly","label":"Weekly","windowType":"WEEKLY","percent":40,"percentMeaning":"USED"}]}"""
    }
}
