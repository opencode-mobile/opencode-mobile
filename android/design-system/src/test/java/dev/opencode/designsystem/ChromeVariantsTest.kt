package dev.opencode.designsystem

import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSToolbarPlacement
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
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
