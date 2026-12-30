package com.tokenwatch.data.repository

import com.tokenwatch.data.local.ReadingDao
import com.tokenwatch.data.local.ReadingEntity
import com.tokenwatch.data.local.SnapshotDao
import com.tokenwatch.data.local.SnapshotEntity
import com.tokenwatch.data.web.SanitizedQuotaPayload
import com.tokenwatch.data.web.parseSanitizedQuotaPayload
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.ConnectionStatus
import com.tokenwatch.domain.model.IntegrationStatus
import com.tokenwatch.domain.model.ProviderCapabilities
import com.tokenwatch.domain.model.ProviderConnection
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.QuotaWindow
import com.tokenwatch.domain.model.QuotaWindowType
import com.tokenwatch.domain.model.UsageFailure
import com.tokenwatch.domain.model.UsageSource
import com.tokenwatch.domain.repository.UsageAlertSink
import com.tokenwatch.domain.repository.UsageRepository
import java.time.Clock
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json

@Singleton
class UsageRepositoryImpl @Inject constructor(
    private val dao: SnapshotDao,
    private val readings: ReadingDao,
    private val json: Json,
    private val clock: Clock,
    private val alerts: UsageAlertSink,
) : UsageRepository {

    private val _refreshing = MutableStateFlow<Set<AccountKey>>(emptySet())
    override val refreshing: StateFlow<Set<AccountKey>> = _refreshing.asStateFlow()

    // Keeps a read that's being saved from interleaving with signing that account out.
    private val writes = Mutex()

    private val _hasRefreshed = MutableStateFlow(false)
    override val hasRefreshed: StateFlow<Boolean> = _hasRefreshed.asStateFlow()

    override val snapshots: Flow<List<ProviderSnapshot>> = dao.observeAll()
        .map { rows -> rows.mapNotNull(::decode).flatMap { it.split() }.sortedBy { it.account } }
        .distinctUntilChanged()

    override fun snapshot(account: AccountKey): Flow<ProviderSnapshot?> =
        snapshots.map { list -> list.firstOrNull { it.account == account } }.distinctUntilChanged()

    override suspend fun refreshAll() {
        AiProvider.entries.filter { it == it.source }.forEach { provider ->
            if (dao.get(provider.name) == null) write(ProviderSnapshot(connection = placeholderConnection(provider)))
        }
        _hasRefreshed.value = true
    }

    override suspend fun disconnect(account: AccountKey) = disconnectSource(account.source)

    private suspend fun disconnectSource(account: AccountKey) {
        _refreshing.update { it - account }
        writes.withLock {
            // Signing out removes that account's usage from the device, history included. History goes first:
            // the snapshot going away closes the account's screen, which would cancel anything after it.
            readings.deleteProvider(account.id)
            if (account.number == 1) write(ProviderSnapshot(connection = placeholderConnection(account.provider))) else dao.delete(account.id)
        }
    }

    override fun requestRefresh(account: AccountKey) = _refreshing.update { it + account.source }

    override suspend fun saveWebPayload(account: AccountKey, rawJson: String, signIn: Boolean) =
        saveSourcePayload(account.source, rawJson, signIn)

    private suspend fun saveSourcePayload(account: AccountKey, rawJson: String, signIn: Boolean) {
        val observedAt = clock.instant()
        val payload = parseSanitizedQuotaPayload(json, rawJson, account, observedAt)
        val (old, snapshot) = writes.withLock {
            val old = dao.get(account.id)?.let(::decode)
            check(signIn || old?.isActive == true) { "${account.id} is not connected" }
            val snapshot = connectedSnapshot(account, payload, old, observedAt)
            write(snapshot)
            record(payload.windows)
            old to snapshot
        }
        val before = old?.split().orEmpty()
        snapshot.split().forEach { new -> alerts.onUsageRead(before.firstOrNull { it.account == new.account }, new) }
    }

    private fun connectedSnapshot(account: AccountKey, payload: SanitizedQuotaPayload, old: ProviderSnapshot?, observedAt: Instant) =
        ProviderSnapshot(
            connection = ProviderConnection(
                provider = account.provider,
                status = ConnectionStatus.CONNECTED,
                integrationStatus = IntegrationStatus.PARTIAL_SUPPORT,
                capabilities = ProviderCapabilities(
                    quotaWindows = true,
                    resetTimes = payload.windows.any { it.resetsAt != null },
                    subscriptionInfo = payload.planName != null,
                ),
                planName = payload.planName,
                // Keep the last known address if this read didn't find one (the page may not have drawn it yet).
                accountLabel = payload.accountLabel ?: old?.connection?.accountLabel,
                integrationNote = "Usage is read on-device from the provider's signed-in usage page.",
                lastSyncedAt = observedAt,
                accountNumber = account.number,
            ),
            quotaWindows = payload.windows,
            fetchedAt = observedAt,
        )

    override suspend fun finishRefresh(account: AccountKey, failure: UsageFailure?) = finishSourceRefresh(account.source, failure)

    private suspend fun finishSourceRefresh(account: AccountKey, failure: UsageFailure?) {
        if (failure != null) {
            writes.withLock {
                // Signed out while the read was running: there is nothing left to mark.
                dao.get(account.id)?.let(::decode)?.takeIf { it.isActive }?.let { old ->
                    val status = if (failure == UsageFailure.AuthExpired) ConnectionStatus.EXPIRED else old.connection.status
                    write(old.copy(connection = old.connection.copy(status = status), lastFailure = failure))
                }
            }
        }
        _refreshing.update { it - account }
    }

    override suspend fun clearCache() = writes.withLock {
        dao.clear()
        readings.clear()
        AiProvider.entries.filter { it == it.source }.forEach { write(ProviderSnapshot(connection = placeholderConnection(it))) }
    }

    private suspend fun write(snapshot: ProviderSnapshot) {
        dao.upsert(
            SnapshotEntity(
                provider = snapshot.account.id,
                json = json.encodeToString(ProviderSnapshot.serializer(), snapshot),
                updatedAtMillis = clock.millis(),
            ),
        )
    }

    private fun decode(entity: SnapshotEntity): ProviderSnapshot? =
        runCatching { json.decodeFromString(ProviderSnapshot.serializer(), entity.json) }.getOrNull()

    private fun placeholderConnection(provider: AiProvider) = ProviderConnection(
        provider = provider,
        status = ConnectionStatus.DISCONNECTED,
        integrationStatus = IntegrationStatus.PARTIAL_SUPPORT,
        capabilities = ProviderCapabilities.NONE,
        integrationNote = "Usage is read from the provider page in a private on-device web session.",
    )

    override fun history(account: AccountKey, since: Instant): Flow<List<QuotaWindow>> =
        readings.observeSince(account.source.id, since.toEpochMilli())
            .map { rows -> rows.mapNotNull(::toWindow).filter { it.account == account } }

    override fun historyAll(since: Instant): Flow<List<QuotaWindow>> =
        readings.observeAllSince(since.toEpochMilli()).map { rows -> rows.mapNotNull(::toWindow) }

    /** A stored reading back as a window; rows from a provider or window type this build doesn't know are skipped. */
    private fun toWindow(row: ReadingEntity): QuotaWindow? {
        val account = AccountKey.parse(row.provider) ?: return null
        val type = runCatching { QuotaWindowType.valueOf(row.windowType) }.getOrNull() ?: return null
        return QuotaWindow(
            provider = account.provider,
            windowId = row.windowId,
            label = row.label,
            windowType = type,
            usedPercent = row.usedPercent,
            resetsAt = row.resetsAtMillis?.let(Instant::ofEpochMilli),
            observedAt = Instant.ofEpochMilli(row.observedAtMillis),
            source = UsageSource.WEB_PAGE,
            accountNumber = account.number,
        ).split()
    }

    /** Keeps each reading for the history chart, and drops readings older than [HISTORY_KEPT]. */
    private suspend fun record(windows: List<QuotaWindow>) {
        readings.insertAll(
            windows.map {
                ReadingEntity(
                    provider = it.account.id,
                    windowId = it.windowId,
                    label = it.label,
                    windowType = it.windowType.name,
                    usedPercent = it.usedPercent,
                    resetsAtMillis = it.resetsAt?.toEpochMilli(),
                    observedAtMillis = it.observedAt.toEpochMilli(),
                )
            },
        )
        readings.deleteOlderThan(clock.instant().minus(HISTORY_KEPT).toEpochMilli())
    }

    private companion object {
        val HISTORY_KEPT: Duration = Duration.ofDays(35)
    }
}
