package com.tokenwatch.core.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.AiProvider
import com.tokenwatch.domain.model.BandTint

// The Concourse: a pale stone ground (light) or near-black (dark), black sign type, provider-coloured
// sign bands over an empty track, and one rose red held back for alerts only.
internal object Concourse {
    val DarkGround = Color(0xFF121311)
    val DarkRaised = Color(0xFF1B1C1A)
    val DarkRaisedHigh = Color(0xFF262724)
    val DarkInk = Color(0xFFF1F0EA)
    val DarkInkMuted = Color(0xFFA3A198)
    val DarkRim = Color(0xFF6E6D66)
    val DarkHairline = Color(0xFF2A2B28)
    val DarkTrack = Color(0xFF2B2C29)
    val DarkAlert = Color(0xFFFF5468)
    val DarkAlertSlip = Color(0xFF3A1419)
    val DarkOnAlertSlip = Color(0xFFFFD6DC)
    val DarkBar = Color(0xFF000000)

    val LightGround = Color(0xFFECEBE6)
    val LightRaised = Color(0xFFF6F5F1)
    val LightRaisedHigh = Color(0xFFDEDCD5)
    val LightInk = Color(0xFF111111)
    val LightInkMuted = Color(0xFF5B5A54)
    val LightRim = Color(0xFF8A887F)
    val LightHairline = Color(0xFFCFCDC5)
    val LightTrack = Color(0xFFD9D7CF)
    val LightAlert = Color(0xFFC4243A)
    val LightAlertSlip = Color(0xFFFADADF)
    val LightOnAlertSlip = Color(0xFF5C0C1A)
    val LightBar = Color(0xFF111111)

    /** Sign type on a provider band, and the plate behind every provider mark: black in both themes. */
    val SignInk = Color(0xFF111111)
}

/** The sign tokens Material's roles don't cover. */
data class SignColors(
    /** The empty part of a band: what has been used. */
    val track: Color,
    /** The bottom bar and pictogram plates' surround. */
    val bar: Color,
    val onBar: Color,
    val onBarMuted: Color,
)

@Composable
@ReadOnlyComposable
fun signColors(): SignColors = if (LocalIsDarkTheme.current) {
    SignColors(Concourse.DarkTrack, Concourse.DarkBar, Concourse.DarkInk, Concourse.DarkInkMuted)
} else {
    SignColors(Concourse.LightTrack, Concourse.LightBar, Concourse.LightRaised, Concourse.DarkInkMuted)
}

object ProviderColors {
    // Lines and marks on the ground (the history chart): each provider's own brand hue, tuned per ground
    // for at least 3:1 against it.
    private val light = mapOf(
        AiProvider.CLAUDE to Color(0xFFC15F3C),
        AiProvider.CODEX to Color(0xFF0A7F62),
        AiProvider.GEMINI to Color(0xFF2F6FD6),
        AiProvider.COPILOT to Color(0xFF8250DF),
        AiProvider.GROK to Color(0xFF55606E),
        AiProvider.ANTIGRAVITY to Color(0xFF846500),
        AiProvider.ANTIGRAVITY_CLAUDE to Color(0xFF4F7A1A),
    )
    private val dark = mapOf(
        AiProvider.CLAUDE to Color(0xFFE08B6B),
        AiProvider.CODEX to Color(0xFF3CCB9C),
        AiProvider.GEMINI to Color(0xFF6FA8FF),
        AiProvider.COPILOT to Color(0xFFA371F7),
        AiProvider.GROK to Color(0xFFB4BFCC),
        AiProvider.ANTIGRAVITY to Color(0xFFE3C44F),
        AiProvider.ANTIGRAVITY_CLAUDE to Color(0xFFB4D667),
    )

    // Sign bands: the same bright panel in both themes, light enough that black sign type reads on it
    // at 7:1 or better. Grok's mark is black and white, so its band is steel;
    // Antigravity's is gold, the hue furthest from the other five, and its Claude side's is the lime next to it.
    private val bands = mapOf(
        AiProvider.CLAUDE to Color(0xFFE89A7B),
        AiProvider.CODEX to Color(0xFF3CCB9C),
        AiProvider.GEMINI to Color(0xFF8DB8FF),
        AiProvider.COPILOT to Color(0xFFB79CFF),
        AiProvider.GROK to Color(0xFF99A1AE),
        AiProvider.ANTIGRAVITY to Color(0xFFE3C44F),
        AiProvider.ANTIGRAVITY_CLAUDE to Color(0xFFB4D667),
    )

    /** An account's line colour on the ground. */
    @Composable
    @ReadOnlyComposable
    fun of(account: AccountKey): Color {
        val tint = LocalBandTints.current[account]
        return when {
            tint == null -> (if (LocalIsDarkTheme.current) dark else light).getValue(account.provider)
            LocalIsDarkTheme.current -> tint.band()
            else -> tint.lineOnLight()
        }
    }

    /** An account's sign band. */
    @Composable
    @ReadOnlyComposable
    fun band(account: AccountKey): Color = band(account, LocalBandTints.current[account])

    /** The band with [tint] picked, or the provider's own when it's null. Also for home-screen widgets, outside Compose. */
    fun band(account: AccountKey, tint: BandTint?): Color = tint?.band() ?: bands.getValue(account.provider)
}

/** The colours picked in Settings. */
val LocalBandTints = staticCompositionLocalOf { emptyMap<AccountKey, BandTint>() }

/** The deepest shade of this tint that black sign type still reads on at 7:1. */
internal fun BandTint.band(): Color = shade(62..100) { contrast(it, Concourse.SignInk) >= 7f }

/** The brightest shade of this tint that still shows on the light ground at 3:1. On the dark ground the band itself does. */
internal fun BandTint.lineOnLight(): Color = shade(60 downTo 0) { contrast(it, Concourse.LightGround) >= 3f }

private fun BandTint.shade(lightness: IntProgression, readable: (Color) -> Boolean): Color =
    lightness.asSequence().map { Color.hsl(hue.toFloat(), saturation / 100f, it / 100f) }.first(readable)

internal fun contrast(a: Color, b: Color): Float {
    val (dark, light) = listOf(a.luminance(), b.luminance()).sorted()
    return (light + 0.05f) / (dark + 0.05f)
}
