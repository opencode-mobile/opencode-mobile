package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.actions.DSActionTileLayout
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonGroupLayout
import dev.opencode.designsystem.components.actions.DSButtonShape
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWords
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonLabel
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.DSLinkEmphasis
import dev.opencode.designsystem.components.actions.DSLinkPlacement
import dev.opencode.designsystem.components.actions.DSSplitButton
import dev.opencode.designsystem.components.actions.DSSplitButtonEmphasis
import dev.opencode.designsystem.components.actions.DSSplitButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSButtonGroupLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val ActionsPages: PageMap =
    mapOf(
        "button" to
            ComponentSample(wide = { it["width"] == "fill" }, extra = {
                ButtonIcons()
                ButtonDots()
                ButtonSizes()
                ButtonLabels()
            }, settings = { ButtonColors() }) {
                DSButton(
                    label = "Continue",
                    onClick = {},
                    emphasis = it.variant("emphasis"),
                    size = it.variant("size"),
                    width = it.variant("width"),
                    enabled = it.enabled,
                    loading = it.state == "loading",
                    shape = it.variant("shape"),
                    // Hidden words need a glyph to stand for them.
                    words = it.variant("words"),
                    leadingIcon = DSGlyph.send.takeIf { _ -> it["words"] == "hidden" },
                )
            },
        "iconButton" to
            ComponentSample(extra = {
                IconButtons()
                IconButtonSizes()
                IconButtonBadges()
                IconButtonLetters()
            }, settings = { IconButtonSettings() }) {
                DSIconButton(
                    glyph = DSGlyph.plus,
                    accessibilityLabel = "Add",
                    onClick = {},
                    emphasis = it.variant("emphasis"),
                    size = it.variant("size"),
                    enabled = it.enabled,
                    loading = it.state == "loading",
                    label = it.variant("label"),
                    badge = it.badge,
                    badgePlace = it.variant("badgePlace"),
                    shape = it.variant("shape"),
                )
            },
        "buttonGroup" to
            ComponentSample(wide = { it["distribution"] == "fill" || it["layout"] == "scroll" }, extra = { ButtonGroups() }) {
                DSButtonGroup(
                    buttons = saveOrDiscard,
                    axis = it.variant("axis"),
                    distribution = it.variant("distribution"),
                    layout = it.variant("layout"),
                )
            },
        "splitButton" to ComponentSample { SampleSplitButton(it.variant("emphasis"), it.enabled, it.variant("size")) },
        "fab" to
            ComponentSample({ it["width"] == "fill" }, extra = { ExtendedButtons() }, settings = { FabSettings() }) {
                DSFloatingActionButton(
                    glyph = DSGlyph.plus,
                    labelContent = "New note",
                    onClick = {},
                    size = it.variant("size"),
                    label = it.variant("label"),
                    width = it.variant("width"),
                    enabled = it.enabled,
                )
            },
        "link" to
            ComponentSample(extra = { Links() }) {
                DSLink(
                    label = "Read the guide",
                    onClick = {},
                    placement = it.variant("placement"),
                    emphasis = it.variant("emphasis"),
                    enabled = it.enabled,
                    visited = it.state == "visited",
                )
            },
        "actionTile" to
            ComponentSample(extra = {
                PictureTiles()
                TileTrailing()
                BadgedTiles()
            }, settings = { TileSettings() }) { SampleActionTile(it.variant("layout"), it.state == "selected", it.enabled) },
    )

@Composable
private fun ButtonIcons() =
    Block("icons") {
        SpecimenRow {
            Specimen("leadingIcon") { DSButton("Continue", {}, leadingIcon = DSGlyph.plus) }
            Specimen("trailingIcon") {
                DSButton("Continue", {}, emphasis = DSButtonEmphasis.secondary, trailingIcon = DSGlyph.arrowRight)
            }
        }
    }

@Composable
private fun ButtonDots() =
    Block("leadingDot") {
        SpecimenRow {
            sampleDots.zip(listOf("Coast", "Harbour", "River")).forEach { (dot, label) ->
                DSButton(label, {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact, leadingDot = dot)
            }
        }
    }

/** Colours that the labels beside them have of their own. */
internal val sampleDots = listOf(Color(0xFFB588FF), Color(0xFF71D98C), Color(0xFF439CFF))

@Composable
private fun IconButtons() {
    Block("label: below") {
        SpecimenRow {
            DSIconButtonEmphasis.entries.forEach { emphasis -> Specimen(emphasis.name) { LabelledButton(emphasis) } }
            Specimen("compact") { LabelledButton(size = DSIconButtonSize.compact) }
            Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { LabelledButton() } }
            Specimen("loading") { LabelledButton(DSIconButtonEmphasis.primary, loading = true) }
            Specimen("focused") { DSForcedState(DSInteractionState.focused) { LabelledButton() } }
        }
    }
    Block("label: below, in a Grid") {
        DSGrid(columns = DSGridColumns.three) {
            LabelledButton(glyph = DSGlyph.camera, label = "Scan")
            LabelledButton(glyph = DSGlyph.send, label = "Send to a friend")
            LabelledButton(glyph = DSGlyph.bell, label = "Notifications")
        }
    }
    SolidIconButtons()
}

@Composable
private fun LabelledButton(
    emphasis: DSIconButtonEmphasis = DSIconButtonEmphasis.secondary,
    size: DSIconButtonSize = DSIconButtonSize.regular,
    loading: Boolean = false,
    glyph: DSGlyph = DSGlyph.plus,
    label: String = "Add",
) = DSIconButton(glyph, label, {}, emphasis = emphasis, size = size, loading = loading, label = DSIconButtonLabel.below)

@Composable
private fun IconButtonSettings() {
    SettingSection("iconButton", "labelTone") { LabelledButton() }
    SettingSection(
        "iconButton",
        "secondaryColor",
    ) { DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.secondary) }
    SettingSection("iconButton", "secondaryFill") {
        DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.secondary)
    }
    SettingSection("iconButton", "secondaryStrength") {
        DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.secondary)
    }
    SettingSection("iconButton", "outlineColor", with = mapOf("secondaryFill" to "outline")) {
        DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.secondary)
    }
    SettingSection("iconButton", "tertiaryColor") { DSIconButton(DSGlyph.heart, "Favourite", {}, emphasis = DSIconButtonEmphasis.tertiary) }
}

@Composable
private fun SolidIconButtons() =
    Block("glyphFill: solid") {
        SpecimenRow {
            Specimen("play") {
                DSIconButton(DSGlyph.play, "Play", {}, emphasis = DSIconButtonEmphasis.primary, glyphFill = DSIconFill.solid)
            }
            Specimen("bookmark") {
                DSIconButton(DSGlyph.bookmark, "Bookmark", {}, emphasis = DSIconButtonEmphasis.tertiary, glyphFill = DSIconFill.solid)
            }
        }
    }

private val saveOrDiscard = listOf(DSButtonGroupItem("Save", {}), DSButtonGroupItem("Discard", {}, DSButtonEmphasis.secondary))

@Composable
private fun ButtonGroups() {
    Block("three buttons") {
        DSButtonGroup(
            listOf("Day", "Week", "Month").map { DSButtonGroupItem(it, {}, DSButtonEmphasis.secondary) },
            size = DSButtonSize.compact,
        )
    }
    Block("a number, and one without words") {
        val votes =
            listOf(
                DSButtonGroupItem("214", {}, DSButtonEmphasis.secondary, leadingIcon = DSGlyph.chevronUp),
                DSButtonGroupItem(
                    "Vote down",
                    {},
                    DSButtonEmphasis.secondary,
                    leadingIcon = DSGlyph.chevronDown,
                    words = DSButtonWords.hidden,
                ),
            )
        DSButtonGroup(votes, size = DSButtonSize.compact, accessibilityLabel = "Votes", look = DSButtonGroupLook.joined)
    }
    Block("active, and one that is off") {
        val edit =
            listOf(
                DSButtonGroupItem("Done", {}, DSButtonEmphasis.secondary, active = true),
                DSButtonGroupItem("Undo", {}, DSButtonEmphasis.secondary, enabled = false),
                DSButtonGroupItem("Close", {}, DSButtonEmphasis.secondary, leadingIcon = DSGlyph.close, words = DSButtonWords.hidden),
            )
        DSButtonGroup(edit, accessibilityLabel = "Editing", look = DSButtonGroupLook.joined)
    }
    Block("stack, fill") {
        DSButtonGroup(saveOrDiscard, axis = DSButtonGroupAxis.stack, distribution = DSButtonGroupDistribution.fill)
    }
    Block("scroll, more than fit") {
        val others = listOf("Add a stop", "Ask Mika", "Pick a day").map { DSButtonGroupItem(it, {}, DSButtonEmphasis.secondary) }
        DSButtonGroup(
            buttons =
                listOf(DSButtonGroupItem("Set off", {})) + others +
                    DSButtonGroupItem("Scan", {}, DSButtonEmphasis.secondary, leadingIcon = DSGlyph.focus),
            layout = DSButtonGroupLayout.scroll,
        )
    }
}

/** One line that gets smaller and is then cut, and a button that does a second thing when it is held. */
@Composable
private fun ButtonLabels() =
    Block("maxLines, minScale, longPress") {
        val long = "Notifications of all conversations on every server"
        DSButton(long, {}, maxLines = 1)
        DSButton(long, {}, shape = DSButtonShape.pill, maxLines = 1, minScale = 0.7f)
        var held by rememberSaveable { mutableStateOf(0) }
        DSButton("Held $held times", {}, longPress = { held += 1 }, longPressLabel = "Count")
    }

@Composable
private fun IconButtonLetters() =
    Block("letters, longPress") {
        var held by rememberSaveable { mutableStateOf(false) }
        SpecimenRow {
            Specimen("letters") { DSIconButton(null, "Speed", {}, letters = "2x") }
            Specimen("longPress") {
                DSIconButton(
                    glyph = DSGlyph.heart,
                    accessibilityLabel = "Favourite",
                    onClick = {},
                    glyphFill = if (held) DSIconFill.solid else DSIconFill.outline,
                    longPress = { held = !held },
                    longPressLabel = "Keep",
                )
            }
        }
    }

@Composable
private fun SampleSplitButton(
    emphasis: DSSplitButtonEmphasis,
    enabled: Boolean,
    size: DSSplitButtonSize,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    DSSplitButton(
        label = "Merge",
        onClick = {},
        menuLabel = "More ways to merge",
        onMenuClick = { open = !open },
        emphasis = emphasis,
        menuOpen = open,
        enabled = enabled,
        size = size,
        longPress = true,
    )
}

@Composable
private fun ExtendedButtons() {
    Block("small, extended") {
        SpecimenRow {
            listOf("with a glyph" to DSGlyph.plus, "no glyph" to null).forEach { (name, glyph) ->
                Specimen(name) {
                    DSFloatingActionButton(
                        glyph = glyph,
                        labelContent = "New note",
                        onClick = {},
                        size = DSFloatingActionButtonSize.small,
                        label = DSFloatingActionButtonLabel.extended,
                    )
                }
            }
        }
    }
    Block("extended, fill") {
        DSFloatingActionButtonSize.entries.forEach { size ->
            WideSpecimen(size.name) {
                DSFloatingActionButton(
                    glyph = DSGlyph.plus,
                    labelContent = "New note",
                    onClick = {},
                    size = size,
                    label = DSFloatingActionButtonLabel.extended,
                    width = DSFloatingActionButtonWidth.fill,
                )
            }
        }
    }
}

@Composable
private fun FabSettings() =
    listOf("color", "material").forEach { key -> SettingSection("fab", key) { DSFloatingActionButton(DSGlyph.plus, "New note", {}) } }

@Composable
private fun Links() {
    Block("in a sentence") {
        DSLink(
            label = "Check the timetable",
            onClick = {},
            placement = DSLinkPlacement.inline,
            before = "Trains fill up early in summer. ",
            after = " a day ahead and keep a seat by the window.",
        )
    }
    Block("trailingIcon") { DSLink("Read the guide", {}, trailingIcon = DSGlyph.externalLink) }
    Block("quiet, standalone") { DSLink("Details", {}, emphasis = DSLinkEmphasis.quiet, trailingIcon = DSGlyph.chevronRight) }
}

@Composable
private fun PictureTiles() {
    val half = Modifier.width(DSTheme.size.row * 3.5f)
    val inline = DSActionTileLayout.inline
    Block("source, inline") {
        SpecimenRow {
            Specimen("one line") { DSActionTile(null, "Morning walk", {}, half, inline, source = DSSamplePicture.all[0]) }
            Specimen("a long label") {
                DSActionTile(null, "Every ferry timetable for the islands this summer", {}, half, inline, source = DSSamplePicture.all[5])
            }
        }
    }
    Block("glyphFill: solid") { DSActionTile(DSGlyph.heart, "Favourites", {}, half, inline, glyphFill = DSIconFill.solid) }
}

@Composable
private fun BadgedTiles() {
    val width = Modifier.width(DSTheme.size.row * 2.7f)
    Block("badge") {
        SpecimenRow {
            Specimen("a dot") {
                DSActionTile(DSGlyph.bell, "Messages", {}, width, badge = { DSBadge() }, accessibilityLabel = "Messages, one is new")
            }
            Specimen("disabled") { DSActionTile(DSGlyph.bell, "Messages", {}, width, enabled = false, badge = { DSBadge() }) }
            Specimen("selected") { DSActionTile(DSGlyph.bell, "Messages", {}, width, selected = true, badge = { DSBadge() }) }
        }
    }
    Block("labelMaxLines: 1") {
        DSActionTile(DSGlyph.calendar, "Every ferry timetable for the islands this summer", {}, width, labelMaxLines = 1)
    }
}

@Composable
private fun TileSettings() {
    val stacked = DSActionTileLayout.stacked
    SettingSection("actionTile", "labelText", values = listOf("label", "body")) {
        SampleActionTile(stacked, initial = false, enabled = true)
    }
    SettingSection("actionTile", "press", values = listOf("auto", "ground")) {
        DSForcedState(DSInteractionState.pressed) { SampleActionTile(stacked, initial = false, enabled = true) }
    }
    SettingSection("actionTile", "disabledLook", values = listOf("fade", "quiet")) {
        SampleActionTile(stacked, initial = false, enabled = false)
    }
    SettingSection("actionTile", "disabledColor", values = listOf("faint", "muted"), with = mapOf("disabledLook" to "quiet")) {
        SampleActionTile(stacked, initial = false, enabled = false)
    }
}

@Composable
private fun SampleActionTile(
    layout: DSActionTileLayout,
    initial: Boolean,
    enabled: Boolean,
) {
    var selected by rememberSaveable { mutableStateOf(initial) }
    DSActionTile(
        glyph = DSGlyph.camera,
        label = "Scan a page",
        onClick = { selected = !selected },
        modifier = Modifier.width(DSTheme.size.row * if (layout == DSActionTileLayout.inline) 4f else 2.7f),
        layout = layout,
        caption = "Uses the camera",
        selected = selected,
        enabled = enabled,
    )
}
