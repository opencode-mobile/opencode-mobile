package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeKind
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.lists.DSAccordion
import dev.opencode.designsystem.components.lists.DSAccordionGroup
import dev.opencode.designsystem.components.lists.DSAccordionItem
import dev.opencode.designsystem.components.lists.DSFeatureItem
import dev.opencode.designsystem.components.lists.DSFeatureItemLayout
import dev.opencode.designsystem.components.lists.DSKeyValueRow
import dev.opencode.designsystem.components.lists.DSKeyValueRowLayout
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.lists.DSSectionHeaderAction
import dev.opencode.designsystem.components.lists.DSStep
import dev.opencode.designsystem.components.lists.DSStepList
import dev.opencode.designsystem.components.lists.DSStepListAxis
import dev.opencode.designsystem.components.lists.DSStepState
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.spec.DSGlyph

val ListsPages: PageMap =
    mapOf(
        "listItem" to { ListItemSpecimens() },
        "listGroup" to { ListGroupSpecimens() },
        "sectionHeader" to { SectionHeaderSpecimens() },
        "keyValueRow" to { KeyValueRowSpecimens() },
        "accordion" to { AccordionSpecimens() },
        "featureItem" to { FeatureItemSpecimens() },
        "stepList" to { StepListSpecimens() },
    )

@Composable
private fun ListItemSpecimens() {
    Section("States") {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) { DSForcedState(state) { ReminderRow() } }
        }
        Specimen("selected") { ReminderRow(selected = true) }
        Specimen("disabled") { ReminderRow(enabled = false) }
    }
    Section("Lines") {
        DSListItemLines.entries.forEach { lines ->
            Specimen(lines.name) {
                DSListItem(
                    title = "Morning walk",
                    subtitle = "Along the river and back over the old bridge, before the shops open and the paths fill up.",
                    lines = lines,
                    onClick = {},
                )
            }
        }
    }
    Section("Leading") {
        Specimen(DSListItemLeading.none.name) { DSListItem("Morning walk", onClick = {}) }
        Specimen(DSListItemLeading.icon.name) {
            DSListItem("Morning walk", leading = DSListItemLeading.icon, leadingIcon = DSGlyph.star, onClick = {})
        }
        Specimen(DSListItemLeading.avatar.name) {
            DSListItem("Morning walk", leading = DSListItemLeading.avatar, leadingContent = {
                DSAvatar("AB", size = DSAvatarSize.medium)
            }, onClick = {})
        }
        Specimen(DSListItemLeading.control.name) { CheckRow() }
    }
    Section("Trailing") {
        Specimen(DSListItemTrailing.none.name) { DSListItem("Morning walk", onClick = {}) }
        Specimen(DSListItemTrailing.chevron.name) {
            DSListItem("Morning walk", trailing = DSListItemTrailing.chevron, onClick = {})
        }
        Specimen(DSListItemTrailing.value.name) {
            DSListItem("Morning walk", trailing = DSListItemTrailing.value, trailingValue = "Daily", onClick = {})
        }
        Specimen(DSListItemTrailing.control.name) { SwitchRow("Quiet hours", DSGlyph.moon) }
        Specimen("control, disabled") { SwitchRow("Quiet hours", DSGlyph.moon, enabled = false) }
        Specimen(DSListItemTrailing.badge.name) {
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
    }
    Section("Own leading and trailing content") {
        Specimen("a picture and an icon button") {
            DSListItem(
                title = "Harbour at dawn",
                subtitle = "Twelve photos",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSImage(SamplePicture, "Hills under a low sun") },
                trailing = DSListItemTrailing.control,
                trailingContent = {
                    DSIconButton(
                        glyph = DSGlyph.more,
                        accessibilityLabel = "More",
                        onClick = {},
                        emphasis = DSIconButtonEmphasis.tertiary,
                        size = DSIconButtonSize.compact,
                    )
                },
                onClick = {},
            )
        }
        Specimen("a tag") {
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
    SettingSection("listItem", "selected") { ReminderRow(selected = true) }
    SettingSection(
        component = "listItem",
        key = "selectedRadius",
        hint = "Selected, then pressed.",
        values = listOf("none", "md", "xl"),
        with = mapOf("selected" to "tonal"),
    ) {
        Column {
            ReminderRow(selected = true)
            DSForcedState(DSInteractionState.pressed) { ReminderRow() }
        }
    }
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
    ) {
        Column {
            ReminderRow(selected = true)
            DSForcedState(DSInteractionState.pressed) { ReminderRow() }
        }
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
private fun CheckRow() {
    var checked by remember { mutableStateOf(true) }
    DSListItem(
        title = "Morning walk",
        leading = DSListItemLeading.control,
        leadingContent = { DSCheckbox(checked, { checked = it }) },
        checked = checked,
        onClick = { checked = !checked },
    )
}

@Composable
private fun SwitchRow(
    title: String,
    icon: DSGlyph,
    enabled: Boolean = true,
) {
    var on by remember { mutableStateOf(true) }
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

@Composable
private fun ListGroupSpecimens() {
    Section("Rows") {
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
    }
    Section("Values") {
        DSListGroup(header = "Booking") {
            row { DSKeyValueRow("Leaves", "Friday 9:40") }
            row { DSKeyValueRow("Seats", "21 and 22") }
            row { DSKeyValueRow("Price", "48.00") }
        }
    }
    Section("First and last row", "Fills and focus rings follow the group's corners.") {
        DSListGroup {
            row { DSListItem("Selected", selected = true, onClick = {}) }
            row { DSListItem("Enabled", onClick = {}) }
            row { DSForcedState(DSInteractionState.pressed) { DSListItem("Pressed", onClick = {}) } }
        }
    }
}

@Composable
private fun SectionHeaderSpecimens() {
    Section("Action") {
        Specimen(DSSectionHeaderAction.none.name) { DSSectionHeader("This week") }
        Specimen(DSSectionHeaderAction.link.name) {
            DSSectionHeader("This week", action = DSSectionHeaderAction.link, actionContent = "See all")
        }
    }
    Section("Long title") {
        DSSectionHeader(
            title = "Walks you saved for a long weekend away",
            action = DSSectionHeaderAction.link,
            actionContent = "See all",
        )
    }
}

@Composable
private fun KeyValueRowSpecimens() {
    Section("Layout") {
        DSKeyValueRowLayout.entries.forEach { layout ->
            Specimen(layout.name) { DSKeyValueRow("Departure", "Friday 9:40", layout = layout) }
        }
    }
    Section("Long value") {
        DSKeyValueRowLayout.entries.forEach { layout ->
            Specimen(layout.name) {
                DSKeyValueRow("Notes", "Bring the small tent, two mugs and the map with the pencil marks", layout = layout)
            }
        }
    }
}

private val questions =
    listOf(
        DSAccordionItem("What should I pack?", "A warm layer, a rain jacket and shoes you can walk in all day."),
        DSAccordionItem("Can I change the date?", "Yes, up to the evening before. The new date starts from the same station."),
        DSAccordionItem("Is breakfast included?", "Bread, fruit and coffee are set out from seven."),
    )

@Composable
private fun AccordionSpecimens() {
    Section("Group") {
        Specimen(DSAccordionGroup.single.name) {
            DSAccordion(questions, initiallyExpanded = setOf(questions[0].id))
        }
        Specimen(DSAccordionGroup.multiple.name) {
            DSAccordion(
                items = questions,
                group = DSAccordionGroup.multiple,
                initiallyExpanded = setOf(questions[0].id, questions[1].id),
            )
        }
    }
    Section("States") {
        Specimen("collapsed") { DSAccordion(questions.take(1)) }
        Specimen("expanded") { DSAccordion(questions.take(1), initiallyExpanded = setOf(questions[0].id)) }
        Specimen("pressed") { DSForcedState(DSInteractionState.pressed) { DSAccordion(questions.take(1)) } }
        Specimen("focused") { DSForcedState(DSInteractionState.focused) { DSAccordion(questions.take(1)) } }
        Specimen("disabled") {
            DSAccordion(listOf(DSAccordionItem("What should I pack?", "A warm layer.", enabled = false)))
        }
    }
    SettingSection("accordion", "container", hint = "In a plain one the headers line up with list rows.") {
        Column {
            DSListItem("A list row", onClick = {})
            DSAccordion(questions.take(2), initiallyExpanded = setOf(questions[0].id))
        }
    }
}

@Composable
private fun FeatureItemSpecimens() {
    Section("Layout") {
        Specimen(DSFeatureItemLayout.row.name) {
            DSFeatureItem(DSGlyph.bell, "Gentle reminders", "A nudge the evening before, and nothing after that.")
        }
        Specimen(DSFeatureItemLayout.stacked.name) {
            DSFeatureItem(
                glyph = DSGlyph.globe,
                title = "Works offline",
                body = "Maps and tickets stay on your phone.",
                layout = DSFeatureItemLayout.stacked,
            )
        }
    }
}

/** The second step has [state]; the ones around it follow from that. */
private fun trip(state: DSStepState) =
    listOf(
        DSStep("Choose", DSStepState.done, "Pick a date and a place"),
        DSStep("Book", state, "Two seats by the window"),
        DSStep("Pack", if (state == DSStepState.done) DSStepState.current else DSStepState.upcoming, "Tent, mugs and a map"),
        DSStep("Leave", DSStepState.upcoming, "Platform four at 9:40"),
    )

@Composable
private fun StepListSpecimens() {
    Section("Axis") {
        DSStepListAxis.entries.forEach { axis -> Specimen(axis.name) { DSStepList(trip(DSStepState.done), ::stepWords, axis = axis) } }
    }
    Section("States", "Of the second step.") {
        (DSStepState.entries - DSStepState.done).forEach { state ->
            Specimen(state.name) { DSStepList(trip(state), ::stepWords, axis = DSStepListAxis.horizontal) }
        }
        Specimen("failed, vertical") { DSStepList(trip(DSStepState.failed), ::stepWords) }
    }
}

internal fun stepWords(state: DSStepState): String =
    when (state) {
        DSStepState.done -> "Done"
        DSStepState.current -> "Current step"
        DSStepState.upcoming -> "To do"
        DSStepState.failed -> "Failed"
    }
