package dev.opencode.designsystem

import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSMeterTone
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.data.firstItem
import dev.opencode.designsystem.components.data.litSegments
import dev.opencode.designsystem.components.data.restingPlace
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

class DataVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("card", "emphasis", DSCardEmphasis.entries)
        assertVariant("card", "media", DSCardMedia.entries)
        assertVariant("tag", "tone", DSTagTone.entries)
        assertVariant("badge", "kind", DSBadgeKind.entries)
        assertVariant("badge", "tone", DSBadgeTone.entries)
        assertVariant("statTile", "trend", DSStatTileTrend.entries)
        assertVariant("meter", "kind", DSMeterKind.entries)
        assertVariant("meter", "tone", DSMeterTone.entries)
        assertVariant("codeSnippet", "kind", DSCodeSnippetKind.entries)
    }

    @Test
    fun `a meter lights the nearest whole number of its dashes`() {
        assertEquals(listOf(0, 1, 2, 3, 4), listOf(0f, 0.3f, 0.5f, 0.75f, 1f).map { litSegments(it, 4) })
        assertEquals(5, litSegments(0.62f, 8))
    }

    @Test
    fun `a carousel's kinds are the catalogue's`() = assertVariant("carousel", "kind", DSCarouselKind.entries)

    @Test
    fun `the first item of a carousel is the nearest, and the last one at the end of the row`() {
        // Three items 100 apart in a row that scrolls 150 far.
        assertEquals(listOf(0, 0, 1, 1, 2, 2), listOf(0, 49, 51, 120, 149, 150).map { firstItem(it, most = 150, step = 100, count = 3) })
        assertEquals(0, firstItem(0, most = 0, step = 100, count = 3))
    }

    @Test
    fun `a carousel rests on an item's start or at its end`() {
        fun rest(
            scrolled: Int,
            velocity: Float = 0f,
        ) = restingPlace(scrolled, most = 150, step = 100, count = 3, velocity = velocity)
        assertEquals(listOf(0, 100, 150), listOf(40, 110, 140).map { rest(it) })
        assertEquals(listOf(100, 150), listOf(20, 101).map { rest(it, velocity = 900f) })
        assertEquals(listOf(0, 100), listOf(80, 149).map { rest(it, velocity = -900f) })
    }

    private fun assertVariant(
        component: String,
        variant: String,
        entries: EnumEntries<*>,
    ) = assertEquals(
        "$component.$variant",
        library.catalog
            .component(component)
            ?.variants
            ?.get(variant),
        entries.map { it.name },
    )
}
