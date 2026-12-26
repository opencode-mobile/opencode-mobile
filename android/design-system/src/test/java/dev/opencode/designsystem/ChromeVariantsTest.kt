package dev.opencode.designsystem

import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSToolbarPlacement
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.navigation.isReadable
import dev.opencode.designsystem.components.overlays.DSBottomSheetDetent
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.DSTooltipEdge
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

class ChromeVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `navigation and overlay variant enums match the catalogue`() {
        assertVariant("topBar", "size", DSTopBarSize.entries)
        assertVariant("topBar", "leading", DSTopBarLeading.entries)
        assertVariant("tabBar", "labels", DSTabBarLabels.entries)
        assertVariant("tabs", "width", DSTabsWidth.entries)
        assertVariant("toolbar", "placement", DSToolbarPlacement.entries)
        assertVariant("bottomSheet", "detent", DSBottomSheetDetent.entries)
        assertVariant("dialog", "kind", DSDialogKind.entries)
        assertVariant("menu", "item", DSMenuItemKind.entries)
        assertVariant("tooltip", "edge", DSTooltipEdge.entries)
    }

    @Test
    fun `a collapsed title shows whole or with twelve characters and the ellipsis`() {
        // Every character is 10 wide.
        fun readable(
            title: String,
            room: Int,
        ) = isReadable(title, room) { 10 * it.codePointCount(0, it.length) }
        assertEquals(listOf(false, true), listOf(99, 100).map { readable("Recipients", it) })
        assertEquals(listOf(false, true), listOf(129, 130).map { readable("Neighbourhood walks", it) })
        assertEquals(listOf(false, true), listOf(129, 130).map { readable("🚶".repeat(20), it) })
        assertEquals(true, readable("Thirteen long", 130))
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
