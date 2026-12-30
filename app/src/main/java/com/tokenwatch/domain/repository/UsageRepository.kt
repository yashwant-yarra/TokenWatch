package com.tokenwatch.domain.repository

import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.ProviderSnapshot
import com.tokenwatch.domain.model.UsageFailure
import com.tokenwatch.domain.model.QuotaWindow
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/**
 * Room is the single source of truth: refreshes write to it and the UI observes it. Antigravity's Claude side
 * is read, refreshed and signed out together with Antigravity; asking for either does both ([AccountKey.source]).
 */
interface UsageRepository {
    val snapshots: Flow<List<ProviderSnapshot>>

    /** Accounts being re-read, by their [AccountKey.source]. */
    val refreshing: StateFlow<Set<AccountKey>>
    val hasRefreshed: StateFlow<Boolean>

    fun snapshot(account: AccountKey): Flow<ProviderSnapshot?>

    suspend fun refreshAll()

    /** Forgets [account]'s usage and history. A provider's first account stays as a disconnected placeholder; others are removed. */
    suspend fun disconnect(account: AccountKey)

    /** Asks the on-screen page reader to re-read [account]'s usage page; [refreshing] tracks it. */
    fun requestRefresh(account: AccountKey)

    /**
     * Validates a page-extraction payload and stores it. Throws if it holds no usable quota. Only a
     * [signIn] can connect an account: any other read throws when [account] isn't connected, so one still
     * running when the user signs out can't bring the account back.
     */
    suspend fun saveWebPayload(account: AccountKey, rawJson: String, signIn: Boolean = false)

    /** Ends a refresh. A [failure] keeps the cached usage and is shown next to it. */
    suspend fun finishRefresh(account: AccountKey, failure: UsageFailure?)

    suspend fun clearCache()

    /** Every stored reading of [account]'s windows since [since], oldest first. */
    fun history(account: AccountKey, since: Instant): Flow<List<QuotaWindow>>

    /** Every stored reading of every account since [since], oldest first. */
    fun historyAll(since: Instant): Flow<List<QuotaWindow>>
}
