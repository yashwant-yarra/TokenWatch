package com.tokenwatch.feature.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.graphics.ColorUtils
import com.tokenwatch.core.ui.components.BenchDialog
import com.tokenwatch.core.ui.components.MiniBand
import com.tokenwatch.core.ui.components.PlateButton
import com.tokenwatch.core.ui.components.PlateStyle
import com.tokenwatch.core.ui.components.ScaleSlider
import com.tokenwatch.core.ui.components.SignPlate
import com.tokenwatch.core.ui.theme.Concourse
import com.tokenwatch.core.ui.theme.ProviderColors
import com.tokenwatch.core.ui.theme.band
import com.tokenwatch.domain.model.AccountKey
import com.tokenwatch.domain.model.BandTint
import kotlin.math.roundToInt

/** Every account with its color; tapping one opens the picker. */
@Composable
internal fun AccountColors(accounts: List<AccountKey>, colors: Map<AccountKey, BandTint>, onPick: (AccountKey, BandTint?) -> Unit) {
    var picking by remember { mutableStateOf<AccountKey?>(null) }
    Column {
        accounts.forEach { account ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClickLabel = "Change color") { picking = account }
                    .heightIn(min = 48.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SignPlate(account.provider)
                Text(account.displayName, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium))
                Text(
                    if (account in colors) "Custom" else "Default",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MiniBand(100.0, account, stale = false)
            }
        }
    }
    picking?.let { account ->
        ColorPicker(account, colors[account], onSave = { picking = null; onPick(account, it) }, onDismiss = { picking = null })
    }
}

/** Hue and strength on two scales. There's no brightness: it's worked out so the sign type stays readable on the band. */
@Composable
private fun ColorPicker(account: AccountKey, saved: BandTint?, onSave: (BandTint?) -> Unit, onDismiss: () -> Unit) {
    // Null is the provider's own color, kept exactly until a scale is moved.
    var picked by remember { mutableStateOf(saved) }
    val shown = picked ?: remember(account) { nearestTint(account) }
    BenchDialog(
        title = "${account.displayName} color",
        text = "Used for its bands, history line and widgets.",
        confirmLabel = "Save",
        onConfirm = { onSave(picked) },
        onDismiss = onDismiss,
    ) {
        Column(Modifier.padding(end = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                Modifier.fillMaxWidth().background(ProviderColors.band(account, picked)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                SignPlate(account.provider)
                Text(account.displayName, style = MaterialTheme.typography.titleSmall, color = Concourse.SignInk)
            }
            TintScale("Color", shown.hue / HUE_STEP, 0..359 / HUE_STEP, { "${it * HUE_STEP} degrees" }, { shown.copy(hue = it * HUE_STEP) }) { picked = it }
            TintScale("Strength", shown.saturation / 10, 0..10, { "${it * 10} percent" }, { shown.copy(saturation = it * 10) }) { picked = it }
            PlateButton("Use default", { picked = null }, style = PlateStyle.QUIET, enabled = picked != null)
        }
    }
}

/** A scale under a strip of the colors it picks from. */
@Composable
private fun TintScale(label: String, value: Int, range: IntRange, stateLabel: (Int) -> String, tintAt: (Int) -> BandTint, onPick: (BandTint) -> Unit) {
    Column {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        // Inset like the scale's own ends, so each color sits right above its tick.
        Spacer(
            Modifier
                .padding(start = 10.dp, end = 10.dp, top = 6.dp, bottom = 4.dp)
                .fillMaxWidth()
                .height(14.dp)
                .background(Brush.horizontalGradient(range.map { tintAt(it).band() })),
        )
        ScaleSlider(
            value = value,
            range = range,
            onValueChange = { onPick(tintAt(it)) },
            onValueChangeFinished = {},
            stateLabel = stateLabel,
            modifier = Modifier.semantics { contentDescription = label },
        )
    }
}

private const val HUE_STEP = 10

/** Where the scales start for a provider's own color. */
private fun nearestTint(account: AccountKey): BandTint {
    val hsl = FloatArray(3)
    ColorUtils.colorToHSL(ProviderColors.band(account, null).toArgb(), hsl)
    return BandTint((hsl[0] / HUE_STEP).roundToInt() * HUE_STEP % 360, (hsl[1] * 10).roundToInt() * 10)
}
