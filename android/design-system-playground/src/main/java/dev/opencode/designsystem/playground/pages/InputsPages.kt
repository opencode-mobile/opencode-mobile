package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChipLetter
import dev.opencode.designsystem.components.inputs.DSChipRole
import dev.opencode.designsystem.components.inputs.DSChipTrailing
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.inputs.DSChipsSize
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSRadioGroupAxis
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSearchFieldIcon
import dev.opencode.designsystem.components.inputs.DSSearchFieldTone
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlContent
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSelectShape
import dev.opencode.designsystem.components.inputs.DSSingleChip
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
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private val wide: (SpecimenProps) -> Boolean = { true }

val InputsPages: PageMap =
    mapOf(
        "textInput" to
            ComponentSample(wide, extra = { TextInputTrailing() }, settings = { TextInputSettings() }) {
                val kind = it.variant<DSTextInputKind>("kind")
                val adornment = it.variant<DSTextInputAdornment>("adornment")
                SampleInput(
                    // An empty field has nothing to clear, so that one is filled.
                    initial = if (it.state == "empty" && adornment != DSTextInputAdornment.clear) "" else inputValue(kind),
                    kind = kind,
                    adornment = adornment,
                    enabled = it.enabled,
                    readOnly = it.state == "readOnly",
                    error = it.state == "error",
                )
            },
        "textArea" to
            ComponentSample(wide, extra = { LongTextArea() }) {
                SampleArea(if (it.state == "empty") "" else NOTE, it.variant("growth"), it.enabled, it.state == "error")
            },
        "searchField" to
            ComponentSample(wide, extra = {
                NoSearchIcon()
                SearchFieldTrailing()
            }, settings = {
                SearchFieldSettings()
                SearchFieldRule()
            }) {
                SampleSearch(if (it.state == "empty") "" else "harbour", it.enabled, it.variant("tone"), it.variant("icon"))
            },
        "formField" to
            ComponentSample(wide, extra = { OtherInputs() }) {
                SampleFormField(it.variant("requirement"), it.state == "error", it.enabled)
            },
        "switch" to
            ComponentSample(extra = { OnSwitches() }, settings = { SwitchSettings() }) { SampleSwitch(it.state == "on", it.enabled) },
        "checkbox" to
            ComponentSample(extra = { CheckedCheckboxes() }) {
                SampleCheckbox(it.state == "checked", it.enabled, it.state == "indeterminate")
            },
        "radioGroup" to
            ComponentSample { SampleRadios(if (it.state == "unselected") null else 0, it.variant("axis"), it.enabled) },
        "segmentedControl" to
            ComponentSample({ it["width"] == "fill" }, extra = { CountedSegments() }, settings = { SegmentSettings() }) {
                SampleSegments(if (it.state == "selected") 1 else 0, it.variant("width"), it.variant("content"), it.enabled)
            },
        "slider" to
            ComponentSample(wide, extra = {
                SmallThumbs()
                Block("stepLabels and defaultStep") { SizeSlider() }
            }, settings = { SliderSettings() }) {
                val slider = @Composable { SampleSlider(it.variant("kind"), it.enabled) }
                if (it.state == "dragging") DSForcedState(DSInteractionState.pressed, slider) else slider()
            },
        "stepper" to
            ComponentSample {
                SampleStepper(
                    when (it.state) {
                        "atMinimum" -> 1
                        "atMaximum" -> 9
                        else -> 2
                    },
                    it.enabled,
                )
            },
        "select" to
            ComponentSample({ it["shape"] != "chip" }, extra = { LedSelects() }, settings = {
                SettingSection("select", "indicatorColor") { SampleSelect("Balcony") }
            }) {
                val select =
                    @Composable {
                        SampleSelect(if (it.state == "empty") null else "Balcony", it.variant("shape"), it.enabled, it.state == "error")
                    }
                if (it.state == "open") DSInlineOverlays { select() } else select()
            },
        "chips" to
            ComponentSample(wide, extra = {
                LedChips()
                DottedChips()
                MiniChips()
                MenuChips()
            }, settings = { ChipsSettings() }) {
                val selection = it.variant<DSChipsSelection>("selection")
                val others = if (selection == DSChipsSelection.multiple) setOf(1, 2) else setOf(1)
                SampleChips(
                    initial = if (it.state == "selected") setOf(0) else others,
                    selection = selection,
                    layout = it.variant("layout"),
                    enabled = it.enabled,
                    size = it.variant("size"),
                )
            },
    )

private fun inputValue(kind: DSTextInputKind): String =
    when (kind) {
        DSTextInputKind.plain -> "Weekend trip"
        DSTextInputKind.secure -> "paper-lantern"
        DSTextInputKind.number -> "24"
        DSTextInputKind.email -> "hello@example.com"
        DSTextInputKind.url -> "https://example.com/plan"
        DSTextInputKind.username -> "opencode"
        DSTextInputKind.filter -> "trip"
    }

private const val NOTE = "Pack the small tent, two lamps and the blue rope."

@Composable
private fun LongTextArea() =
    Block("growth: auto, long text") {
        WideSpecimen("grows with the content") {
            SampleArea("$NOTE\nCheck the weather the night before.\nLeave by eight and stop for bread on the way.", DSTextAreaGrowth.auto)
        }
    }

@Composable
private fun NoSearchIcon() =
    Block("icon: none") {
        WideSpecimen("empty") { SampleSearch(icon = DSSearchFieldIcon.none) }
        WideSpecimen("quiet, with a value") { SampleSearch("harbour", tone = DSSearchFieldTone.quiet, icon = DSSearchFieldIcon.none) }
    }

@Composable
private fun SearchFieldSettings() {
    SettingSection("searchField", "field") {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
            SampleSearch()
            SampleSearch("harbour")
        }
    }
    SettingSection("searchField", "align") { SampleSearch() }
    SettingSection("searchField", "clear") {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
            SampleSearch("harbour")
            SampleSearch("harbour", tone = DSSearchFieldTone.quiet)
        }
    }
    SettingSection("searchField", "quietHeight", values = listOf("controlSm", "controlMd", "controlLg")) {
        SampleSearch("harbour", tone = DSSearchFieldTone.quiet)
    }
}

@Composable
private fun SampleFormField(
    requirement: DSFormFieldRequirement,
    error: Boolean,
    enabled: Boolean,
) = DSFormField(
    label = "Email",
    requirement = requirement,
    requirementLabel = requirement.name.replaceFirstChar(Char::uppercase),
    helper = "We only write when a trip changes.",
    error = if (error) "Enter a full address, like name@example.com." else null,
    enabled = enabled,
) { SampleInput(if (error) "hello@example" else "hello@example.com", DSTextInputKind.email, accessibilityLabel = null) }

@Composable
private fun OtherInputs() =
    Block("other inputs") {
        WideSpecimen("textArea") {
            DSFormField(
                label = "Note",
                requirement = DSFormFieldRequirement.optional,
                requirementLabel = "Optional",
                helper = "Shown to everyone on the trip.",
            ) { SampleArea(accessibilityLabel = null) }
        }
        WideSpecimen("select") {
            DSFormField("Room", helper = "You can change it later.") { SampleSelect("Balcony", accessibilityLabel = null) }
        }
    }

@Composable
private fun OnSwitches() =
    Block("on") {
        SpecimenRow {
            Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { SampleSwitch(true) } }
            Specimen("focused") { DSForcedState(DSInteractionState.focused) { SampleSwitch(true) } }
            Specimen("disabled") { SampleSwitch(true, enabled = false) }
        }
    }

@Composable
private fun SwitchSettings() =
    SettingSection("switch", "thumbColor") {
        SpecimenRow {
            SampleSwitch(false)
            SampleSwitch(true)
        }
    }

@Composable
private fun SampleCheckbox(
    initial: Boolean,
    enabled: Boolean = true,
    indeterminate: Boolean = false,
) {
    var checked by rememberSaveable { mutableStateOf(initial) }
    var partly by rememberSaveable { mutableStateOf(indeterminate) }
    DSCheckbox(
        checked = checked,
        onChange = {
            partly = false
            checked = it
        },
        label = "Send me the plan",
        indeterminate = partly,
        enabled = enabled,
    )
}

@Composable
private fun CheckedCheckboxes() =
    Block("checked") {
        SpecimenRow {
            Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { SampleCheckbox(true) } }
            Specimen("focused") { DSForcedState(DSInteractionState.focused) { SampleCheckbox(true) } }
            Specimen("disabled") { SampleCheckbox(true, enabled = false) }
        }
    }

@Composable
private fun SmallThumbs() =
    Block("thumbSize: small, every thumb") {
        listOf("round", "square", "bar").forEach { thumb ->
            WideSpecimen(thumb) {
                val style = DSTheme.style
                val changed =
                    remember(style, thumb) { style.withSettings(mapOf("slider" to mapOf("thumbSize" to "small", "thumb" to thumb))) }
                DSTheme(changed, DSTheme.colorTheme.id, DSTheme.isDark) { SampleSlider(DSSliderKind.stepped) }
            }
        }
    }

@Composable
private fun SliderSettings() {
    SettingSection("slider", "thumbSize") { SampleSlider(DSSliderKind.continuous) }
    SettingSection("slider", "trackColor") { SampleSlider(DSSliderKind.continuous) }
    SettingSection("slider", "color", values = listOf("accent", "primary", "text")) { SampleSlider(DSSliderKind.continuous) }
    SettingSection("slider", "trackEnds", values = listOf("edge", "thumb")) { SizeSlider() }
    SettingSection("slider", "thumbFill", values = listOf("color", "bg", "surface")) { SizeSlider() }
    SettingSection("slider", "tick", values = listOf("line", "dot")) { SizeSlider() }
    SettingSection("slider", "tickPassed", values = listOf("plain", "color"), with = mapOf("tick" to "dot")) { SizeSlider() }
    SettingSection("slider", "defaultMark", values = listOf("large", "faint"), with = mapOf("tick" to "dot")) { SizeSlider() }
    val faint = mapOf("tick" to "dot", "defaultMark" to "faint")
    SettingSection("slider", "defaultMarkColor", values = listOf("glyphFaint", "textFaint"), with = faint) { SizeSlider() }
    SettingSection("slider", "thumbShadow", values = listOf("auto", "system"), with = mapOf("thumbFill" to "surface")) { SizeSlider() }
    SettingSection("slider", "disabledLook", values = listOf("fade", "plain")) { SampleSlider(DSSliderKind.continuous, enabled = false) }
}

@Composable
private fun CountedSegments() =
    Block("count and unseen") {
        SampleSegments(
            listOf(DSSegment("All"), DSSegment("Open", count = 12), DSSegment("New", count = 3, unseen = true, unseenLabel = "unseen")),
        )
    }

@Composable
private fun SegmentSettings() {
    SettingSection("segmentedControl", "overflow") {
        SampleSegments(listOf(DSSegment("Everything"), DSSegment("Permissions"), DSSegment("Notifications"), DSSegment("Off")))
    }
    SettingSection("segmentedControl", "thumbMotion") { SampleSegments(listOf(DSSegment("Day"), DSSegment("Week"), DSSegment("Month"))) }
    SettingSection("segmentedControl", "countColor") { SampleSegments(listOf(DSSegment("All", count = 12), DSSegment("Open", count = 3))) }
}

@Composable
private fun SampleSegments(segments: List<DSSegment>) {
    var chosen by remember { mutableIntStateOf(0) }
    DSSegmentedControl(segments, chosen, { chosen = it }, width = DSSegmentedControlWidth.fill)
}

@Composable
private fun ChipsSettings() {
    SettingSection("chips", "fill") { SampleChips() }
    SettingSection("chips", "selectedFill") { SampleChips() }
    SettingSection("chips", "selectedStroke", with = mapOf("selectedFill" to "outline")) { SampleChips() }
    SettingSection("chips", "glyphSize") { SampleChips() }
    SettingSection("chips", "glyphGap", values = listOf("xs", "sm", "md")) { SampleChips() }
    SettingSection("chips", "padY", values = listOf("xxs", "xs", "sm")) { SampleChips() }
    SettingSection("chips", "lineColor", with = mapOf("fill" to "surface")) { SampleChips() }
    SettingSection("chips", "disabledLook") { DSChips(listOf(DSChip("Food"), DSChip("Trains")), enabled = false) }
    SettingSection("chips", "overflow") {
        DSChips(listOf(DSChip("A label that is much too long for the one line that it is given on a phone")), layout = DSChipsLayout.wrap)
    }
    SettingSection("chips", "leadingGap", values = listOf("xs", "md", "xl")) { SampleChips(leading = { SamplePerson() }) }
}

@Composable
private fun MenuChips() =
    Block("trailing: menu, leadingLetter, role: switch") {
        var open by rememberSaveable { mutableStateOf(false) }
        var archived by rememberSaveable { mutableStateOf(true) }
        val letter = DSChipLetter("H", fill = DSTheme.colors.accentSoft, color = DSTheme.colors.onAccentSoft)
        val places =
            DSChip(
                label = "Harbour",
                leadingLetter = letter,
                trailing = DSChipTrailing.menu,
                menuOpen = open,
                accessibilityLabel = "Place, Harbour",
            )
        DSSingleChip(places, { open = !open }, selected = true, selection = DSChipsSelection.none)
        DSSingleChip(
            item = DSChip("Include the archive", leadingIcon = DSGlyph.archive, role = DSChipRole.switch),
            onPress = { archived = !archived },
            selected = archived,
            selection = DSChipsSelection.multiple,
        )
    }

@Composable
private fun DottedChips() =
    Block("leadingDot") {
        val chips = sampleDots.zip(listOf("Coast", "Harbour", "River")).map { (dot, label) -> DSChip(label, leadingDot = dot) }
        DSChips(chips, selected = setOf(1), accessibilityLabel = "Colours")
    }

@Composable
private fun LedChips() =
    Block("leading") {
        DSChipsLayout.entries.forEach { layout -> WideSpecimen(layout.name) { SampleChips(layout = layout, leading = { SamplePerson() }) } }
    }

@Composable
private fun SamplePerson() = DSAvatar("RO", content = DSAvatarContent.image, source = DSSamplePicture.all[4], accessibilityLabel = "Robin")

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
    var value by rememberSaveable { mutableStateOf(initial) }
    val placeholder =
        when (kind) {
            DSTextInputKind.plain -> "Name this list"
            DSTextInputKind.secure -> "Password"
            DSTextInputKind.number -> "Amount"
            DSTextInputKind.email -> "Email address"
            DSTextInputKind.url -> "Address"
            DSTextInputKind.username -> "Username"
            DSTextInputKind.filter -> "Filter"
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
private fun SampleArea(
    initial: String = "Pack the small tent, two lamps and the blue rope.",
    growth: DSTextAreaGrowth = DSTextAreaGrowth.fixed,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = "Note",
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    DSTextArea(
        value = value,
        onValueChange = { value = it },
        placeholder = "Add a note",
        growth = growth,
        limit = if (growth == DSTextAreaGrowth.auto) 200 else 120,
        enabled = enabled,
        error = error,
        accessibilityLabel = accessibilityLabel,
    )
}

@Composable
private fun SampleSearch(
    initial: String = "",
    enabled: Boolean = true,
    tone: DSSearchFieldTone = DSSearchFieldTone.default,
    icon: DSSearchFieldIcon = DSSearchFieldIcon.search,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    DSSearchField(value, { value = it }, "Clear", placeholder = "Search places", enabled = enabled, tone = tone, icon = icon)
}

@Composable
private fun SampleSwitch(
    initial: Boolean,
    enabled: Boolean = true,
) {
    var on by rememberSaveable { mutableStateOf(initial) }
    DSSwitch(on, { on = it }, "Notifications", enabled = enabled)
}

@Composable
private fun SampleRadios(
    initial: Int?,
    axis: DSRadioGroupAxis = DSRadioGroupAxis.stack,
    enabled: Boolean = true,
) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    DSRadioGroup(
        options = listOf("Train", "Ferry", "Bicycle"),
        selected = selected,
        onSelect = { selected = it },
        axis = axis,
        enabled = enabled,
        accessibilityLabel = "Travel by",
    )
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
    var selected by rememberSaveable { mutableIntStateOf(initial) }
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
private fun SampleSlider(
    kind: DSSliderKind,
    enabled: Boolean = true,
) {
    var value by rememberSaveable { mutableFloatStateOf(if (kind == DSSliderKind.stepped) 50f else 60f) }
    DSSlider(value, { value = it }, "Volume", range = 0f..100f, kind = kind, enabled = enabled)
}

/** Its steps have names, which only a screen reader says, and the middle one is marked. */
@Composable
private fun SizeSlider() {
    val sizes = listOf("Very small", "Small", "Usual", "Large", "Very large")
    var step by rememberSaveable { mutableFloatStateOf(3f) }
    DSSlider(
        value = step,
        onValueChange = { step = it },
        accessibilityLabel = "Text size",
        range = 0f..4f,
        kind = DSSliderKind.stepped,
        steps = sizes.size,
        stepLabels = sizes,
        defaultStep = 2,
    )
}

@Composable
private fun SampleStepper(
    initial: Int,
    enabled: Boolean = true,
) {
    var value by rememberSaveable { mutableIntStateOf(initial) }
    DSStepper(value, { value = it }, 1..9, "Guests", "Fewer", "More", enabled = enabled)
}

private val Rooms = listOf("Kitchen", "Balcony", "Studio")

@Composable
private fun SampleSelect(
    initial: String? = null,
    shape: DSSelectShape = DSSelectShape.field,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = "Room",
    leading: (@Composable () -> Unit)? = null,
) {
    var value by rememberSaveable { mutableStateOf(initial) }
    DSSelect(
        options = Rooms,
        value = value,
        onValueChange = { value = it },
        placeholder = "Choose a room",
        shape = shape,
        enabled = enabled,
        error = error,
        accessibilityLabel = accessibilityLabel,
        leading = leading,
    )
}

@Composable
private fun LedSelects() =
    Block("leading") {
        SpecimenRow {
            Specimen("a picture, in a chip") { SampleSelect("Balcony", DSSelectShape.chip, leading = { SamplePerson() }) }
            Specimen(
                "a glyph, in a chip",
            ) { SampleSelect("Balcony", DSSelectShape.chip, leading = { DSIcon(DSGlyph.home, size = DSIconSize.small) }) }
        }
        WideSpecimen("a picture, in a field") { SampleSelect("Balcony", leading = { SamplePerson() }) }
    }

private val Filters =
    listOf(DSChip("Quiet", DSGlyph.moon), DSChip("Near water"), DSChip("Garden", DSGlyph.sun), DSChip("Workshop"), DSChip("Late"))

@Composable
private fun SampleChips(
    initial: Set<Int> = setOf(1),
    selection: DSChipsSelection = DSChipsSelection.single,
    layout: DSChipsLayout = DSChipsLayout.scroll,
    enabled: Boolean = true,
    leading: (@Composable () -> Unit)? = null,
    size: DSChipsSize = DSChipsSize.regular,
) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    DSChips(
        items = Filters,
        selected = selected,
        onSelectedChange = { selected = it },
        selection = selection,
        layout = layout,
        enabled = enabled,
        accessibilityLabel = "Filters",
        leading = leading,
        size = size,
    )
}
