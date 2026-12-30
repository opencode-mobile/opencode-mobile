package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputAdornment
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLeadingSize
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemToneOf
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageFit
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook

/** What stands at the end of a field in the examples below, by its caption. */
private val parts: List<Pair<String, @Composable () -> Unit>> =
    listOf(
        "Icon Button" to { DSIconButton(DSGlyph.send, "Send", {}, emphasis = DSIconButtonEmphasis.primary) },
        "bare Icon Button" to { DSIconButton(DSGlyph.mic, "Speak", {}, emphasis = DSIconButtonEmphasis.tertiary) },
        "mini Button" to { DSButton("Apply", {}, size = DSButtonSize.mini, leadingIcon = DSGlyph.check) },
        "Icon" to { DSIcon(DSGlyph.lock, size = DSIconSize.small) },
    )

/** Too wide beside the text of a narrow field. */
private val wideParts: List<Pair<String, @Composable () -> Unit>> =
    listOf(
        "200 wide, with a glyph" to { DSButton("Apply the code", {}, size = DSButtonSize.compact, leadingIcon = DSGlyph.check) },
        "200 wide, without one" to { DSButton("Apply the code", {}, size = DSButtonSize.compact) },
    )

@Composable
private fun Field(
    text: String,
    width: Dp? = null,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    var value by rememberSaveable { mutableStateOf(text) }
    DSTextInput(
        value = value,
        onValueChange = { value = it },
        modifier = if (width == null) Modifier else Modifier.width(width),
        placeholder = "Code",
        adornment = if (width == null) DSTextInputAdornment.clear else DSTextInputAdornment.none,
        enabled = enabled,
        accessibilityLabel = "Discount code",
        clearLabel = "Clear the code",
        trailing = trailing,
    )
}

@Composable
private fun Search(
    text: String,
    width: Dp? = null,
    trailing: @Composable () -> Unit,
) {
    var value by rememberSaveable { mutableStateOf(text) }
    val room = if (width == null) Modifier else Modifier.width(width)
    DSSearchField(value, { value = it }, "Clear the search", room, placeholder = "Search places", trailing = trailing)
}

@Composable
internal fun TextInputTrailing() =
    Block("trailing") {
        parts.forEach { (name, part) ->
            WideSpecimen("$name, empty") { Field("", trailing = part) }
            WideSpecimen("$name, filled") { Field("HARBOUR", trailing = part) }
        }
        WideSpecimen("disabled") { Field("HARBOUR", enabled = false, trailing = parts[0].second) }
        wideParts.forEach { (name, part) -> WideSpecimen(name) { Field("HARBOUR", 200.dp, trailing = part) } }
    }

@Composable
internal fun SearchFieldTrailing() =
    Block("trailing") {
        parts.forEach { (name, part) ->
            WideSpecimen("$name, empty") { Search("", trailing = part) }
            WideSpecimen("$name, filled") { Search("harbour", trailing = part) }
        }
        // In `primary` also where the style fills its Icon Button in `accent`: on an `inverse` field it turns round.
        WideSpecimen("Icon Button, look strong") {
            Search("harbour") {
                DSIconButton(DSGlyph.send, "Send", {}, emphasis = DSIconButtonEmphasis.primary, look = DSIconButtonLook.strong)
            }
        }
        wideParts.forEach { (name, part) -> WideSpecimen(name) { Search("harbour", 200.dp, part) } }
    }

@Composable
internal fun TextInputSettings() {
    SettingSection("textInput", "focusColor") { DSForcedState(DSInteractionState.focused) { Field("HARBOUR") } }
    SettingSection("textInput", "fieldFill") { Field("HARBOUR") }
    SettingSection(
        "textInput",
        "trailingRule",
        values = listOf("none", "hairline", "thick"),
    ) { Field("HARBOUR", trailing = parts[1].second) }
}

@Composable
internal fun SearchFieldRule() =
    SettingSection("searchField", "trailingRule", values = listOf("none", "hairline", "thick")) {
        Search("harbour", trailing = parts[1].second)
    }

@Composable
internal fun TileTrailing() =
    Block("trailing, inline") {
        val inline = DSActionTileLayout.inline
        val button: @Composable () -> Unit = {
            DSButton("Open", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
        }
        WideSpecimen("chevron") {
            DSActionTile(
                DSGlyph.map,
                "Plan a trip",
                {},
                layout = inline,
                caption = "Two ideas for the weekend",
            ) { DSIcon(DSGlyph.chevronRight) }
        }
        WideSpecimen("compact Button") {
            DSActionTile(DSGlyph.map, "Plan a trip", {}, layout = inline, caption = "Two ideas for the weekend", trailing = button)
        }
        WideSpecimen("200 wide") {
            DSActionTile(DSGlyph.map, "Plan a trip", {}, Modifier.width(200.dp), inline, trailing = button)
        }
    }

@Composable
private fun Place(
    title: String,
    size: DSListItemLeadingSize,
    leading: @Composable () -> Unit,
) = DSListItem(
    title = title,
    subtitle = "Open until nine",
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = leading,
    trailing = DSListItemTrailing.chevron,
    onClick = {},
    leadingSize = size,
)

@Composable
internal fun ListItemAdditions() {
    DSListItemLeadingSize.entries.forEach { size ->
        Block("leadingSize: ${size.name}") {
            Column {
                Place("The harbour", size) { DSImage(DSSamplePicture.all[2], null) }
                Place("The old bridge", size) { DSImage(DSSamplePicture.all[0], null, fit = DSImageFit.contain) }
                Place("Robin Oakes", size) { DSAvatar("RO") }
            }
        }
    }
    DSListItemToneOf.entries.forEach { of ->
        Block("tone, toneOf: ${of.name}") {
            Column {
                DSListItemTone.entries.forEach { tone ->
                    DSListItem(
                        title = tone.name,
                        subtitle = "Along the river".takeIf { of == DSListItemToneOf.whole },
                        lines = if (of == DSListItemToneOf.whole) DSListItemLines.two else DSListItemLines.one,
                        leading = DSListItemLeading.icon,
                        leadingIcon = DSGlyph.bell,
                        trailing = DSListItemTrailing.value,
                        trailingValue = "Not set",
                        onClick = {},
                        tone = tone,
                        toneOf = of,
                    )
                }
                DSListItem(
                    title = "danger, with a chevron",
                    leading = DSListItemLeading.icon,
                    leadingIcon = DSGlyph.trash,
                    trailing = DSListItemTrailing.chevron,
                    onClick = {},
                    tone = DSListItemTone.danger,
                    toneOf = of,
                )
            }
        }
    }
    Block("a picture at the end") { PictureAtEnd() }
    Block("meta, a line of its own") { ChoirRow() }
}

@Composable
private fun ChoirRow() =
    DSListItem(
        title = "Harbour choir",
        subtitle = "Somebody has asked whether the lamps on the pier can stay lit until the last boat is in.",
        lines = DSListItemLines.three,
        leading = DSListItemLeading.avatar,
        leadingContent = { DSAvatar("HC") },
        onClick = {},
        meta = "40 minutes ago",
    )

@Composable
private fun PictureAtEnd() =
    DSListItem(
        title = "The harbour",
        subtitle = "Open until nine",
        lines = DSListItemLines.two,
        trailing = DSListItemTrailing.badge,
        trailingContent = { DSImage(DSSamplePicture.all[2], null, Modifier.width(56.dp)) },
        onClick = {},
    )

@Composable
private fun LongRow() =
    DSListItem(
        title = "Morning walk",
        subtitle = "Along the river and back over the old bridge, before the shops open and the paths fill up.",
        lines = DSListItemLines.three,
        leading = DSListItemLeading.icon,
        leadingIcon = DSGlyph.sun,
        trailing = DSListItemTrailing.control,
        trailingContent = { DSIconButton(DSGlyph.more, "More", {}, emphasis = DSIconButtonEmphasis.tertiary) },
        onClick = {},
    )

@Composable
internal fun ListItemPlaces() {
    SettingSection("listItem", "trailingAlign", hint = "With three lines.") { LongRow() }
    val container = mapOf("iconContainer" to "tonal")
    SettingSection("listItem", "iconRadius", values = listOf("none", "sm", "full"), with = container) { IconRow() }
    SettingSection("listItem", "leadingColumn", hint = "Two rows with parts of different widths.") {
        Column {
            IconRow()
            DSListItem("Robin Oakes", leading = DSListItemLeading.avatar, leadingContent = { DSAvatar("RO") })
        }
    }
    SettingSection("listItem", "leadingGlyph", hint = "By itself, then in a container.") { IconRow() }
    SettingSection("listItem", "leadingGlyph", with = container) { IconRow() }
    SettingSection("listItem", "leadingColor", with = mapOf("iconContainer" to "none")) { IconRow() }
    SettingSection("listItem", "trailingPicture") { PictureAtEnd() }
    SettingSection("listItem", "leadingGap") { IconRow() }
    SettingSection("listItem", "textGap", values = listOf("none", "xxs", "sm")) { ChoirRow() }
    SettingSection("listItem", "chevronSize") { IconRow() }
    SettingSection("listItem", "chevronColor") { IconRow() }
}

@Composable
private fun IconRow() =
    DSListItem(
        "Reminders",
        leading = DSListItemLeading.icon,
        leadingIcon = DSGlyph.bell,
        trailing = DSListItemTrailing.chevron,
        onClick = {},
    )
