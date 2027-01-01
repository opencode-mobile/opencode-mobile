package dev.opencode.mobile.ui.components

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertHeightIsEqualTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** A disabled row is weaker as a whole: nothing in it fades twice, and nothing stays at full strength. */
class OpenCodeDisabledRowTest {
    @get:Rule val composeTestRule = createAndroidComposeRule<ComponentActivity>()

    private val starts =
        mapOf(
            "icon" to StartDecorator.Icon(OpenCodeIcons.Folder, null),
            "circle" to StartDecorator.IconCircle(OpenCodeIcons.Folder, null),
            "letter" to StartDecorator.Letter('A', LetterAccent.Violet),
        )

    @Test
    fun whatLeadsADisabledRowFadesOnce() = compareStarts(withSwitch = false)

    @Test
    fun whatLeadsADisabledSwitchRowFadesOnce() = compareStarts(withSwitch = true)

    @Test
    fun aRowOfOneLineIs52High() {
        composeTestRule.setContent {
            OpenCodeTheme(darkTheme = false) { Box(Modifier.testTag("row")) { OpenCodeListItem(title = "Title", onClick = {}) } }
        }
        composeTestRule.onNodeWithTag("row").assertHeightIsEqualTo(52.dp)
    }

    private fun compareStarts(withSwitch: Boolean) {
        val toggle = OpenCodeListItemAccessory.Toggle(checked = true, onCheckedChange = {})
        composeTestRule.setContent {
            OpenCodeTheme(darkTheme = false) {
                Column {
                    starts.forEach { (name, start) ->
                        listOf(true, false).forEach { enabled ->
                            Box(Modifier.fillMaxWidth().background(Color.White).testTag("$name $enabled")) {
                                OpenCodeListItem(
                                    title = "Title",
                                    startDecorator = start,
                                    enabled = enabled,
                                    accessory = toggle.takeIf { withSwitch },
                                    onClick = if (withSwitch) null else ({}),
                                )
                            }
                        }
                    }
                }
            }
        }
        starts.keys.forEach { name ->
            val full = darkestAtStart("$name true")
            val faded = darkestAtStart("$name false")
            assertEquals("$name, from $full", WHITE - (WHITE - full) * DISABLED, faded.toFloat(), 4f)
        }
    }

    /** The darkest green in the first 52 dp of a row, where nothing but what leads it is. */
    private fun darkestAtStart(tag: String): Int {
        val image = composeTestRule.onNodeWithTag(tag).captureToImage().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        val width = with(composeTestRule.density) { 52.dp.roundToPx() }
        return (0 until width).minOf { x -> (0 until image.height).minOf { y -> android.graphics.Color.green(image.getPixel(x, y)) } }
    }

    private companion object {
        const val WHITE = 255f
        const val DISABLED = 0.4f
    }
}
