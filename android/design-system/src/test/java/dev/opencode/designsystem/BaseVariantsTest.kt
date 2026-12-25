package dev.opencode.designsystem

import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonWidth
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSImageState
import dev.opencode.designsystem.components.primitives.DSSkeletonShape
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

/** Primitives, actions and layout: the names are the catalogue's. */
class BaseVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("avatar", "size", DSAvatarSize.entries)
        assertVariant("avatar", "content", DSAvatarContent.entries)
        assertVariant("image", "fit", DSImageFit.entries)
        assertVariant("image", "ratio", DSImageRatio.entries)
        assertVariant("skeleton", "shape", DSSkeletonShape.entries)
        assertVariant("buttonGroup", "axis", DSButtonGroupAxis.entries)
        assertVariant("buttonGroup", "distribution", DSButtonGroupDistribution.entries)
        assertVariant("splitButton", "emphasis", DSSplitButtonEmphasis.entries)
        assertVariant("fab", "size", DSFloatingActionButtonSize.entries)
        assertVariant("fab", "label", DSFloatingActionButtonLabel.entries)
        assertVariant("fab", "width", DSFloatingActionButtonWidth.entries)
        assertVariant("link", "emphasis", DSLinkEmphasis.entries)
        assertVariant("link", "placement", DSLinkPlacement.entries)
        assertVariant("actionTile", "layout", DSActionTileLayout.entries)
        assertVariant("readableColumn", "width", DSReadableColumnWidth.entries)
        assertVariant("grid", "columns", DSGridColumns.entries)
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
        library.catalog
            .component(component)
            ?.variants
            ?.get(variant),
        entries.map { it.name },
    )
}
