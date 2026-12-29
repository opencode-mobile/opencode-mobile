package dev.opencode.designsystem

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupLayout
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.layout.ContentPlaces
import dev.opencode.designsystem.components.layout.DSBottomFade
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.layout.DSSplitRowAlign
import dev.opencode.designsystem.components.layout.DSSplitRowGap
import dev.opencode.designsystem.components.layout.DSSplitRowGlyphEdge
import dev.opencode.designsystem.components.layout.LocalDSPageFade
import dev.opencode.designsystem.components.layout.PageFade
import dev.opencode.designsystem.components.layout.SplitSpot
import dev.opencode.designsystem.components.layout.hugging
import dev.opencode.designsystem.components.layout.places
import dev.opencode.designsystem.components.layout.splitLines
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.DSSkeletonShape
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.components.primitives.avatarPlaces
import dev.opencode.designsystem.components.primitives.ink
import dev.opencode.designsystem.theme.DSTheme
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

/** Primitives, actions and layout: the names are the catalogue's. */
class BaseVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `a fixed bottom fade is drawn by the scaffold around it`() {
        val fade = PageFade()
        var asked = 0
        compose {
            CompositionLocalProvider(LocalDSPageFade provides fade) {
                DSBottomFade(fixed = true)
                SideEffect { asked = fade.count }
            }
        }
        assertEquals(1, asked)
        assertEquals(0, fade.count)
    }

    @Test
    fun `tabs beside something in a row take the room of their words, and never more than there is`() {
        assertEquals(120, hugging(wants = 120, room = 400))
        assertEquals(400, hugging(wants = 520, room = 400))
    }

    @Test
    fun `the words around a link take the tone they are given`() {
        val inks = mutableListOf<Color>()
        compose {
            DSTheme(bundledLibrary().style("traderepublic"), dark = false) {
                inks += DSTextTone.muted.ink()
                inks += DSTheme.colors.textMuted
            }
        }
        assertEquals(inks.last(), inks.first())
    }

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("avatar", "size", DSAvatarSize.entries)
        assertVariant("avatar", "content", DSAvatarContent.entries)
        assertVariant("image", "fit", DSImageFit.entries)
        assertVariant("image", "ratio", DSImageRatio.entries)
        assertVariant("skeleton", "shape", DSSkeletonShape.entries)
        assertVariant("buttonGroup", "axis", DSButtonGroupAxis.entries)
        assertVariant("buttonGroup", "distribution", DSButtonGroupDistribution.entries)
        assertVariant("buttonGroup", "layout", DSButtonGroupLayout.entries)
        assertVariant("iconButton", "emphasis", DSIconButtonEmphasis.entries)
        assertVariant("iconButton", "size", DSIconButtonSize.entries)
        assertVariant("iconButton", "label", DSIconButtonLabel.entries)
        assertVariant("splitButton", "emphasis", DSSplitButtonEmphasis.entries)
        assertVariant("fab", "size", DSFloatingActionButtonSize.entries)
        assertVariant("fab", "label", DSFloatingActionButtonLabel.entries)
        assertVariant("fab", "width", DSFloatingActionButtonWidth.entries)
        assertVariant("link", "emphasis", DSLinkEmphasis.entries)
        assertVariant("link", "placement", DSLinkPlacement.entries)
        assertVariant("actionTile", "layout", DSActionTileLayout.entries)
        assertVariant("readableColumn", "width", DSReadableColumnWidth.entries)
        assertVariant("grid", "columns", DSGridColumns.entries)
        assertVariant("splitRow", "align", DSSplitRowAlign.entries)
        assertVariant("splitRow", "startGap", DSSplitRowGap.entries)
        assertVariant("splitRow", "endGap", DSSplitRowGap.entries)
        assertVariant("splitRow", "glyphEdge", DSSplitRowGlyphEdge.entries)
    }

    @Test
    fun `a split row stays on one line until the room between its groups is gone`() {
        fun lines(room: Int?) = splitLines(listOf(40, 60), listOf(20, 30), room, startGap = 10, endGap = 5, between = 15)
        // 110 for the start, 55 for the end and 15 between.
        assertEquals(
            listOf(listOf(SplitSpot(0, 0, 40), SplitSpot(1, 50, 60), SplitSpot(2, 145, 20), SplitSpot(3, 170, 30))),
            lines(200),
        )
        assertEquals(listOf(1, 1, 2), listOf(null, 180, 179).map { lines(it).size })
        // The end group is below, still at the row's end.
        assertEquals(listOf(SplitSpot(2, 124, 20), SplitSpot(3, 149, 30)), lines(179)[1])
    }

    @Test
    fun `an item that wrapped to fit counts at its full width`() {
        // The end item wants 90 and wrapped to 50, which would fit beside the start.
        val lines = splitLines(listOf(30), listOf(50), 100, startGap = 0, endGap = 0, between = 10, full = 120)
        assertEquals(listOf(listOf(SplitSpot(0, 0, 30)), listOf(SplitSpot(1, 50, 50))), lines)
    }

    @Test
    fun `a group wider than the row wraps its own items`() {
        val lines = splitLines(listOf(40, 60), listOf(20, 30, 50), 100, startGap = 10, endGap = 5, between = 15)
        assertEquals(listOf(listOf(0), listOf(1), listOf(2, 3), listOf(4)), lines.map { line -> line.map { it.index } })
        assertEquals(listOf(0, 0, 45, 50), lines.map { it.first().x })
    }

    @Test
    fun `a split row with one group needs no room between`() {
        assertEquals(1, splitLines(listOf(100), emptyList(), 100, startGap = 0, endGap = 0, between = 15).size)
        assertEquals(listOf(listOf(SplitSpot(0, 20, 80))), splitLines(emptyList(), listOf(80), 100, startGap = 0, endGap = 0, between = 15))
        assertEquals(0, splitLines(emptyList(), emptyList(), 100, startGap = 0, endGap = 0, between = 15).size)
    }

    @Test
    fun `an avatar group draws four at most and counts the rest`() {
        assertEquals(listOf(0 to 0, 1 to 0, 4 to 0, 3 to 2, 3 to 9, 3 to 99), listOf(0, 1, 4, 5, 12, 200).map { avatarPlaces(it) })
    }

    @Test
    fun `short content stands where the placement says`() {
        fun places(
            placement: DSScreenScaffoldPlacement,
            foot: Int = 0,
        ) = placement.places(room = 500, content = 200, foot = foot, gap = 16)
        assertEquals(ContentPlaces(0, 200, 500), places(DSScreenScaffoldPlacement.top))
        assertEquals(ContentPlaces(0, 216, 500), places(DSScreenScaffoldPlacement.top, foot = 84))
        assertEquals(ContentPlaces(150, 350, 500), places(DSScreenScaffoldPlacement.center))
        assertEquals(ContentPlaces(100, 316, 500), places(DSScreenScaffoldPlacement.center, foot = 84))
        assertEquals(ContentPlaces(0, 416, 500), places(DSScreenScaffoldPlacement.spread, foot = 84))
    }

    @Test
    fun `content taller than the page starts at its top with the foot a gap below`() {
        DSScreenScaffoldPlacement.entries.forEach {
            assertEquals(it.name, ContentPlaces(0, 516, 600), it.places(room = 550, content = 500, foot = 84, gap = 16))
            // Nothing in the foot, nothing between.
            assertEquals(it.name, 600, it.places(room = 550, content = 600, foot = 0, gap = 16).height)
        }
    }

    @Test
    fun `image states match the catalogue`() {
        assertEquals(library.catalog.component("image")?.states, DSImageState.entries.map { it.name })
    }

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        CatalogPending.drawn(
            library.catalog
                .component(component)
                ?.variants
                ?.get(variant),
            "$component.$variant",
        ),
        entries.map { it.name },
    )
}
