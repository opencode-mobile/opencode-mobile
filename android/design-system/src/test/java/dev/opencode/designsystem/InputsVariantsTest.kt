package dev.opencode.designsystem

import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSRadioGroupAxis
import dev.opencode.designsystem.components.inputs.DSSearchFieldIcon
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.inputs.DSSegmentedControlContent
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.designsystem.components.inputs.DSTextAreaGrowth
import dev.opencode.designsystem.components.inputs.DSTextInputAdornment
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import org.junit.Assert.assertEquals
import org.junit.Test
import kotlin.enums.EnumEntries

class InputsVariantsTest {
    private val library = bundledLibrary()

    @Test
    fun `variant enums match the catalogue`() {
        assertVariant("textInput", "kind", DSTextInputKind.entries)
        assertVariant("searchField", "tone", DSSearchFieldTone.entries)
        assertVariant("searchField", "icon", DSSearchFieldIcon.entries)
        assertVariant("textInput", "adornment", DSTextInputAdornment.entries)
        assertVariant("textArea", "growth", DSTextAreaGrowth.entries)
        assertVariant("formField", "requirement", DSFormFieldRequirement.entries)
        assertVariant("radioGroup", "axis", DSRadioGroupAxis.entries)
        assertVariant("segmentedControl", "width", DSSegmentedControlWidth.entries)
        assertVariant("segmentedControl", "content", DSSegmentedControlContent.entries)
        assertVariant("slider", "kind", DSSliderKind.entries)
        assertVariant("select", "shape", DSSelectShape.entries)
        assertVariant("chips", "selection", DSChipsSelection.entries)
        assertVariant("chips", "layout", DSChipsLayout.entries)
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
