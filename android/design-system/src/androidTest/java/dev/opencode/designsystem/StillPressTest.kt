package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.draw.DSPressable
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** With the system's animations off, and the press under the content. One that lies over it is the system's ripple also then. */
class StillPressTest {
    @get:Rule
    val rule =
        createComposeRule(
            object : MotionDurationScale {
                override val scaleFactor = 0f
            },
        )

    @Test
    fun aPressIsFlatAndThereAtOnce() {
        val assets = InstrumentationRegistry.getInstrumentation().targetContext.assets
        val library =
            DSLibrary.parse { path ->
                val text = assets.open("design-system/$path").bufferedReader().use { it.readText() }
                text.replace("\"pressPlace\": \"over\"", "\"pressPlace\": \"under\"")
            }
        val style = library.style("opencode")
        rule.setContent {
            DSTheme(style, dark = false) {
                Box(Modifier.testTag("page").background(DSTheme.colors.bg).padding(16.dp)) {
                    DSPressable(
                        {},
                        dsFill("ghost"),
                        RoundedCornerShape(16.dp),
                        Modifier.testTag("shape"),
                    ) { Box(Modifier.size(200.dp, 80.dp)) }
                }
            }
        }
        rule.mainClock.autoAdvance = false
        rule.onNodeWithTag("shape").performTouchInput { down(Offset(20f, 20f)) }
        repeat(2) { rule.mainClock.advanceTimeByFrame() }
        val now = rule.onNodeWithTag("page").captureToImage().toPixelMap()
        val colors = style.theme(null).light
        val whole = colors.text.copy(alpha = style.state.pressedOverlay).compositeOver(colors.bg)
        for (x in listOf(.22f, .5f, .9f)) assertEquals("at $x", whole.red, now[(now.width * x).toInt(), now.height / 2].red, .008f)
        rule.onNodeWithTag("shape").performTouchInput { up() }
    }
}
