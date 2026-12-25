package dev.opencode.designsystem

import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCardEmphasis
import dev.opencode.designsystem.components.data.DSCardMedia
import dev.opencode.designsystem.components.data.DSCodeSnippetKind
import dev.opencode.designsystem.components.data.DSMeterKind
import dev.opencode.designsystem.components.data.DSMeterTone
import dev.opencode.designsystem.components.data.DSStatTileTrend
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.data.litSegments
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
