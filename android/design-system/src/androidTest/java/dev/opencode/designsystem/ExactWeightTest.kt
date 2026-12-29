package dev.opencode.designsystem

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** A style's weight between two hundreds is drawn as it is where the system's font can, as Android's own does. */
class ExactWeightTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aWeightBetweenTwoHundredsIsDrawnBetweenThem() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("traderepublic")
        var weight by mutableStateOf<Int?>(null)
        rule.setContent {
            DSTheme(style) {
                val body = DSTheme.type.body.text
                assertEquals(580, body.fontWeight?.weight)
                val large = body.copy(color = Color.Black, fontSize = 200.sp, lineHeight = 240.sp)
                Box(Modifier.background(Color.White).testTag("word")) {
                    BasicText("ll", style = weight?.let { large.copy(fontWeight = FontWeight(it)) } ?: large)
                }
            }
        }

        fun ink(of: Int?): Float {
            weight = of
            rule.waitForIdle()
            val map = rule.onNodeWithTag("word").captureToImage().toPixelMap()
            return (0 until map.width).sumOf { 1.0 - map[it, map.height / 2].red }.toFloat()
        }
        val own = ink(null)
        val inks = listOf(500, 580, 600).map(::ink)
        assertEquals(inks[1], own, 0.01f)
        assertTrue("500, 580, 600: $inks", inks[0] < inks[1] && inks[1] < inks[2])
    }
}
