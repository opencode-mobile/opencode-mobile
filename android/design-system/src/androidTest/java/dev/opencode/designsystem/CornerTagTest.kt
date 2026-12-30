package dev.opencode.designsystem

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.height
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSMediaTile
import dev.opencode.designsystem.components.data.DSMediaTileShape
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** At large text a Tag on a picture grows only while it is no taller than half of the picture, so that it does not cover it. */
class CornerTagTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun aTagTakesNoMoreThanHalfOfALowPicture() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("bolt")
        var scale by mutableStateOf(1f)
        rule.setContent {
            val density = LocalDensity.current.density
            CompositionLocalProvider(LocalDensity provides Density(density, scale)) {
                DSTheme(style) {
                    Box(Modifier.width(96.dp)) {
                        DSMediaTile(
                            source = BitmapPainter(ImageBitmap(96, 48)),
                            onClick = {},
                            title = "Balloon",
                            shape = DSMediaTileShape.wide,
                            badge = { DSTag("New", Modifier.testTag("tag"), tone = DSTagTone.accent) },
                        )
                    }
                }
            }
        }

        fun tall(at: Float): Float {
            scale = at
            rule.waitForIdle()
            return rule
                .onNodeWithTag("tag", useUnmergedTree = true)
                .getUnclippedBoundsInRoot()
                .height.value
        }
        val usual = tall(1f)
        // A wide picture is half as tall as it is wide.
        val large = tall(2f)
        assertTrue("$usual at 100%, $large at 200%", large <= maxOf(24f, usual) + 0.5f)
    }
}
