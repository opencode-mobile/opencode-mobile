package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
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
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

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
            DSListItem("Morning walk", leading = DSListItemLeading.avatar, leadingContent = { SampleAvatar("AB") }, onClick = {})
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
                leadingContent = { SampleAvatar("BC") },
                trailing = DSListItemTrailing.badge,
                trailingContent = { SampleBadge("3") },
                onClick = {},
            )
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
        leadingContent = { SampleCheckbox(checked) },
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
        trailingContent = { SampleSwitch(on, enabled) },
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
        DSStepListAxis.entries.forEach { axis -> Specimen(axis.name) { DSStepList(trip(DSStepState.done), axis = axis) } }
    }
    Section("States", "Of the second step.") {
        (DSStepState.entries - DSStepState.done).forEach { state ->
            Specimen(state.name) { DSStepList(trip(state), axis = DSStepListAxis.horizontal) }
        }
        Specimen("failed, vertical") { DSStepList(trip(DSStepState.failed)) }
    }
}

// Stand-ins for DSAvatar, DSBadge, DSSwitch and DSCheckbox. Replace them once those components are in.

@Composable
private fun SampleAvatar(initials: String) {
    Box(
        Modifier.size(DSTheme.size.controlMd).background(DSTheme.colors.surfaceSunken, DSTheme.component("avatar").shape("radius")),
        contentAlignment = Alignment.Center,
    ) { DSText(initials, role = DSTextRole.label) }
}

@Composable
private fun SampleBadge(count: String) {
    Box(
        Modifier
            .background(DSTheme.colors.surfaceInverse, DSTheme.component("badge").shape("radius"))
            .defaultMinSize(minWidth = DSTheme.size.iconMd)
            .padding(horizontal = DSTheme.space.xs, vertical = DSTheme.space.xxs),
        contentAlignment = Alignment.Center,
    ) { DSText(count, role = DSTextRole.labelSmall, tone = DSTextTone.inverse) }
}

@Composable
private fun SampleSwitch(
    on: Boolean,
    enabled: Boolean,
) {
    val shape = DSTheme.component("switch").shape("radius")
    val colors = DSTheme.colors
    Box(
        Modifier
            .alpha(if (enabled) 1f else DSTheme.state.disabledOpacity)
            .size(DSTheme.size.controlLg, DSTheme.size.iconLg)
            .background(if (on) colors.primary else colors.surfaceSunken, shape)
            .border(DSTheme.stroke.thin, if (on) colors.primary else colors.borderStrong, shape)
            .padding(DSTheme.space.xs),
        contentAlignment = if (on) Alignment.CenterEnd else Alignment.CenterStart,
    ) { Box(Modifier.size(DSTheme.size.iconSm).background(if (on) colors.onPrimary else colors.text, shape)) }
}

@Composable
private fun SampleCheckbox(checked: Boolean) {
    val shape = dsShape(DSTheme.shape.xs)
    Box(
        Modifier.size(DSTheme.size.iconLg).border(DSTheme.stroke.thick, DSTheme.colors.borderStrong, shape),
        contentAlignment = Alignment.Center,
    ) { if (checked) DSIcon(DSGlyph.check) }
}
