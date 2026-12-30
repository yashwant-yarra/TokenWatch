package com.tokenwatch.core.ui.theme

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.LocalOverscrollConfiguration
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.tokenwatch.R
import com.tokenwatch.core.ui.components.InkWash
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.BandTint

val LocalIsDarkTheme = staticCompositionLocalOf { false }

// Material roles mapped onto the concourse. Primary is the sign ink itself, so filled buttons read as
// black sign plates rather than a brand color; error is the held-back alert rose.
private val DarkColors = darkColorScheme(
    primary = Concourse.DarkInk,
    onPrimary = Concourse.DarkGround,
    primaryContainer = Concourse.DarkRaisedHigh,
    onPrimaryContainer = Concourse.DarkInk,
    secondary = Concourse.DarkInkMuted,
    onSecondary = Concourse.DarkGround,
    secondaryContainer = Concourse.DarkRaisedHigh,
    onSecondaryContainer = Concourse.DarkInk,
    tertiary = Concourse.DarkInkMuted,
    background = Concourse.DarkGround,
    onBackground = Concourse.DarkInk,
    surface = Concourse.DarkGround,
    onSurface = Concourse.DarkInk,
    surfaceVariant = Concourse.DarkRaised,
    onSurfaceVariant = Concourse.DarkInkMuted,
    surfaceContainerLowest = Concourse.DarkGround,
    surfaceContainerLow = Concourse.DarkRaised,
    surfaceContainer = Concourse.DarkRaised,
    surfaceContainerHigh = Concourse.DarkRaisedHigh,
    surfaceContainerHighest = Concourse.DarkRaisedHigh,
    outline = Concourse.DarkRim,
    outlineVariant = Concourse.DarkHairline,
    error = Concourse.DarkAlert,
    onError = Concourse.DarkGround,
    errorContainer = Concourse.DarkAlertSlip,
    onErrorContainer = Concourse.DarkOnAlertSlip,
    inverseSurface = Concourse.DarkInk,
    inverseOnSurface = Concourse.DarkGround,
)

private val LightColors = lightColorScheme(
    primary = Concourse.LightInk,
    onPrimary = Concourse.LightRaised,
    primaryContainer = Concourse.LightRaisedHigh,
    onPrimaryContainer = Concourse.LightInk,
    secondary = Concourse.LightInkMuted,
    onSecondary = Concourse.LightRaised,
    secondaryContainer = Concourse.LightRaisedHigh,
    onSecondaryContainer = Concourse.LightInk,
    tertiary = Concourse.LightInkMuted,
    background = Concourse.LightGround,
    onBackground = Concourse.LightInk,
    surface = Concourse.LightGround,
    onSurface = Concourse.LightInk,
    surfaceVariant = Concourse.LightRaised,
    onSurfaceVariant = Concourse.LightInkMuted,
    surfaceContainerLowest = Concourse.LightRaised,
    surfaceContainerLow = Concourse.LightRaised,
    surfaceContainer = Concourse.LightRaised,
    surfaceContainerHigh = Concourse.LightRaisedHigh,
    surfaceContainerHighest = Concourse.LightRaisedHigh,
    outline = Concourse.LightRim,
    outlineVariant = Concourse.LightHairline,
    error = Concourse.LightAlert,
    onError = Concourse.LightRaised,
    errorContainer = Concourse.LightAlertSlip,
    onErrorContainer = Concourse.LightOnAlertSlip,
    inverseSurface = Concourse.LightInk,
    inverseOnSurface = Concourse.LightRaised,
)

/** The one face: Inter, bundled. */
val SignFace = FontFamily(
    Font(R.font.inter_regular, FontWeight.Normal),
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

private fun style(size: Int, line: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = SignFace,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = line.sp,
    letterSpacing = tracking.sp,
    // Tabular figures everywhere, so percentages and countdowns don't shift as they update.
    fontFeatureSettings = "tnum",
)

/** A band's percent: bold sign figures, tight like a gate number. */
val Numeral = style(30, 32, FontWeight.Bold, -0.8)

/** The pass stub's percent: the one monumental figure on the screen. */
val Monumental = style(64, 60, FontWeight.Bold, -2.5)

/** Small caps-style field labels on the pass and the board's column heads. */
val FieldLabel = style(10, 12, FontWeight.SemiBold, 1.3)

// One sign face: Inter, set heavy for headings and figures, regular for prose.
private val AppTypography = Typography(
    displayLarge = style(56, 60, FontWeight.Bold, -1.5),
    displayMedium = style(46, 50, FontWeight.Bold, -1.2),
    displaySmall = style(38, 42, FontWeight.Bold, -1.0),
    headlineLarge = style(32, 36, FontWeight.Bold, -0.8),
    headlineMedium = style(26, 30, FontWeight.Bold, -0.6),
    headlineSmall = style(22, 26, FontWeight.Bold, -0.4),
    titleLarge = style(20, 24, FontWeight.Bold, -0.3),
    titleMedium = style(16, 22, FontWeight.SemiBold, -0.1),
    titleSmall = style(14, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 24, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 16, FontWeight.Normal),
    labelLarge = style(14, 20, FontWeight.Medium),
    labelMedium = style(12, 16, FontWeight.Medium),
    labelSmall = style(11, 14, FontWeight.Medium, 0.2),
)

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TokenWatchTheme(darkTheme: Boolean, tints: Map<AccountKey, BandTint>, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalIsDarkTheme provides darkTheme, LocalBandTints provides tints) {
        val colors = if (darkTheme) DarkColors else LightColors
        MaterialTheme(colorScheme = colors, typography = AppTypography) {
            // No platform ripple or stretch: presses wash with ink, lists stop at their edge.
            CompositionLocalProvider(
                LocalIndication provides InkWash(colors.onSurface),
                LocalOverscrollConfiguration provides null,
                content = content,
            )
        }
    }
}
