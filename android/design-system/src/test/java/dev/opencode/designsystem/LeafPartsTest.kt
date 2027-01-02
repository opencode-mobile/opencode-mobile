package dev.opencode.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSTagSize
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.data.tagFill
import dev.opencode.designsystem.components.data.tagPadX
import dev.opencode.designsystem.components.data.tagPadY
import dev.opencode.designsystem.components.data.tagText
import dev.opencode.designsystem.components.feedback.narrowRunner
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.SegmentWidths
import dev.opencode.designsystem.components.inputs.chipFill
import dev.opencode.designsystem.components.inputs.evenWidths
import dev.opencode.designsystem.components.inputs.plainChipFill
import dev.opencode.designsystem.components.inputs.spokenName
import dev.opencode.designsystem.components.inputs.thumbPlace
import dev.opencode.designsystem.components.lists.DSListGroupScope
import dev.opencode.designsystem.components.lists.wrappedKeyRoom
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertThrows
import org.junit.Test

/** What the small parts of an app that the library follows ask of it, and that the other styles do not. */
class LeafPartsTest {
    private val library = bundledLibrary()

    /** OpenCode with small parts as an app may have them. No shipped style says these. */
    private val openCode =
        openCodeOver(
            """
            {
              "platforms": { "android": {
                "moves": {
                  "pageIndicator": { "mark": { "spring": 162, "damping": 1 } },
                  "progressBar": { "fill": { "ms": 0 } }
                },
                "components": {
                  "tag": { "text": "labelSmall", "textSmall": "labelSmall", "neutralColor": "textMuted", "labelCut": "clip" }
                }
              } },
              "tint": {
                "tag": { "success": 0.14, "warning": 0.14 }
              },
              "between": {
                "tag": { "padX": 10, "padY": 5 },
                "statusLabel": { "dot": 6 },
                "progressBar": { "fill": 250 },
                "pageIndicator": { "dot": 7, "gap": 6, "wide": 18 }
              },
              "moves": {
                "pageIndicator": { "mark": { "ms": 200, "curve": "inOut" } },
                "progressBar": { "fill": { "ms": 250, "curve": "out" } }
              },
              "components": {
                "tag": { "fill": "tint", "text": "caption", "textSmall": "caption", "weight": "bold", "weightSmall": "semibold", "neutralColorSmall": "textSubtle" },
                "progressBar": { "color": "text", "segment": "narrow", "travel": "even" },
                "statusLabel": { "gap": "xs" }
              }
            }
            """,
        )
    private val linear = library.style("linear")
    private val colors = openCode.themes.first().light

    private fun <T> look(
        component: String,
        style: DSStyle = openCode,
        look: DSLook? = null,
        read: @Composable (DSComponentStyle) -> T,
    ): T {
        val results = mutableListOf<T>()
        compose { DSTheme(style, dark = false) { results += read(DSTheme.component(component, look)) } }
        return results.single()
    }

    @Test
    fun `a small tag has its own weight, padding and quiet word, and the usual one keeps its own`() {
        assertEquals(FontWeight.Bold, look("tag") { it.tagText(DSTagSize.medium) }.text.fontWeight)
        assertEquals(FontWeight.SemiBold, look("tag") { it.tagText(DSTagSize.small) }.text.fontWeight)
        assertEquals(10.dp to 5.dp, look("tag") { it.tagPadX(DSTagSize.medium) to it.tagPadY(DSTagSize.medium) })
        assertEquals(6.dp to 1.dp, look("tag") { it.tagPadX(DSTagSize.small) to it.tagPadY(DSTagSize.small) })
        assertEquals(colors.textMuted, look("tag") { it.tagFill(DSTagTone.neutral) }.content)
        assertEquals(colors.textSubtle, look("tag") { it.tagFill(DSTagTone.neutral, DSTagSize.small) }.content)
        assertEquals("Only a neutral one is quiet", colors.onAccentSoft, look("tag") { it.tagFill(DSTagTone.accent) }.content)

        val usual = linear.type
        assertEquals(
            linear.space.sm to linear.space.xxs,
            look("tag", linear) { it.tagPadX(DSTagSize.medium) to it.tagPadY(DSTagSize.medium) },
        )
        assertEquals(
            linear.space.xs to linear.space.none,
            look("tag", linear) { it.tagPadX(DSTagSize.small) to it.tagPadY(DSTagSize.small) },
        )
        assertSame("`auto` leaves a role as it is", usual.label, usual.label.weighted("auto"))
    }

    @Test
    fun `a chip can keep its strength when disabled and have a soft line`() {
        val said = mapOf("fill" to "quiet", "selectedFill" to "surface", "lineColor" to "borderSoft", "disabledLook" to "plain")
        val style = openCode.withSettings(mapOf("chips" to said))
        val rest = look("chips", style) { it.chipFill(false) }
        assertEquals(colors.surfaceQuiet to colors.borderSoft, rest.background to rest.border)
        val chosen = look("chips", style) { it.chipFill(true) }
        assertEquals(listOf(colors.surface, colors.border, colors.text), listOf(chosen.background, chosen.border, chosen.content))
        val off = look("chips", style) { it.plainChipFill() }
        assertEquals(listOf(colors.surface, colors.borderSoft, colors.textMuted), listOf(off.background, off.border, off.content))
    }

    @Test
    fun `a key that keeps its value beside it gives way only to the longest word of the value`() {
        assertEquals("All but the gap and the word", 252, wrappedKeyRoom(row = 300, gap = 8, key = 60, value = 40))
        assertEquals("Its own longest word stays whole", 60, wrappedKeyRoom(row = 300, gap = 8, key = 60, value = 280))
        assertEquals(100, wrappedKeyRoom(row = 100, gap = 8, key = 140, value = 20))
    }

    @Test
    fun `segments that shrink their labels are equally wide whatever the labels need`() {
        fun widths(
            room: Int?,
            fill: Boolean,
        ) = evenWidths(listOf(40, 200, 60), room, fill, side = 8, least = 44)
        assertEquals(SegmentWidths(listOf(100, 100, 100), 8, stacked = false, share = 100f), widths(300, fill = true))
        assertEquals("What is over by rounding goes from the last", listOf(334, 334, 333), widths(1001, fill = true).each)
        assertEquals("The thumb goes by the width before it was rounded", 1001 / 3f, widths(1001, fill = true).share)
        assertEquals("As wide as the widest label asks", listOf(216, 216, 216), widths(null, fill = false).each)
        assertEquals(listOf(216, 216, 216), widths(1000, fill = false).each)
        assertEquals(emptyList<Int>(), evenWidths(emptyList(), 300, true, 8, 44).each)
    }

    @Test
    fun `the thumb goes from one segment to the next and is as long as what it covers`() {
        val lengths = listOf(100, 60, 80)
        assertEquals(0 to 100, thumbPlace(0f, lengths))
        assertEquals(50 to 80, thumbPlace(0.5f, lengths))
        assertEquals(160 to 80, thumbPlace(2f, lengths))
        assertEquals("Fewer segments than before", 160 to 80, thumbPlace(4f, lengths))
    }

    @Test
    fun `a segment says its count and what is new, or its own words`() {
        assertNull("The label is read by itself", DSSegment("All").spokenName(icon = false))
        assertEquals("All", DSSegment("All").spokenName(icon = true))
        assertEquals("All, 3, New", DSSegment("All", count = 3, unseen = true, unseenLabel = "New").spokenName(icon = false))
        assertEquals("All, 0", DSSegment("All", count = 0).spokenName(icon = false))
        assertEquals("Mine", DSSegment("All", count = 3, accessibilityLabel = "Mine").spokenName(icon = false))
    }

    @Test
    fun `a narrow runner is a third of the track or so, and is not lost on a short one`() {
        assertEquals(0.3f, narrowRunner(1000f, 24f))
        assertEquals(0.5f, narrowRunner(48f, 24f))
        assertEquals(1f, narrowRunner(10f, 24f))
        assertEquals(0.3f, narrowRunner(0f, 24f))
    }

    @Test
    fun `two rows of a group cannot be the same one`() {
        val rows = DSListGroupScope()
        rows.row(id = "a") {}
        rows.row {}
        rows.row {}
        assertThrows(IllegalArgumentException::class.java) { rows.row(id = "a") {} }
    }

    @Test
    fun `a dot, a page and a bar have the sizes of the app`() {
        assertEquals(6.dp to openCode.space.xs, look("statusLabel") { it.sizeBetween("dot") to it.space("gap") })
        assertEquals(
            listOf(7.dp, 6.dp, 18.dp),
            look("pageIndicator") { listOf(it.sizeBetween("dot"), it.sizeBetween("gap"), it.sizeBetween("wide")) },
        )
        assertEquals(250.dp, look("progressBar") { it.sizeBetween("fill") })
    }
}
