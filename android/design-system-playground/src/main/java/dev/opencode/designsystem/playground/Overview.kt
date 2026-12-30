package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSSnackbar
import dev.opencode.designsystem.components.feedback.DSSnackbarAction
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.inputs.DSSegment
import dev.opencode.designsystem.components.inputs.DSSegmentedControl
import dev.opencode.designsystem.components.inputs.DSSegmentedControlWidth
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.inputs.DSTextInputKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.theme.DSTheme

/** Compare's fixed list, the same ten parts in every playground. The caller spaces them. */
@Composable
internal fun Overview() {
    Row(Modifier.keptInView(), Arrangement.spacedBy(DSTheme.space.sm)) {
        DSButton("Continue", {})
        DSButton("Cancel", {}, emphasis = DSButtonEmphasis.secondary)
    }
    OverviewInputs()
    DSListGroup(Modifier.keptInView()) {
        row {
            DSListItem(
                title = "Harbour and back",
                subtitle = "4.2 km · 52 min",
                lines = DSListItemLines.two,
                trailing = DSListItemTrailing.chevron,
                onClick = {},
            )
        }
        row {
            var on by rememberSaveable { mutableStateOf(true) }
            DSListItem(
                title = "Notifications",
                trailing = DSListItemTrailing.control,
                trailingContent = { DSSwitch(on, { on = it }, "Notifications") },
                checked = on,
                onClick = { on = !on },
            )
        }
    }
    DSCard("Morning loop", Modifier.keptInView(), body = "A flat walk along the river.", actions = {
        DSButton("Start", {}, size = DSButtonSize.compact)
    })
    Row(Modifier.keptInView(), Arrangement.spacedBy(DSTheme.space.xs)) {
        DSTag("Draft")
        DSTag("Done", tone = DSTagTone.success)
        DSTag("Late", tone = DSTagTone.danger)
    }
    DSSnackbar("Route saved", Modifier.keptInView(), action = DSSnackbarAction.button, actionLabel = "Undo")
}

@Composable
private fun OverviewInputs() {
    var email by rememberSaveable { mutableStateOf("robin@example.com") }
    var query by rememberSaveable { mutableStateOf("") }
    var on by rememberSaveable { mutableStateOf(true) }
    var checked by rememberSaveable { mutableStateOf(true) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var period by rememberSaveable { mutableIntStateOf(1) }
    DSFormField("Email", Modifier.keptInView()) { DSTextInput(email, { email = it }, kind = DSTextInputKind.email) }
    DSSearchField(query, { query = it }, "Clear", Modifier.keptInView(), placeholder = "Search routes")
    Row(Modifier.keptInView(), Arrangement.spacedBy(DSTheme.space.lg), Alignment.CenterVertically) {
        DSSwitch(on, { on = it }, "Alerts")
        DSCheckbox(checked, { checked = it }, accessibilityLabel = "Dog friendly")
        DSRadioGroup(listOf(""), 0, {}, accessibilityLabel = "Step free")
    }
    DSChips(
        items = listOf("All", "Nearby", "Saved").map { DSChip(it) },
        modifier = Modifier.keptInView(),
        selected = setOf(filter),
        onSelectedChange = { filter = it.first() },
        layout = DSChipsLayout.wrap,
        accessibilityLabel = "Filter",
    )
    DSSegmentedControl(
        segments = listOf("Day", "Week", "Month").map { DSSegment(it) },
        selected = period,
        onSelect = { period = it },
        modifier = Modifier.keptInView(),
        width = DSSegmentedControlWidth.fill,
        accessibilityLabel = "Period",
    )
}
