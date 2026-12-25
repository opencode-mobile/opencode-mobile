package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSRadioGroupAxis
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlContent
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.designsystem.components.inputs.DSStepper
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.inputs.DSTextAreaGrowth
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputAdornment
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val InputsPages: PageMap =
    mapOf(
        "textInput" to { TextInputSpecimens() },
        "textArea" to { TextAreaSpecimens() },
        "searchField" to { SearchFieldSpecimens() },
        "formField" to { FormFieldSpecimens() },
        "switch" to { SwitchSpecimens() },
        "checkbox" to { CheckboxSpecimens() },
        "radioGroup" to { RadioGroupSpecimens() },
        "segmentedControl" to { SegmentedControlSpecimens() },
        "slider" to { SliderSpecimens() },
        "stepper" to { StepperSpecimens() },
        "select" to { SelectSpecimens() },
        "chips" to { ChipsSpecimens() },
    )

@Composable
private fun WideSpecimen(
    name: String,
    content: @Composable () -> Unit,
) = Specimen(name, Modifier.fillMaxWidth(), content)

@Composable
private fun SampleInput(
    initial: String = "",
    kind: DSTextInputKind = DSTextInputKind.plain,
    adornment: DSTextInputAdornment = DSTextInputAdornment.none,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    error: Boolean = false,
    accessibilityLabel: String? = "List name",
) {
    var value by remember { mutableStateOf(initial) }
    val placeholder =
        when (kind) {
            DSTextInputKind.plain -> "Name this list"
            DSTextInputKind.secure -> "Password"
            DSTextInputKind.number -> "Amount"
            DSTextInputKind.email -> "Email address"
        }
    DSTextInput(
        value = value,
        onValueChange = { value = it },
        placeholder = placeholder,
        kind = kind,
        adornment = adornment,
        enabled = enabled,
        readOnly = readOnly,
        error = error,
        accessibilityLabel = accessibilityLabel,
        clearLabel = "Clear",
    )
}

@Composable
private fun TextInputSpecimens() {
    Section("State") {
        WideSpecimen("empty") { SampleInput() }
        WideSpecimen("filled") { SampleInput("Weekend trip") }
        WideSpecimen("focused") { DSForcedState(DSInteractionState.focused) { SampleInput("Weekend trip") } }
        WideSpecimen("disabled") { SampleInput("Weekend trip", enabled = false) }
        WideSpecimen("error") { SampleInput("hello@example", DSTextInputKind.email, error = true) }
        WideSpecimen("readOnly") { SampleInput("Weekend trip", readOnly = true) }
    }
    Section("Adornment") {
        DSTextInputAdornment.entries.forEach { WideSpecimen(it.name) { SampleInput("Weekend trip", adornment = it) } }
    }
    Section("Kind") {
        val values =
            mapOf(
                DSTextInputKind.secure to "paper-lantern",
                DSTextInputKind.number to "24",
                DSTextInputKind.email to "hello@example.com",
            )
        DSTextInputKind.entries.forEach { kind ->
            WideSpecimen(kind.name) { SampleInput(values[kind] ?: "Weekend trip", kind, DSTextInputAdornment.leadingIcon) }
        }
    }
}

@Composable
private fun SampleArea(
    initial: String = "Pack the small tent, two lamps and the blue rope.",
    growth: DSTextAreaGrowth = DSTextAreaGrowth.fixed,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = "Note",
) {
    var value by remember { mutableStateOf(initial) }
    DSTextArea(
        value = value,
        onValueChange = { value = it },
        placeholder = "Add a note",
        growth = growth,
        limit = 200,
        enabled = enabled,
        error = error,
        accessibilityLabel = accessibilityLabel,
    )
}

@Composable
private fun TextAreaSpecimens() {
    val long = "Pack the small tent, two lamps and the blue rope.\nCheck the weather the night before.\nLeave by eight and stop for bread."
    Section("State") {
        WideSpecimen("empty") { SampleArea("") }
        WideSpecimen("filled") { SampleArea() }
        WideSpecimen("focused") { DSForcedState(DSInteractionState.focused) { SampleArea() } }
        WideSpecimen("disabled") { SampleArea(enabled = false) }
        WideSpecimen("error") { SampleArea(error = true) }
    }
    Section("Growth") {
        DSTextAreaGrowth.entries.forEach { growth -> WideSpecimen(growth.name) { SampleArea(long, growth) } }
    }
}

@Composable
private fun SampleSearch(
    initial: String = "",
    enabled: Boolean = true,
) {
    var value by remember { mutableStateOf(initial) }
    DSSearchField(value, { value = it }, "Clear", placeholder = "Search places", enabled = enabled)
}

@Composable
private fun SearchFieldSpecimens() {
    Section("State") {
        WideSpecimen("empty") { SampleSearch() }
        WideSpecimen("filled") { SampleSearch("harbour") }
        WideSpecimen("focused") { DSForcedState(DSInteractionState.focused) { SampleSearch("harbour") } }
        WideSpecimen("disabled") { SampleSearch("harbour", enabled = false) }
    }
    SettingSection("searchField", "field") {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
            SampleSearch()
            SampleSearch("harbour")
        }
    }
}

@Composable
private fun FormFieldSpecimens() {
    val helper = "We only write when a trip changes."
    val email: @Composable (String) -> Unit = { SampleInput(it, DSTextInputKind.email, accessibilityLabel = null) }
    Section("State") {
        WideSpecimen("enabled") { DSFormField("Email", helper = helper) { email("hello@example.com") } }
        WideSpecimen("error") {
            DSFormField("Email", helper = helper, error = "Enter a full address, like name@example.com.") { email("hello@example") }
        }
        WideSpecimen("disabled") { DSFormField("Email", helper = helper, enabled = false) { email("hello@example.com") } }
    }
    Section("Requirement") {
        DSFormFieldRequirement.entries.forEach { requirement ->
            WideSpecimen(requirement.name) {
                DSFormField(
                    "Email",
                    requirement = requirement,
                    requirementLabel = requirement.name.replaceFirstChar(Char::uppercase),
                ) { email("") }
            }
        }
    }
    Section("Other inputs") {
        DSFormField(
            label = "Note",
            requirement = DSFormFieldRequirement.optional,
            requirementLabel = "Optional",
            helper = "Shown to everyone on the trip.",
        ) {
            SampleArea(accessibilityLabel = null)
        }
        DSFormField("Room", helper = "You can change it later.") { SampleSelect(accessibilityLabel = null) }
    }
}

@Composable
private fun SampleSwitch(
    initial: Boolean,
    enabled: Boolean = true,
) {
    var on by remember { mutableStateOf(initial) }
    DSSwitch(on, { on = it }, "Notifications", enabled = enabled)
}

@Composable
private fun SwitchSpecimens() {
    listOf("off" to false, "on" to true).forEach { (name, on) ->
        Section(name) {
            SpecimenRow {
                DSInteractionState.entries.forEach { state ->
                    Specimen(state.name) { DSForcedState(state) { SampleSwitch(on) } }
                }
                Specimen("disabled") { SampleSwitch(on, enabled = false) }
            }
        }
    }
    SettingSection("switch", "thumbColor") {
        SpecimenRow {
            SampleSwitch(false)
            SampleSwitch(true)
        }
    }
}

@Composable
private fun SampleCheckbox(
    label: String?,
    initial: Boolean,
    enabled: Boolean = true,
) {
    var checked by remember { mutableStateOf(initial) }
    DSCheckbox(checked, { checked = it }, label = label, enabled = enabled, accessibilityLabel = "Send me the plan")
}

@Composable
private fun CheckboxSpecimens() {
    listOf("unchecked" to false, "checked" to true).forEach { (name, checked) ->
        Section(name) {
            SpecimenRow {
                DSInteractionState.entries.forEach { state ->
                    Specimen(state.name) { DSForcedState(state) { SampleCheckbox("Lamps", checked) } }
                }
                Specimen("disabled") { SampleCheckbox("Lamps", checked, enabled = false) }
            }
        }
    }
    Section("indeterminate") {
        SpecimenRow {
            Specimen("enabled") {
                var partly by remember { mutableStateOf(true) }
                var checked by remember { mutableStateOf(false) }
                DSCheckbox(
                    checked = checked,
                    onChange = {
                        partly = false
                        checked = it
                    },
                    label = "Food",
                    indeterminate = partly,
                )
            }
            Specimen("disabled") { DSCheckbox(false, {}, label = "Food", indeterminate = true, enabled = false) }
        }
    }
    Section("Label") {
        SampleCheckbox("Send me the plan the evening before, with the route, the weather and what to bring", true)
        Specimen("no label") { SampleCheckbox(null, true) }
    }
}

@Composable
private fun SampleRadios(
    initial: Int?,
    axis: DSRadioGroupAxis = DSRadioGroupAxis.stack,
    enabled: Boolean = true,
) {
    var selected by remember { mutableStateOf(initial) }
    DSRadioGroup(
        options = listOf("Train", "Ferry", "Bicycle"),
        selected = selected,
        onSelect = { selected = it },
        axis = axis,
        enabled = enabled,
        accessibilityLabel = "Travel by",
    )
}

@Composable
private fun RadioGroupSpecimens() {
    Section("Axis") {
        DSRadioGroupAxis.entries.forEach { axis -> Specimen(axis.name) { SampleRadios(0, axis) } }
    }
    Section("State", "The state belongs to the first option.") {
        SpecimenRow {
            Specimen("unselected") { SampleRadios(null) }
            Specimen("selected") { SampleRadios(0) }
            Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { SampleRadios(0) } }
            Specimen("focused") { DSForcedState(DSInteractionState.focused) { SampleRadios(0) } }
            Specimen("disabled") { SampleRadios(0, enabled = false) }
        }
    }
}

private val Segments =
    listOf(DSSegment("Day", DSGlyph.sun), DSSegment("Week", DSGlyph.list), DSSegment("Month", DSGlyph.calendar))

@Composable
private fun SampleSegments(
    initial: Int = 0,
    width: DSSegmentedControlWidth = DSSegmentedControlWidth.hug,
    content: DSSegmentedControlContent = DSSegmentedControlContent.label,
    enabled: Boolean = true,
) {
    var selected by remember { mutableIntStateOf(initial) }
    DSSegmentedControl(
        segments = Segments,
        selected = selected,
        onSelect = { selected = it },
        width = width,
        content = content,
        enabled = enabled,
        accessibilityLabel = "Range",
    )
}

@Composable
private fun SegmentedControlSpecimens() {
    Section("Width") {
        DSSegmentedControlWidth.entries.forEach { width -> WideSpecimen(width.name) { SampleSegments(width = width) } }
    }
    Section("Content") {
        SpecimenRow {
            DSSegmentedControlContent.entries.forEach { content -> Specimen(content.name) { SampleSegments(content = content) } }
        }
    }
    Section("State", "Pressed and focused hold the second segment.") {
        Specimen("selected") { SampleSegments(initial = 1) }
        Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { SampleSegments() } }
        Specimen("focused") { DSForcedState(DSInteractionState.focused) { SampleSegments() } }
        Specimen("disabled") { SampleSegments(enabled = false) }
    }
}

@Composable
private fun SampleSlider(
    kind: DSSliderKind,
    enabled: Boolean = true,
) {
    var value by remember { mutableFloatStateOf(if (kind == DSSliderKind.stepped) 50f else 60f) }
    DSSlider(value, { value = it }, "Volume", range = 0f..100f, kind = kind, enabled = enabled)
}

@Composable
private fun SliderSpecimens() {
    DSSliderKind.entries.forEach { kind ->
        Section(kind.name) {
            WideSpecimen("enabled") { SampleSlider(kind) }
            WideSpecimen("dragging") { DSForcedState(DSInteractionState.pressed) { SampleSlider(kind) } }
            WideSpecimen("focused") { DSForcedState(DSInteractionState.focused) { SampleSlider(kind) } }
            WideSpecimen("disabled") { SampleSlider(kind, enabled = false) }
        }
    }
    listOf("round", "square", "bar").forEach { thumb ->
        SettingSection("slider", "thumbSize", hint = "With a $thumb thumb.", with = mapOf("thumb" to thumb)) {
            SampleSlider(DSSliderKind.continuous)
        }
    }
    SettingSection("slider", "trackColor") { SampleSlider(DSSliderKind.continuous) }
}

@Composable
private fun SampleStepper(
    initial: Int,
    enabled: Boolean = true,
) {
    var value by remember { mutableIntStateOf(initial) }
    DSStepper(value, { value = it }, 1..9, "Guests", "Fewer", "More", enabled = enabled)
}

@Composable
private fun StepperSpecimens() {
    Section("State") {
        SpecimenRow {
            Specimen("enabled") { SampleStepper(2) }
            Specimen("atMinimum") { SampleStepper(1) }
            Specimen("atMaximum") { SampleStepper(9) }
            Specimen("disabled") { SampleStepper(2, enabled = false) }
        }
    }
}

private val Rooms = listOf("Kitchen", "Balcony", "Studio")

@Composable
private fun SampleSelect(
    initial: String? = null,
    shape: DSSelectShape = DSSelectShape.field,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = "Room",
) {
    var value by remember { mutableStateOf(initial) }
    DSSelect(
        options = Rooms,
        value = value,
        onValueChange = { value = it },
        placeholder = "Choose a room",
        shape = shape,
        enabled = enabled,
        error = error,
        accessibilityLabel = accessibilityLabel,
    )
}

@Composable
private fun SelectSpecimens() {
    DSSelectShape.entries.forEach { shape ->
        Section(shape.name) {
            WideSpecimen("empty") { SampleSelect(shape = shape) }
            WideSpecimen("filled") { SampleSelect("Balcony", shape) }
            WideSpecimen("open") { DSInlineOverlays { SampleSelect("Balcony", shape) } }
            WideSpecimen("disabled") { SampleSelect("Balcony", shape, enabled = false) }
            WideSpecimen("error") { SampleSelect(shape = shape, error = true) }
        }
    }
}

private val Filters =
    listOf(DSChip("Quiet", DSGlyph.moon), DSChip("Near water"), DSChip("Garden", DSGlyph.sun), DSChip("Workshop"), DSChip("Late"))

@Composable
private fun SampleChips(
    initial: Set<Int> = setOf(1),
    selection: DSChipsSelection = DSChipsSelection.single,
    layout: DSChipsLayout = DSChipsLayout.scroll,
    enabled: Boolean = true,
) {
    var selected by remember { mutableStateOf(initial) }
    DSChips(
        items = Filters,
        selected = selected,
        onSelectedChange = { selected = it },
        selection = selection,
        layout = layout,
        enabled = enabled,
        accessibilityLabel = "Filters",
    )
}

@Composable
private fun ChipsSpecimens() {
    Section("Selection") {
        DSChipsSelection.entries.forEach { selection ->
            val selected = if (selection == DSChipsSelection.multiple) setOf(1, 2) else setOf(1)
            WideSpecimen(selection.name) { SampleChips(selected, selection) }
        }
    }
    Section("Layout") {
        DSChipsLayout.entries.forEach { layout -> WideSpecimen(layout.name) { SampleChips(layout = layout) } }
    }
    Section("State", "The state belongs to the first chip.") {
        WideSpecimen("selected") { SampleChips(setOf(0)) }
        WideSpecimen("pressed") { DSForcedState(DSInteractionState.pressed) { SampleChips() } }
        WideSpecimen("focused") { DSForcedState(DSInteractionState.focused) { SampleChips() } }
        WideSpecimen("disabled") { SampleChips(enabled = false) }
    }
    SettingSection("chips", "fill") { SampleChips() }
    SettingSection("chips", "selectedFill") { SampleChips() }
}
