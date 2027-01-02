package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagSize
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.lists.DSAccordion
import dev.opencode.designsystem.components.lists.DSAccordionGroup
import dev.opencode.designsystem.components.lists.DSAccordionItem
import dev.opencode.designsystem.components.lists.DSFeatureItem
import dev.opencode.designsystem.components.lists.DSFeatureItemTextDirection
import dev.opencode.designsystem.components.lists.DSFeatureItemTone
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSKeyValueRowLayout
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemCaptionMark
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLeadingSize
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemRun
import dev.opencode.designsystem.components.lists.DSListItemRunTone
import dev.opencode.designsystem.components.lists.DSListItemStatus
import dev.opencode.designsystem.components.lists.DSListItemStatusTone
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemToneOf
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSSectionHeaderAction
import dev.opencode.designsystem.components.lists.DSSectionHeaderEmphasis
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSCut
import dev.opencode.designsystem.spec.DSGlyph

private val wide: (SpecimenProps) -> Boolean = { true }

val ListsPages: PageMap =
    mapOf(
        "listItem" to
            ComponentSample(wide, extra = {
                ListItemsTogether()
                WhatARowSays()
                ListItemAdditions()
            }, settings = {
                ListItemSettings()
                SaidSettings()
                ListItemPlaces()
            }) {
                if (it["tone"] != "default" || it["toneOf"] != "title" || it["leadingSize"] != "regular") {
                    // What these change shows on a row with a picture or a glyph.
                    ChangedRow(it.variant("leadingSize"), it.variant("tone"), it.variant("toneOf"))
                } else {
                    SampleListItem(it.variant("lines"), it.variant("leading"), it.variant("trailing"), it.state == "selected", it.enabled)
                }
            },
        "listGroup" to ComponentSample(wide, extra = { ValueRows() }, settings = { GroupSettings() }) { TripGroup() },
        "sectionHeader" to
            ComponentSample(wide, extra = { HeaderValues() }, settings = { HeaderSettings() }) {
                DSSectionHeader(
                    title = "This week",
                    action = it.variant("action"),
                    actionContent = "See all",
                    emphasis = it.variant("emphasis"),
                    inset = it.variant("inset"),
                )
            },
        "keyValueRow" to
            ComponentSample(wide, extra = {
                LongValues()
            }, settings = { ValueSettings() }) { DSKeyValueRow("Departure", "Friday 9:40", layout = it.variant("layout")) },
        "accordion" to
            ComponentSample(wide, extra = { SeveralOpen() }, settings = { AccordionSettings() }) {
                DSAccordion(
                    items =
                        if (it.enabled) {
                            questions
                        } else {
                            questions.map { q ->
                                DSAccordionItem(q.title, enabled = false, content = q.content)
                            }
                        },
                    group = it.variant("group"),
                    initiallyExpanded = if (it.state == "expanded") setOf(questions[0].id) else emptySet(),
                )
            },
        "featureItem" to
            ComponentSample(wide, extra = { OtherDirection() }, settings = {
                listOf("iconContainer", "bodyColor", "titleWeight").forEach { key ->
                    SettingSection("featureItem", key) {
                        DSFeatureItem(DSGlyph.check, "Fewer wrong turns", "The way back is right now.", tone = DSFeatureItemTone.success)
                    }
                }
                SettingSection("featureItem", "outlineColor", with = mapOf("iconContainer" to "outline")) {
                    DSFeatureItem(DSGlyph.bell, "Gentle reminders", "A nudge the evening before, and nothing after that.")
                }
                SettingSection("featureItem", "lone") { DSFeatureItem(DSGlyph.bell, "Gentle reminders", "") }
            }) {
                DSFeatureItem(
                    glyph = DSGlyph.bell,
                    title = "Gentle reminders",
                    body = "A nudge the evening before, and nothing after that.",
                    layout = it.variant("layout"),
                    tone = it.variant("tone"),
                )
            },
        "stepList" to ComponentSample(wide) { DSStepList(trip(DSStepState.valueOf(it.state)), ::stepWords, axis = it.variant("axis")) },
    )

@Composable
private fun OtherDirection() =
    Block("textDirection: content") {
        DSFeatureItem(
            glyph = DSGlyph.bell,
            title = "\u05EA\u05D6\u05DB\u05D5\u05E8\u05EA",
            body = "\u05E2\u05E8\u05D1 \u05DC\u05E4\u05E0\u05D9.",
            textDirection = DSFeatureItemTextDirection.content,
        )
    }

@Composable
private fun ChangedRow(
    size: DSListItemLeadingSize,
    tone: DSListItemTone,
    toneOf: DSListItemToneOf,
) = DSListItem(
    title = "Morning walk",
    leading = if (size == DSListItemLeadingSize.regular) DSListItemLeading.icon else DSListItemLeading.avatar,
    leadingIcon = DSGlyph.sun,
    leadingContent = { DSImage(DSSamplePicture.all[0], null) },
    trailing = DSListItemTrailing.value,
    trailingValue = "Not set",
    onClick = {},
    leadingSize = size,
    subtitle = "Along the river".takeIf { toneOf == DSListItemToneOf.whole },
    lines = if (toneOf == DSListItemToneOf.whole) DSListItemLines.two else DSListItemLines.one,
    // `row` and `whole` show with a tone only.
    tone = if (toneOf != DSListItemToneOf.title) DSListItemTone.danger else tone,
    toneOf = toneOf,
)

@Composable
private fun SampleListItem(
    lines: DSListItemLines,
    leading: DSListItemLeading,
    trailing: DSListItemTrailing,
    selected: Boolean,
    enabled: Boolean,
) {
    var on by rememberSaveable { mutableStateOf(true) }
    val controlled = leading == DSListItemLeading.control || trailing == DSListItemTrailing.control
    DSListItem(
        title = "Morning walk",
        subtitle = "Along the river and back over the old bridge, before the shops open and the paths fill up.",
        lines = lines,
        leading = leading,
        leadingIcon = DSGlyph.star,
        leadingContent =
            when (leading) {
                DSListItemLeading.avatar -> ({ DSAvatar("MW", size = DSAvatarSize.medium) })
                DSListItemLeading.control -> ({ DSCheckbox(on, { on = it }) })
                else -> null
            },
        trailing = trailing,
        trailingValue = "Daily",
        trailingContent =
            when (trailing) {
                DSListItemTrailing.control -> ({ DSSwitch(on, { on = it }, "Morning walk") })
                DSListItemTrailing.badge -> ({ DSBadge(kind = DSBadgeKind.count, count = 3) })
                else -> null
            },
        selected = selected,
        checked = on.takeIf { controlled },
        enabled = enabled,
        onClick = { on = !on },
    )
}

@Composable
private fun ListItemsTogether() {
    Block("together") {
        WideSpecimen("icon and chevron") { ReminderRow() }
        WideSpecimen("avatar and badge") {
            DSListItem(
                title = "Book club",
                subtitle = "Chapter nine is up",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSAvatar("BC", size = DSAvatarSize.medium) },
                trailing = DSListItemTrailing.badge,
                trailingContent = { DSBadge(kind = DSBadgeKind.count, count = 3) },
                onClick = {},
            )
        }
        WideSpecimen("icon and control") { SwitchRow("Quiet hours", DSGlyph.moon) }
    }
    Block("own leading and trailing content") {
        WideSpecimen("a picture and an icon button") {
            DSListItem(
                title = "Harbour at dawn",
                subtitle = "Twelve photos",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSImage(DSSamplePicture.all[0], "Hills under a low sun") },
                trailing = DSListItemTrailing.control,
                trailingContent = { MoreButton() },
                onClick = {},
            )
        }
        WideSpecimen("pressable, with a button of its own") {
            DSListItem("Morning walk", trailing = DSListItemTrailing.control, trailingContent = { MoreButton() }, onClick = {})
        }
        WideSpecimen("titleIcon, trailing compact Button") {
            DSListItem(
                title = "Harbour choir",
                subtitle = "Sings on Thursdays",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSAvatar("HC", size = DSAvatarSize.large) },
                trailing = DSListItemTrailing.control,
                trailingContent = { DSButton("Join", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact) },
                onClick = {},
                titleIcon = DSGlyph.verified,
                titleIconLabel = "Checked",
            )
        }
        WideSpecimen("a longer Button, below the text when there is no room") {
            DSListItem(
                title = "Harbour choir",
                subtitle = "Sings on Thursdays",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSAvatar("HC", size = DSAvatarSize.large) },
                trailing = DSListItemTrailing.control,
                trailingContent = {
                    DSButton("Ask for the programme", {}, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
                },
                onClick = {},
            )
        }
        WideSpecimen("titleIcon, a long title") {
            DSListItem(
                title = "Everything the harbour choir sang between spring and autumn",
                trailing = DSListItemTrailing.chevron,
                onClick = {},
                titleIcon = DSGlyph.star,
                titleIconLabel = "Favourite",
            )
        }
        WideSpecimen("two Icons") {
            DSListItem(
                title = "Book the ferry",
                leading = DSListItemLeading.icon,
                leadingContent = {
                    DSIcon(DSGlyph.priority, tone = DSIconTone.muted)
                    DSIcon(DSGlyph.circle)
                },
                trailing = DSListItemTrailing.value,
                trailingValue = "2d",
                onClick = {},
            )
        }
        WideSpecimen("a tag") {
            DSListItem(
                title = "Cabin",
                leading = DSListItemLeading.icon,
                leadingIcon = DSGlyph.home,
                trailing = DSListItemTrailing.badge,
                trailingContent = { DSTag(DSGlyph.check, "Booked", tone = DSTagTone.success) },
                onClick = {},
            )
        }
    }
}

/** A row with all that can be said beside its title. */
@Composable
private fun SaidRow(
    selected: Boolean = false,
    enabled: Boolean = true,
    tone: DSListItemStatusTone = DSListItemStatusTone.accent,
    footer: (@Composable () -> Unit)? = null,
) = DSListItem(
    title = "Harbour walk",
    lines = DSListItemLines.two,
    leading = DSListItemLeading.icon,
    leadingIcon = DSGlyph.pin,
    selected = selected,
    enabled = enabled,
    onClick = {},
    subtitleRuns = listOf(DSListItemRun("3 stops, "), DSListItemRun("the mill", struck = true, tone = DSListItemRunTone.faint)),
    detailRuns = listOf(DSListItemRun("Along the water", DSListItemRunTone.subtle, DSGlyph.pin)),
    caption = "9:41",
    captionMark = DSListItemCaptionMark(DSGlyph.bookmark, "Kept"),
    status = DSListItemStatus(if (tone == DSListItemStatusTone.stale) "Was under way" else "Under way", tone),
    longPress = {},
    longPressLabel = "More",
    footer = footer,
)

@Composable
private fun WhatARowSays() {
    Block("what a row says beside its title") {
        WideSpecimen("caption with its mark, status, runs, detail") { SaidRow() }
        WideSpecimen("every tone of the status") { Column { DSListItemStatusTone.entries.forEach { SaidRow(tone = it) } } }
        WideSpecimen("a part found, emphasized, a Tag after the title") {
            DSListItem(
                title = "Harbour walk",
                emphasized = true,
                highlight = 0..6,
                titleContent = { DSTag("New", tone = DSTagTone.accent, size = DSTagSize.small) },
                onClick = {},
            )
        }
        WideSpecimen("wrap") {
            DSListItem(
                title = "Everything the harbour choir sang between spring and autumn",
                subtitle = "With the names of all who sang, and where to hear it again",
                lines = DSListItemLines.two,
                trailing = DSListItemTrailing.chevron,
                wrap = true,
                onClick = {},
            )
        }
        WideSpecimen("the same number of lines at every text size: one and two, then all") {
            Column {
                KeptLinesRow(titleMaxLines = 1, subtitleMaxLines = 2)
                KeptLinesRow(titleMaxLines = Int.MAX_VALUE, subtitleMaxLines = Int.MAX_VALUE)
            }
        }
        WideSpecimen("a slot in the place of the subtitle") {
            DSListItem("Harbour walk", lines = DSListItemLines.two, subtitleContent = { DSBadge(kind = DSBadgeKind.count, count = 3) })
        }
        WideSpecimen("footer") { SaidRow { DSButton("Start", {}, size = DSButtonSize.compact) } }
    }
}

@Composable
private fun KeptLinesRow(
    titleMaxLines: Int,
    subtitleMaxLines: Int,
) = DSListItem(
    title = "Everything the harbour choir sang between spring and autumn",
    subtitle = "With the names of all who sang, and where to hear it again, in the hall and on the water",
    lines = DSListItemLines.two,
    trailing = DSListItemTrailing.chevron,
    titleMaxLines = titleMaxLines,
    subtitleMaxLines = subtitleMaxLines,
    onClick = {},
)

@Composable
private fun SaidSettings() {
    listOf("titleWeight", "subtitleWeight", "captionPlace", "captionColor", "captionMarkColor", "captionDigits", "status").forEach {
        SettingSection("listItem", it) { SaidRow() }
    }
    SettingSection("listItem", "staleColor") { SaidRow(tone = DSListItemStatusTone.stale) }
    SettingSection("listItem", "container", hint = "With a footer.") {
        SaidRow { DSButton("Start", {}, size = DSButtonSize.compact) }
    }
    SettingSection("listItem", "footerStroke", hint = "The line over a footer.") {
        SaidRow { DSButton("Start", {}, size = DSButtonSize.compact) }
    }
    SettingSection("listItem", "press", hint = "Pressed.") { DSForcedState(DSInteractionState.pressed) { SaidRow() } }
    SettingSection("listItem", "disabledLook") { SaidRow(enabled = false) }
    SettingSection("listItem", "disabledPart", hint = "Where the style makes a disabled row weaker.") { SaidRow(enabled = false) }
    SettingSection("listItem", "pressPlace", hint = "Press it.", with = mapOf("press" to "ground")) { SaidRow() }
    SettingSection("listItem", "strokePlace", with = mapOf("container" to "card")) { SaidRow() }
    SettingSection("listItem", "selectedFill", with = mapOf("selected" to "inset")) { SaidRow(selected = true) }
    SettingSection("listItem", "subtitleColor") { SaidRow() }
    SettingSection("listItem", "disabledSubtitle", with = mapOf("disabledLook" to "faint")) { SaidRow(enabled = false) }
}

@Composable
private fun MoreButton() = DSIconButton(DSGlyph.more, "More", {}, emphasis = DSIconButtonEmphasis.tertiary, size = DSIconButtonSize.compact)

@Composable
private fun ListItemSettings() {
    SettingSection("listItem", "selected") { ReminderRow(selected = true) }
    SettingSection("listItem", "valueColor") { DSListItem("Tickets", trailing = DSListItemTrailing.value, trailingValue = "2 booked") }
    SettingSection(
        component = "listItem",
        key = "selectedRadius",
        hint = "Selected, then pressed.",
        values = listOf("none", "md", "xl"),
        with = mapOf("selected" to "tonal"),
    ) { SelectedThenPressed() }
    SettingSection("listItem", "iconContainer", hint = "At rest, then selected.") {
        Column {
            ReminderRow()
            ReminderRow(selected = true)
        }
    }
    SettingSection(
        component = "listItem",
        key = "padX",
        hint = "Selected and pressed fills keep clear of the text.",
        values = listOf("none", "lg"),
        with = mapOf("selected" to "tonal"),
    ) { SelectedThenPressed() }
}

@Composable
private fun SelectedThenPressed() =
    Column {
        ReminderRow(selected = true)
        DSForcedState(DSInteractionState.pressed) { ReminderRow() }
    }

@Composable
private fun TripGroup() =
    DSListGroup(header = "Weekend trip", footer = "Changes are shared with everyone on the trip.") {
        row {
            DSListItem(
                title = "Tickets",
                leading = DSListItemLeading.icon,
                leadingIcon = DSGlyph.file,
                trailing = DSListItemTrailing.value,
                trailingValue = "2 booked",
                onClick = {},
            )
        }
        row {
            DSListItem(
                title = "Places to stay",
                subtitle = "One cabin saved",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.icon,
                leadingIcon = DSGlyph.home,
                trailing = DSListItemTrailing.chevron,
                selected = true,
                onClick = {},
            )
        }
        row { SwitchRow("Alerts", DSGlyph.bell) }
    }

@Composable
private fun ValueRows() =
    Block("rows of values") {
        DSListGroup(header = "Booking") {
            row { DSKeyValueRow("Leaves", "Friday 9:40") }
            row { DSKeyValueRow("Seats", "21 and 22") }
            row { DSKeyValueRow("Price", "48.00") }
        }
    }

@Composable
private fun LongValues() =
    Block("long value") {
        DSKeyValueRowLayout.entries.forEach { layout ->
            WideSpecimen(layout.name) {
                DSKeyValueRow("Notes", "Bring the small tent, two mugs and the map with the pencil marks", layout = layout)
            }
        }
    }

@Composable
private fun SeveralOpen() =
    Block("several open") {
        DSAccordion(questions, group = DSAccordionGroup.multiple, initiallyExpanded = setOf(questions[0].id, questions[1].id))
    }

@Composable
private fun AccordionSettings() =
    SettingSection("accordion", "container", hint = "In a plain one the headers line up with list rows.") {
        Column {
            DSListItem("A list row", onClick = {})
            DSAccordion(questions.take(2), initiallyExpanded = setOf(questions[0].id))
        }
    }

@Composable
private fun ReminderRow(
    selected: Boolean = false,
    enabled: Boolean = true,
) {
    DSListItem(
        title = "Reminders",
        subtitle = "Two set for today",
        lines = DSListItemLines.two,
        leading = DSListItemLeading.icon,
        leadingIcon = DSGlyph.bell,
        trailing = DSListItemTrailing.chevron,
        selected = selected,
        enabled = enabled,
        onClick = {},
    )
}

@Composable
private fun SwitchRow(
    title: String,
    icon: DSGlyph,
    enabled: Boolean = true,
) {
    var on by rememberSaveable { mutableStateOf(true) }
    DSListItem(
        title = title,
        leading = DSListItemLeading.icon,
        leadingIcon = icon,
        trailing = DSListItemTrailing.control,
        trailingContent = { DSSwitch(on, { on = it }, title, enabled = enabled) },
        checked = on,
        enabled = enabled,
        onClick = { on = !on },
    )
}

private val questions =
    listOf(
        DSAccordionItem("What should I pack?", "A warm layer, a rain jacket and shoes you can walk in all day."),
        DSAccordionItem("Can I change the date?", "Yes, up to the evening before. The new date starts from the same station."),
        DSAccordionItem("Is breakfast included?", "Bread, fruit and coffee are set out from seven."),
    )

/** The second step has [state]; the ones around it follow from that. */
private fun trip(state: DSStepState) =
    listOf(
        DSStep("Choose", DSStepState.done, "Pick a date and a place"),
        DSStep("Book", state, "Two seats by the window"),
        DSStep("Pack", if (state == DSStepState.done) DSStepState.current else DSStepState.upcoming, "Tent, mugs and a map"),
        DSStep("Leave", DSStepState.upcoming, "Platform four at 9:40"),
    )

internal fun stepWords(state: DSStepState): String =
    when (state) {
        DSStepState.done -> "Done"
        DSStepState.current -> "Current step"
        DSStepState.upcoming -> "To do"
        DSStepState.failed -> "Failed"
    }

@Composable
private fun HeaderValues() =
    Block("value, detail, maxLines") {
        var hours by rememberSaveable { mutableStateOf(24) }
        DSSectionHeader(
            title = "Recent",
            value = "$hours h",
            pressable = true,
            onPress = { hours = if (hours == 24) 48 else 24 },
            accessibilityLabel = "Recent, the last $hours hours",
        )
        DSSectionHeader("Changed files", emphasis = DSSectionHeaderEmphasis.quiet, detail = "12", accessibilityLabel = "Changed files, 12")
        DSSectionHeader(
            title = "/Users/example/project/a/folder/with/a/long/name/src/main",
            emphasis = DSSectionHeaderEmphasis.quiet,
            maxLines = 1,
            titleCut = DSCut.middle,
            action = DSSectionHeaderAction.link,
            actionContent = "Clear all",
        )
    }

@Composable
private fun HeaderSettings() = listOf("color", "band").forEach { SettingSection("sectionHeader", it) { DSSectionHeader("This week") } }

@Composable
private fun GroupSettings() {
    SettingSection("listGroup", "strokePlace", with = mapOf("container" to "card", "stroke" to "thin")) { TripGroup() }
    SettingSection("listGroup", "separatorStroke") { TripGroup() }
}

@Composable
private fun ValueSettings() {
    SettingSection("keyValueRow", "inlineOverflow") {
        DSKeyValueRow("Neighbourhood", "The old harbour, behind the fish market and its warehouses")
    }
    SettingSection("keyValueRow", "stackedText") { DSKeyValueRow("Departure", "Friday 9:40", layout = DSKeyValueRowLayout.stacked) }
}
