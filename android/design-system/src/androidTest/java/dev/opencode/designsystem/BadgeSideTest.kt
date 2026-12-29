package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.navigation.onGlyphCorner
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** The badge on a glyph of a bar is at the end side, in either reading direction. */
class BadgeSideTest {
    @get:Rule
    val rule = createComposeRule()

    private val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")

    @Test
    fun aBadgeOnAGlyphChangesSides() {
        var direction by mutableStateOf(LayoutDirection.Ltr)
        rule.setContent {
            DSTheme(style) {
                CompositionLocalProvider(LocalLayoutDirection provides direction) {
                    Box(Modifier.size(80.dp).testTag("item"), Alignment.Center) {
                        Box(Modifier.onGlyphCorner(24.dp, inside = true)) { Box(Modifier.size(16.dp).testTag("badge")) }
                    }
                }
            }
        }

        fun bounds(tag: String) = rule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
        val item = bounds("item")
        val before = bounds("badge").left - item.left
        assertTrue("it starts at $before", before > 40.dp)
        rule.runOnIdle { direction = LayoutDirection.Rtl }
        rule.waitForIdle()
        assertEquals(before.value, (item.right - bounds("badge").right).value, 0.6f)
    }
}
