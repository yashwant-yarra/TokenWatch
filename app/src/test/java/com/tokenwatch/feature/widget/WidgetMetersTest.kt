package com.tokenwatch.feature.widget

import com.tokenwatch.core.ui.components.AlertLimits
import com.tokenwatch.domain.model.AccountKey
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

class WidgetMetersTest {
    private fun snapshot(provider: AiProvider, status: ConnectionStatus, vararg windows: Pair<QuotaWindowType, Double>, number: Int = 1) = ProviderSnapshot(
        connection = ProviderConnection(
            provider = provider,
            status = status,
            integrationStatus = IntegrationStatus.PARTIAL_SUPPORT,
            capabilities = ProviderCapabilities.NONE,
            accountNumber = number,
        ),
        quotaWindows = windows.map { (type, used) ->
            QuotaWindow(provider, type.name, type.name, type, usedPercent = used, observedAt = Instant.EPOCH, source = UsageSource.WEB_PAGE, accountNumber = number)
        },
    )

    @Test
    fun eachWidgetPicksItsOwnWindowInFixedProviderOrder() {
        val snapshots = listOf(
            // Listed out of order and with weekly first, like the page reader can return them.
            snapshot(AiProvider.GEMINI, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 5.0, QuotaWindowType.ROLLING_HOURS to 1.0),
            snapshot(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 35.0, QuotaWindowType.ROLLING_HOURS to 38.0),
            snapshot(AiProvider.COPILOT, ConnectionStatus.CONNECTED, QuotaWindowType.MONTHLY to 25.0),
            snapshot(AiProvider.GROK, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 40.0),
        )
        // Copilot (monthly) and Grok (weekly) have no session window: they sit on the weekly widget only.
        assertEquals(listOf(38.0, null, 1.0, null), widgetMeters(snapshots, WidgetKind.SESSION).map { it.usedPercent })
        assertEquals(listOf(35.0, null, 5.0, 25.0, 40.0), widgetMeters(snapshots, WidgetKind.WEEKLY).map { it.usedPercent })
        assertEquals(AiProvider.entries - AiProvider.COPILOT - AiProvider.GROK - AiProvider.ANTIGRAVITY_CLAUDE, widgetMeters(snapshots, WidgetKind.SESSION).map { it.account.provider })
        assertEquals("MONTHLY", widgetMeters(snapshots, WidgetKind.WEEKLY).first { it.account.provider == AiProvider.COPILOT }.windowLabel)
    }

    @Test
    fun combinedWidgetShowsSessionAsTheGlassAndWeeklyAsTheBar() {
        val snapshots = listOf(
            snapshot(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 35.0, QuotaWindowType.ROLLING_HOURS to 38.0),
            snapshot(AiProvider.CODEX, ConnectionStatus.DISCONNECTED, QuotaWindowType.WEEKLY to 80.0, QuotaWindowType.ROLLING_HOURS to 10.0),
            snapshot(AiProvider.COPILOT, ConnectionStatus.CONNECTED, QuotaWindowType.MONTHLY to 25.0),
            snapshot(AiProvider.GROK, ConnectionStatus.CONNECTED, QuotaWindowType.ROLLING_HOURS to 15.0),
        )
        val meters = combinedMeters(snapshots)
        assertEquals(AiProvider.entries - AiProvider.ANTIGRAVITY - AiProvider.ANTIGRAVITY_CLAUDE, meters.map { it.first.account.provider })
        // Glass, bar: session and weekly; nothing for a signed-out provider; an account's only window is never repeated as a bar.
        assertEquals(
            listOf(38.0 to 35.0, null to null, null to null, 25.0 to null, 15.0 to null),
            meters.map { (glass, bar) -> glass.usedPercent to bar?.usedPercent },
        )
    }

    @Test
    fun metersUseTheUsersAlertLimitsPerWindowKind() {
        val snapshots = listOf(
            snapshot(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 83.0, QuotaWindowType.ROLLING_HOURS to 50.0),
            snapshot(AiProvider.COPILOT, ConnectionStatus.CONNECTED, QuotaWindowType.MONTHLY to 85.0),
        )
        val limits = AlertLimits(session = 60, weekly = 80)
        val (claudeGlass, claudeBar) = combinedMeters(snapshots, limits).first()
        assertEquals(60 to false, claudeGlass.alertUsed to claudeGlass.pastLine)
        assertEquals(80 to true, claudeBar!!.alertUsed to claudeBar.pastLine)
        // Copilot's monthly glass uses the weekly limit, as alerts do.
        assertEquals(80 to true, combinedMeters(snapshots, limits).first { it.first.account.provider == AiProvider.COPILOT }.first.let { it.alertUsed to it.pastLine })
        // Alerts off: no line, and only nearly full windows (90% used) read as past it.
        val off = combinedMeters(snapshots).first()
        assertEquals(listOf(null to false, null to false), listOf(off.first, off.second!!).map { it.alertUsed to it.pastLine })
    }

    @Test
    fun customWidgetShowsOnlyItsProviders() {
        val snapshots = listOf(snapshot(AiProvider.GROK, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 40.0))
        val config = CustomWidgetConfig(WidgetKind.COMBINED, listOf(AccountKey(AiProvider.GROK), AccountKey(AiProvider.CLAUDE)))
        // Kept in the app's provider order whatever order they were picked in; Grok's weekly window is its glass.
        assertEquals(
            listOf(AiProvider.CLAUDE to null, AiProvider.GROK to 40.0),
            combinedMeters(snapshots, accounts = CustomWidgetConfig.decode(config.encode())!!.shown).map { it.first.account.provider to it.first.usedPercent },
        )
    }

    @Test
    fun builtInWidgetsShowEachProvidersFirstConnectedAccount() {
        val first = snapshot(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 10.0)
        val second = snapshot(AiProvider.CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 20.0, number = 2)
        assertEquals(10.0, widgetMeters(listOf(first, second), WidgetKind.WEEKLY).first().usedPercent!!, 0.0)
        val signedOut = snapshot(AiProvider.CLAUDE, ConnectionStatus.DISCONNECTED)
        assertEquals(20.0, widgetMeters(listOf(signedOut, second), WidgetKind.WEEKLY).first().usedPercent!!, 0.0)
        // A custom widget shows exactly the accounts picked.
        val both = listOf(AccountKey(AiProvider.CLAUDE), AccountKey(AiProvider.CLAUDE, 2))
        assertEquals(listOf(10.0, 20.0), widgetMeters(listOf(first, second), WidgetKind.WEEKLY, accounts = both).map { it.usedPercent })
    }

    @Test
    fun connectedProvidersGetTheMetersWhenThereAreMoreProvidersThanRoom() {
        val snapshots = listOf(snapshot(AiProvider.ANTIGRAVITY, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 9.0))
        // Unconnected Grok gives way, and the rest keep their usual order.
        assertEquals(AiProvider.entries - AiProvider.GROK - AiProvider.ANTIGRAVITY_CLAUDE, widgetMeters(snapshots, WidgetKind.WEEKLY).map { it.account.provider })
    }

    @Test
    fun antigravitysTwoSidesGetAMeterEach() {
        val snapshots = listOf(
            snapshot(AiProvider.ANTIGRAVITY, ConnectionStatus.CONNECTED, QuotaWindowType.ROLLING_HOURS to 9.0),
            snapshot(AiProvider.ANTIGRAVITY_CLAUDE, ConnectionStatus.CONNECTED, QuotaWindowType.ROLLING_HOURS to 70.0),
        )
        assertEquals(listOf(null, null, null, 9.0, 70.0), widgetMeters(snapshots, WidgetKind.SESSION).map { it.usedPercent })
    }

    @Test
    fun anAccountWithSeveralWindowsOfAKindShowsTheOneClosestToItsLimit() {
        val snapshots = listOf(
            snapshot(AiProvider.ANTIGRAVITY, ConnectionStatus.CONNECTED, QuotaWindowType.WEEKLY to 9.0, QuotaWindowType.WEEKLY to 70.0, QuotaWindowType.WEEKLY to 0.0),
        )
        assertEquals(70.0, widgetMeters(snapshots, WidgetKind.WEEKLY).last().usedPercent!!, 0.0)
    }

    @Test
    fun signedOutProviderShowsNoPercentInsteadOfOldData() {
        val snapshots = listOf(snapshot(AiProvider.CODEX, ConnectionStatus.DISCONNECTED, QuotaWindowType.WEEKLY to 80.0))
        assertEquals(null, widgetMeters(snapshots, WidgetKind.WEEKLY).first { it.account.provider == AiProvider.CODEX }.usedPercent)
    }
}
