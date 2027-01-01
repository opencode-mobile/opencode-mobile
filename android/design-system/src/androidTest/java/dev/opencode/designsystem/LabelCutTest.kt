package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.LocalDSCutsAtHeight
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** What becomes of words in less height than they need. */
class LabelCutTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun wordsEndWithDotsUnlessTheAppCutsThem() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        val lines = mutableMapOf<Boolean, TextLayoutResult>()
        rule.setContent {
            DSTheme(style) {
                for (cuts in listOf(false, true)) {
                    CompositionLocalProvider(LocalDSCutsAtHeight provides cuts) {
                        Box(Modifier.size(80.dp, 50.dp)) {
                            DSLabel("More words than there is any room for in here", DSTheme.type.body, onTextLayout = { lines[cuts] = it })
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
        assertEquals(true, lines.getValue(false).run { isLineEllipsized(lineCount - 1) })
        assertEquals(false, lines.getValue(true).run { isLineEllipsized(lineCount - 1) })
    }
}
