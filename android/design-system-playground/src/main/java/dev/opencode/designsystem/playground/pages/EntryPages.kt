package dev.opencode.designsystem.playground.pages

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSCodeInput
import dev.opencode.designsystem.components.inputs.DSCodeInputKind
import dev.opencode.designsystem.components.inputs.DSCodeInputLength
import dev.opencode.designsystem.components.inputs.DSInputChips
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerKind
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.DSPickerSection
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.playground.rememberKept
import dev.opencode.designsystem.spec.DSGlyph

private val wide: (SpecimenProps) -> Boolean = { true }

internal val EntryPages: PageMap =
    mapOf(
        "inputChips" to
            ComponentSample(
                wide,
                extra = { TokenBlocks() },
                settings = { SettingSection("inputChips", "fill") { SampleTokens() } },
            ) {
                SampleTokens(if (it.state == "empty") emptyList() else friends, enabled = it.enabled, error = it.state == "error")
            },
        "codeInput" to
            ComponentSample(wide, state = "filled", extra = { PartlyFilled() }, settings = { CodeSettings() }) {
                SampleCode(
                    initial = if (it.state == "empty") "" else CODE,
                    length = it.variant("length"),
                    kind = it.variant("kind"),
                    enabled = it.enabled,
                    error = it.state == "error",
                )
            },
        "picker" to
            ComponentSample(wide, extra = { PickerBlocks() }, settings = { PickerSettings() }) {
                val kind = it.variant<DSPickerKind>("kind")
                val first = if (it.state == "selected" || it.state == "pressed") 0 else 1
                SamplePicker(kind, if (kind == DSPickerKind.wheel) 3 else first, enabled = it.enabled)
            },
    )

private val friends = listOf(DSChip("Alma"), DSChip("Mika"))

@Composable
private fun SampleTokens(
    first: List<DSChip> = friends,
    placeholder: String = "Add a friend",
    enabled: Boolean = true,
    error: Boolean = false,
) {
    var tokens by rememberKept(chipsSaver) { first }
    var typed by rememberSaveable { mutableStateOf("") }
    DSInputChips(
        tokens = tokens,
        onTokensChange = { tokens = it },
        value = typed,
        onValueChange = { typed = it },
        removeLabel = { "Remove $it" },
        placeholder = placeholder,
        enabled = enabled,
        error = error,
        accessibilityLabel = "Friends",
    )
}

/** Not a `listSaver`, which keeps nothing of an empty list. */
internal val chipsSaver =
    Saver<List<DSChip>, List<String>>({ chips -> chips.flatMap { listOf(it.label, it.leadingIcon?.name.orEmpty()) } }) { saved ->
        saved.chunked(2).map { (label, glyph) -> DSChip(label, DSGlyph.entries.firstOrNull { it.name == glyph }) }
    }

@Composable
private fun TokenBlocks() =
    Block("tokens") {
        WideSpecimen("several lines") {
            SampleTokens(listOf("Alma", "Mika", "Jo", "Everyone from the Thursday walk", "Robin").map { DSChip(it) })
        }
        WideSpecimen("with an icon") {
            SampleTokens(listOf(DSChip("Harbour", DSGlyph.pin), DSChip("Old town", DSGlyph.pin)), "Add a place")
        }
    }

private const val CODE = "246813"

@Composable
private fun SampleCode(
    initial: String = CODE,
    length: DSCodeInputLength = DSCodeInputLength.six,
    kind: DSCodeInputKind = DSCodeInputKind.digits,
    enabled: Boolean = true,
    error: Boolean = false,
) {
    var code by rememberSaveable { mutableStateOf(initial.take(if (length == DSCodeInputLength.four) 4 else 6)) }
    DSCodeInput(code, { code = it }, length = length, kind = kind, enabled = enabled, error = error, accessibilityLabel = "Code")
}

@Composable
private fun PartlyFilled() =
    Block("partly filled") {
        WideSpecimen("focused, three of six") { DSForcedState(DSInteractionState.focused) { SampleCode("246") } }
    }

@Composable
private fun CodeSettings() {
    SettingSection("codeInput", "field") { SampleCode("246") }
    SettingSection("codeInput", "dotColor", with = mapOf("field" to "dots")) { SampleCode("246") }
    SettingSection("codeInput", "split") { SampleCode() }
    SettingSection("codeInput", "gap", values = listOf("xs", "sm", "md")) { SampleCode() }
}

private val paces =
    listOf(
        DSPickerOption("Easy", "Plenty of stops"),
        DSPickerOption("Steady", "About four kilometres an hour"),
        DSPickerOption("Brisk", "Few stops"),
    )
private val lengths = listOf("30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day").map { DSPickerOption(it) }

@Composable
private fun SamplePicker(
    kind: DSPickerKind = DSPickerKind.list,
    first: Int = if (kind == DSPickerKind.wheel) 3 else 1,
    options: List<DSPickerOption> = if (kind == DSPickerKind.wheel) lengths else paces,
    enabled: Boolean = true,
) {
    var value by rememberSaveable { mutableIntStateOf(first) }
    DSPicker(options, value, { value = it }, "Pace", kind = kind, enabled = enabled)
}

@Composable
private fun PickerBlocks() {
    Block("sections, with leading content") {
        var value by rememberSaveable { mutableIntStateOf(1) }
        val sections =
            listOf("Used before" to listOf("AL" to "Alma", "MK" to "Mika"), "Everyone" to listOf("JO" to "Jo", "RO" to "Robin"))
        DSPicker(
            value = value,
            onValueChange = { value = it },
            accessibilityLabel = "Friend",
            sections =
                sections.map { (title, people) ->
                    DSPickerSection(
                        title,
                        people.map { (initials, name) -> DSPickerOption(name, leading = { DSAvatar(initials, accessibilityLabel = "") }) },
                    )
                },
        )
    }
    Block("one option disabled") { SamplePicker(options = paces.dropLast(1) + DSPickerOption("Brisk", "Few stops", enabled = false)) }
}

@Composable
private fun PickerSettings() {
    SettingSection("picker", "selection") { SamplePicker() }
    SettingSection("picker", "selection", hint = "wheel") { SamplePicker(DSPickerKind.wheel) }
    SettingSection("picker", "container") { SamplePicker() }
    SettingSection("picker", "separator") { SamplePicker() }
}
