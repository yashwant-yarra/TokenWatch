package com.tokenwatch.core.ui.theme

import com.tokenwatch.domain.model.BandTint
import org.junit.Assert.assertTrue
import org.junit.Test

class BandTintTest {
    @Test
    fun everyPickableColorStaysReadable() {
        for (hue in 0..359 step 5) for (saturation in 0..100 step 10) {
            val tint = BandTint(hue, saturation)
            assertTrue("$tint type", contrast(tint.band(), Concourse.SignInk) >= 7f)
            assertTrue("$tint line on dark", contrast(tint.band(), Concourse.DarkGround) >= 3f)
            assertTrue("$tint line on light", contrast(tint.lineOnLight(), Concourse.LightGround) >= 3f)
        }
    }
}
