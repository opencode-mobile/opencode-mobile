package dev.opencode.designsystem

import android.view.accessibility.AccessibilityNodeInfo
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Words that are no control and no heading are plain text in the tree the system gives a screen reader. */
class StaticTextTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun wordsAreNoButtonAndNoHeading() {
        val style = DSLibrary.load(InstrumentationRegistry.getInstrumentation().targetContext).style("opencode")
        rule.setContent {
            DSTheme(style) {
                Column {
                    DSTag("Draft", leadingIcon = DSGlyph.star)
                    DSTag(DSGlyph.check, "On time")
                    DSBadge(kind = DSBadgeKind.count, count = 3, accessibilityLabel = "Three new")
                    DSKeyValueRow("Distance", "Nine miles")
                    DSStatTile("48", "Walks", trend = DSStatTileTrend.up, delta = "12%", deltaAccessibilityLabel = "Up a little")
                    DSStepList(listOf(DSStep("Packed", DSStepState.done), DSStep("Underway", DSStepState.current)), { it.name })
                }
            }
        }
        // The system fills the tree when somebody first asks for it.
        var said = emptyList<AccessibilityNodeInfo>()
        rule.waitUntil(10_000) {
            said = nodesOf(InstrumentationRegistry.getInstrumentation().uiAutomation.rootInActiveWindow).filter { it.words().isNotEmpty() }
            said.any { "Underway" in it.words() }
        }
        for (word in listOf(
            "Draft",
            "On time",
            "Three new",
            "Distance",
            "Nine miles",
            "48",
            "Walks",
            "Up a little",
            "Packed",
            "Underway",
        )) {
            assertTrue("$word in ${said.map { it.words() }}", said.any { word in it.words() })
        }
        for (node in said) {
            val name = "${node.words()}, ${node.className}, ${node.extras.getCharSequence(ROLE)}"
            assertFalse("a button: $name", node.isClickable || node.isCheckable || "Button" in node.className.toString())
            assertFalse("a heading: $name", node.isHeading)
            assertTrue("a role of its own: $name", node.className in PLAIN)
        }
    }

    private fun nodesOf(node: AccessibilityNodeInfo?): List<AccessibilityNodeInfo> =
        if (node == null) emptyList() else listOf(node) + (0 until node.childCount).flatMap { nodesOf(node.getChild(it)) }

    private fun AccessibilityNodeInfo.words(): String = listOfNotNull(text, contentDescription).joinToString()

    private companion object {
        const val ROLE = "AccessibilityNodeInfo.roleDescription"

        /** A tag that is only a glyph is a picture with words. */
        val PLAIN = listOf("android.widget.TextView", "android.view.View", "android.widget.ImageView")
    }
}
