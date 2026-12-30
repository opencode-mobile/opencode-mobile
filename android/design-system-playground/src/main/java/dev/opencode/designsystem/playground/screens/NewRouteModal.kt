package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSInputChips
import dev.opencode.designsystem.components.inputs.DSPicker
import dev.opencode.designsystem.components.inputs.DSPickerKind
import dev.opencode.designsystem.components.inputs.DSPickerOption
import dev.opencode.designsystem.components.inputs.DSTextInput
import dev.opencode.designsystem.components.overlays.DSModal
import dev.opencode.designsystem.components.overlays.DSOverlayAction

private val paces =
    listOf(
        DSPickerOption("Easy", "Plenty of stops"),
        DSPickerOption("Steady", "About four kilometres an hour"),
        DSPickerOption("Brisk", "Few stops"),
    )
private val lengths = listOf("30 min", "45 min", "1 hour", "1 h 30 min", "2 hours", "3 hours", "Half a day").map { DSPickerOption(it) }

/** The form of a new route, over the Routes tab. */
@Composable
internal fun NewRouteModal(
    open: Boolean,
    onClose: () -> Unit,
    onCreate: () -> Unit,
) = DSModal(
    open = open,
    onDismiss = onClose,
    title = "New route",
    leadingLabel = "Close",
    actions = listOf(DSOverlayAction("Create route", onClick = onCreate)),
) {
    var name by sample("routeName") { "" }
    var friends by sample("routeFriends") { listOf(DSChip("Alma"), DSChip("Mika")) }
    var friend by sample("routeFriend") { "" }
    var pace by sample("routePace") { 1 }
    var length by sample("routeLength") { 2 }
    ScreenColumn {
        DSFormField("Name") { DSTextInput(name, { name = it }, placeholder = "Sunday loop") }
        DSFormField("Friends", requirement = DSFormFieldRequirement.optional, requirementLabel = "Optional") {
            DSInputChips(
                tokens = friends,
                onTokensChange = { friends = it },
                value = friend,
                onValueChange = { friend = it },
                removeLabel = { "Remove $it" },
                placeholder = "Add a friend",
            )
        }
        Part("Pace") { DSPicker(paces, pace, { pace = it }, "Pace") }
        Part("Length") { DSPicker(lengths, length, { length = it }, "Length", kind = DSPickerKind.wheel) }
    }
}
