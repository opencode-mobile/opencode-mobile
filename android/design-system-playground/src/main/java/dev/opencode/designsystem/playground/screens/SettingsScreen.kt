package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupAxis
import dev.opencode.designsystem.components.actions.DSButtonGroupDistribution
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.inputs.DSCheckbox
import dev.opencode.designsystem.components.inputs.DSFormField
import dev.opencode.designsystem.components.inputs.DSFormFieldRequirement
import dev.opencode.designsystem.components.inputs.DSRadioGroup
import dev.opencode.designsystem.components.inputs.DSSelect
import dev.opencode.designsystem.components.inputs.DSSlider
import dev.opencode.designsystem.components.inputs.DSSliderKind
import dev.opencode.designsystem.components.inputs.DSStepper
import dev.opencode.designsystem.components.inputs.DSSwitch
import dev.opencode.designsystem.components.inputs.DSTextArea
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.overlays.DSDialog
import dev.opencode.designsystem.components.overlays.DSDialogKind
import dev.opencode.designsystem.components.overlays.DSOverlayAction
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.theme.DSTheme

@Composable
internal fun SettingsScreen(place: SampleScreenPlace) {
    val scroll = rememberScrollState()
    val notices = rememberTapNotices()
    var deleting by remember { mutableStateOf(false) }
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Settings",
                leading = DSTopBarLeading.back,
                onLeading = place.onBack,
                leadingLabel = "Back",
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
        notices = notices,
    ) {
        ScreenColumn {
            DSListGroup {
                row {
                    DSListItem(
                        title = "Sam Rivera",
                        subtitle = "sam@example.com",
                        lines = DSListItemLines.two,
                        leading = DSListItemLeading.avatar,
                        leadingContent = { DSAvatar("SR", size = DSAvatarSize.medium) },
                        trailing = DSListItemTrailing.chevron,
                        onClick = tapNotice("Sam Rivera"),
                    )
                }
            }
            WalkingPart()
            PacePart()
            MapStylePart()
            NotificationsPart()
            AboutPart()
            DSInlineNotice(
                title = "Location is off",
                body = "Turn it on to record walks.",
                tone = DSInlineNoticeTone.warning,
                action = DSInlineNoticeAction.link,
                actionLabel = "Open settings",
                onAction = tapNotice("Open settings"),
            )
            DSButtonGroup(
                buttons =
                    listOf(
                        DSButtonGroupItem("Sign out", tapNotice("Sign out"), DSButtonEmphasis.secondary),
                        DSButtonGroupItem("Delete account", { deleting = true }, DSButtonEmphasis.danger),
                    ),
                axis = DSButtonGroupAxis.stack,
                distribution = DSButtonGroupDistribution.fill,
            )
        }
    }
    ScreenPanels(place) {
        DeleteAccountDialog(deleting, { deleting = false }) {
            deleting = false
            notices.show("Delete")
        }
    }
}

@Composable
private fun DeleteAccountDialog(
    open: Boolean,
    onClose: () -> Unit,
    onDelete: () -> Unit,
) = DSDialog(
    open = open,
    onDismiss = onClose,
    title = "Delete your account?",
    body = "This cannot be undone.",
    actions =
        listOf(
            DSOverlayAction("Cancel", DSButtonEmphasis.secondary, onClose),
            DSOverlayAction("Delete", DSButtonEmphasis.danger, onDelete),
        ),
    kind = DSDialogKind.destructive,
)

@Composable
private fun WalkingPart() =
    Part("Walking") {
        DSListGroup {
            row {
                var metric by remember { mutableStateOf(true) }
                DSListItem(
                    title = "Units",
                    trailing = DSListItemTrailing.value,
                    trailingValue = if (metric) "Kilometres" else "Miles",
                    onClick = { metric = !metric },
                )
            }
            row { ToggleRow("Voice guidance", initial = true) }
            row { ToggleRow("Pause at crossings", initial = false) }
        }
    }

@Composable
private fun ToggleRow(
    title: String,
    initial: Boolean,
) {
    var on by remember { mutableStateOf(initial) }
    DSListItem(
        title = title,
        trailing = DSListItemTrailing.control,
        trailingContent = { DSSwitch(on, { on = it }, title) },
        checked = on,
        onClick = { on = !on },
    )
}

@Composable
private fun PacePart() {
    var pace by remember { mutableFloatStateOf(3f) }
    var stops by remember { mutableIntStateOf(4) }
    Part("Pace") {
        DSSlider(pace, { pace = it }, "Pace", range = 1f..5f, kind = DSSliderKind.stepped, steps = 5)
        Row(
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSStepper(stops, { stops = it }, 0..9, "Rest stops", "Fewer", "More")
            DSText("Rest stops", role = DSTextRole.caption, tone = DSTextTone.muted)
        }
    }
}

@Composable
private fun MapStylePart() {
    var picked by remember { mutableIntStateOf(0) }
    Part("Map style") {
        DSRadioGroup(listOf("Standard", "Satellite", "Terrain"), picked, { picked = it }, accessibilityLabel = "Map style")
    }
}

@Composable
private fun NotificationsPart() {
    var summary by remember { mutableStateOf(true) }
    var friends by remember { mutableStateOf(false) }
    // Null while only some route updates are on.
    var routes by remember { mutableStateOf<Boolean?>(null) }
    Part("Notifications") {
        Column {
            DSCheckbox(summary, { summary = it }, label = "Weekly summary")
            DSCheckbox(friends, { friends = it }, label = "Friend activity")
            DSCheckbox(routes == true, { routes = it }, label = "Route updates", indeterminate = routes == null)
        }
    }
}

@Composable
private fun AboutPart() {
    var area by remember { mutableStateOf("Riverside") }
    var about by remember { mutableStateOf("") }
    DSFormField("Home area") { DSSelect(listOf("Riverside", "Old town", "Hillside"), area, { area = it }) }
    DSFormField("About you", requirement = DSFormFieldRequirement.optional, requirementLabel = "Optional") {
        DSTextArea(about, { about = it }, placeholder = "Tell friends what you like to walk")
    }
}
