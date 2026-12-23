package com.universalgamepad.app.layout

import org.junit.Assert.assertTrue
import org.junit.Test

class PresetsTest {
    @Test
    fun everyControllerFitsTheScreenWithoutOverlap() {
        for ((width, height) in listOf(640f to 360f, 800f to 360f, 915f to 412f, 1280f to 800f)) {
            for (preset in PAD_PRESETS) {
                val spots = preset.spots(width, height)
                for ((i, a) in spots.withIndex()) {
                    val where = "${preset.id} ${a.label} at $width x $height"
                    assertTrue(where, a.x >= 0 && a.y >= 0 && a.x + a.width <= width && a.y + a.height <= height)
                    for (b in spots.drop(i + 1)) {
                        val apart = a.x + a.width <= b.x || b.x + b.width <= a.x ||
                            a.y + a.height <= b.y || b.y + b.height <= a.y
                        // Round buttons in a diamond may share box corners, not their circles.
                        val dx = (a.x + a.width / 2) - (b.x + b.width / 2)
                        val dy = (a.y + a.height / 2) - (b.y + b.height / 2)
                        val round = a.kind == SpotKind.BUTTON && b.kind == SpotKind.BUTTON &&
                            dx * dx + dy * dy >= (a.width + b.width) * (a.width + b.width) / 4
                        assertTrue("$where overlaps ${b.label}", apart || round)
                    }
                }
            }
        }
    }
}
