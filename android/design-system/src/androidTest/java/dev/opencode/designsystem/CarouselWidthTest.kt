package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class CarouselWidthTest {
    @get:Rule
    val rule = createComposeRule()

    private val library = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext)

    /** 280 wide is more than the content of a page 320 wide with a wide margin. */
    @Test
    fun aFixedItemIsNeverWiderThanThePagesContent() {
        var style by mutableStateOf(library.styles.first())
        var asked by mutableStateOf(280.dp)
        rule.setContent {
            DSTheme(style) {
                Box(Modifier.width(320.dp)) {
                    DSScreenScaffold {
                        Box(Modifier.fillMaxWidth().testTag("content"))
                        DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                            val pages =
                                List<@Composable () -> Unit>(3) { { Box(Modifier.fillMaxWidth().height(40.dp).testTag("item$it")) } }
                            DSCarousel(pages, kind = DSCarouselKind.peek, itemWidth = DSCarouselWidth.Fixed(asked))
                        }
                    }
                }
            }
        }
        library.styles.forEach {
            style = it
            listOf(200.dp, 280.dp, 400.dp).forEach { wide ->
                asked = wide
                rule.waitForIdle()
                val content = rule.onNodeWithTag("content").getUnclippedBoundsInRoot()
                val item = rule.onNodeWithTag("item0").getUnclippedBoundsInRoot()
                assertEquals("${it.id} $wide", minOf(wide, content.width).value, item.width.value, 1f)
                assertTrue("${it.id} $wide ends in view", item.right <= content.right + 1.dp)
            }
        }
    }
}
