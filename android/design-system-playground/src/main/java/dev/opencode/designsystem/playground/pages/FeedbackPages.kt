package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.feedback.DSBanner
import dev.opencode.designsystem.components.feedback.DSBannerAction
import dev.opencode.designsystem.components.feedback.DSBannerTone
import dev.opencode.designsystem.components.feedback.DSEmptyState
import dev.opencode.designsystem.components.feedback.DSEmptyStateKind
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSProgressBar
import dev.opencode.designsystem.components.feedback.DSProgressBarKind
import dev.opencode.designsystem.components.feedback.DSProgressRing
import dev.opencode.designsystem.components.feedback.DSProgressRingKind
import dev.opencode.designsystem.components.feedback.DSProgressRingTone
import dev.opencode.designsystem.components.feedback.DSSnackbar
import dev.opencode.designsystem.components.feedback.DSSnackbarAction
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenProps
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val wide: (SpecimenProps) -> Boolean = { true }

val FeedbackPages: PageMap =
    mapOf(
        "spinner" to
            ComponentSample(settings = { SpinnerSettings() }) {
                DSSpinner(size = it.variant("size"), tone = it.variant("tone"), accessibilityLabel = "Loading")
            },
        "progressBar" to
            ComponentSample(wide, extra = { BarValues() }, settings = { BarSettings() }) {
                DSProgressBar(
                    value = 0.64f,
                    kind = it.variant("kind"),
                    tone = it.variant("tone"),
                    complete = it.state == "complete",
                    accessibilityLabel = "Upload",
                )
            },
        "progressRing" to
            ComponentSample(extra = { SmallRings() }, settings = { RingSettings() }) {
                DSProgressRing(
                    value = 0.64f,
                    label = "Synced",
                    size = it.variant("size"),
                    complete = it.state == "complete",
                    kind = it.variant("kind"),
                    tone = it.variant("tone"),
                )
            },
        "inlineNotice" to
            ComponentSample(wide, extra = {
                Notices()
            }, settings = { NoticeSettings() }) { SampleNotice(it.variant("tone"), it.variant("action"), it.variant("emphasis")) },
        "banner" to ComponentSample(wide) { SampleBanner(it.variant("tone"), it.variant("action")) },
        "snackbar" to
            ComponentSample(
                state = "shown",
                extra = { OverAScreen() },
                settings = {
                    SettingSection("snackbar", "material") {
                        DSSnackbar("Moved to the archive", action = DSSnackbarAction.button, actionLabel = "Undo")
                    }
                },
            ) {
                // Room for how far down the bar is drawn at the ends of its movement.
                val room = if (it.state == "shown") DSTheme.space.none else DSTheme.size.controlMd
                DSSnackbar(
                    message = "Moved to the archive",
                    modifier = Modifier.padding(bottom = room),
                    tone = it.variant("tone"),
                    action = it.variant("action"),
                    actionLabel = "Undo",
                    state = DSSnackbarState.valueOf(it.state),
                )
            },
        "emptyState" to
            ComponentSample(wide, extra = { TwoActions() }, settings = { EmptySettings() }) { SampleEmptyState(it.variant("kind")) },
        "statusLabel" to
            ComponentSample(
                settings = { SettingSection("statusLabel", "color") { DSStatusLabel("Connected", tone = DSStatusLabelTone.success) } },
            ) {
                val tone = it.variant<DSStatusLabelTone>("tone")
                DSStatusLabel(statusWords.getValue(tone), tone = tone)
            },
    )

private val statusWords =
    mapOf(
        DSStatusLabelTone.neutral to "Paused",
        DSStatusLabelTone.success to "Connected",
        DSStatusLabelTone.warning to "Slow connection",
        DSStatusLabelTone.danger to "Offline",
        DSStatusLabelTone.working to "Connecting",
    )

@Composable
private fun SmallRings() =
    Block("diameter: 20, decorative") {
        SpecimenRow {
            DSProgressRingKind.entries.forEach { kind ->
                Specimen(kind.name) {
                    DSProgressRing(0.3f, "Packed", kind = kind, tone = DSProgressRingTone.text, diameter = 20.dp, decorative = true)
                }
            }
        }
    }

@Composable
private fun RingSettings() = SettingSection("progressRing", "trackColor") { DSProgressRing(0.64f, "Synced") }

@Composable
private fun BarValues() =
    Block("value") {
        listOf(0f, 0.08f, 0.5f, 1f).forEach { value ->
            WideSpecimen("${(value * 100).roundToInt()}%") { DSProgressBar(value, accessibilityLabel = "Upload") }
        }
    }

@Composable
private fun SampleNotice(
    tone: DSInlineNoticeTone,
    action: DSInlineNoticeAction,
    emphasis: DSInlineNoticeEmphasis = DSInlineNoticeEmphasis.soft,
) = Dismissable { dismiss ->
    DSInlineNotice(
        title = "Backup finished",
        body = "Twelve photos were added to the album.",
        emphasis = emphasis,
        tone = tone,
        action = action,
        actionLabel = if (action == DSInlineNoticeAction.dismiss) "Dismiss" else "Show album",
        onAction = { if (action == DSInlineNoticeAction.dismiss) dismiss() },
    )
}

@Composable
private fun Notices() {
    Block("emphasis: solid") {
        WideSpecimen("with a button") {
            Dismissable { dismiss ->
                DSInlineNotice(
                    title = "Upload failed",
                    body = "Check the connection and try again.",
                    tone = DSInlineNoticeTone.danger,
                    emphasis = DSInlineNoticeEmphasis.solid,
                    action = DSInlineNoticeAction.button,
                    actionLabel = "Try again",
                    dismissible = true,
                    dismissLabel = "Dismiss",
                    onDismiss = dismiss,
                )
            }
        }
        WideSpecimen("with a link") {
            DSInlineNotice(
                title = "Backup finished",
                body = "Twelve photos were added to the album.",
                tone = DSInlineNoticeTone.neutral,
                emphasis = DSInlineNoticeEmphasis.solid,
                action = DSInlineNoticeAction.link,
                actionLabel = "Show album",
            )
        }
    }
    Block("dismissible") {
        WideSpecimen("with a link") {
            Dismissable { dismiss ->
                DSInlineNotice(
                    title = "Backup finished",
                    body = "Twelve photos were added to the album.",
                    action = DSInlineNoticeAction.link,
                    actionLabel = "Show album",
                    dismissible = true,
                    dismissLabel = "Dismiss",
                    onDismiss = dismiss,
                )
            }
        }
        WideSpecimen("with a button") {
            Dismissable { dismiss ->
                DSInlineNotice(
                    title = "Storage is almost full",
                    body = "Remove old files to keep saving.",
                    tone = DSInlineNoticeTone.warning,
                    action = DSInlineNoticeAction.button,
                    actionLabel = "Clean up",
                    dismissible = true,
                    dismissLabel = "Dismiss",
                    onDismiss = dismiss,
                )
            }
        }
    }
    Block("media") {
        Dismissable { dismiss ->
            DSInlineNotice(
                title = null,
                body = "See which friends are already here.",
                tone = DSInlineNoticeTone.neutral,
                action = DSInlineNoticeAction.link,
                actionLabel = "Look them up",
                dismissible = true,
                dismissLabel = "Dismiss",
                onDismiss = dismiss,
                media = DSSamplePicture.all[4],
            )
        }
    }
}

@Composable
private fun SampleBanner(
    tone: DSBannerTone,
    action: DSBannerAction,
) = Dismissable { dismiss ->
    DSBanner(
        message = "A new version is ready to install.",
        tone = tone,
        action = action,
        actionLabel = if (action == DSBannerAction.dismiss) "Dismiss" else "Update",
        onAction = { if (action == DSBannerAction.dismiss) dismiss() },
    )
}

/** A message its own button takes away, and a way to get it back. */
@Composable
private fun Dismissable(message: @Composable (dismiss: () -> Unit) -> Unit) {
    var shown by rememberSaveable { mutableStateOf(true) }
    if (shown) {
        message { shown = false }
    } else {
        DSButton("Show again", { shown = true }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
    }
}

/** It goes away by itself, and a second message waits for the first. */
@Composable
private fun OverAScreen() = Block("over a screen") { LiveSnackbars() }

@Composable
private fun SampleEmptyState(kind: DSEmptyStateKind) {
    val (title, body, action) =
        when (kind) {
            DSEmptyStateKind.empty -> Triple("Nothing here yet", "Trips you save show up in this list.", "Add a trip")
            DSEmptyStateKind.error ->
                Triple("Could not load trips", "The list did not arrive. Check the connection and try again.", "Try again")
            DSEmptyStateKind.noResults -> Triple("No matches", "Try a shorter word or remove a filter.", "Clear search")
        }
    DSEmptyState(title, body = body, kind = kind, actionLabel = action)
}

@Composable
private fun LiveSnackbars() {
    val host = remember { DSSnackbarHostState() }
    val scope = rememberCoroutineScope()
    var archived by rememberSaveable { mutableStateOf(false) }
    DSSurface(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(bottom = DSTheme.size.controlLg * 2),
            verticalArrangement = Arrangement.spacedBy(DSTheme.space.md),
        ) {
            DSText(if (archived) "Lighthouse is in the archive" else "Lighthouse")
            DSButton(
                label = "Archive",
                onClick = {
                    scope.launch {
                        archived = true
                        if (host.show("Moved to the archive", actionLabel = "Undo")) archived = false
                    }
                },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
            )
            DSButton(
                label = "Copy link",
                onClick = { scope.launch { host.show("Link copied", DSSnackbarTone.success) } },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
            )
        }
        DSSnackbarHost(host, Modifier.align(Alignment.BottomCenter).padding(DSTheme.space.lg))
    }
}

@Composable
private fun SpinnerSettings() {
    SettingSection("spinner", "kind") { DSSpinner(size = DSSpinnerSize.xl) }
    SettingSection("spinner", "track") { DSSpinner(size = DSSpinnerSize.xl) }
}

@Composable
private fun BarSettings() {
    SettingSection("progressBar", "color") { DSProgressBar(0.64f) }
    SettingSection("progressBar", "segment") { DSProgressBar(0f, kind = DSProgressBarKind.indeterminate) }
    SettingSection("progressBar", "travel") { DSProgressBar(0f, kind = DSProgressBarKind.indeterminate) }
}

@Composable
private fun NoticeSettings() {
    val notice: @Composable () -> Unit = {
        DSInlineNotice(
            title = null,
            body = "The connection was lost.",
            tone = DSInlineNoticeTone.danger,
            action = DSInlineNoticeAction.link,
            actionLabel = "Try again",
        )
    }
    SettingSection("inlineNotice", "actionPlace", content = notice)
    SettingSection("inlineNotice", "bodyColor", content = notice)
}

@Composable
private fun TwoActions() =
    Block("two actions") {
        DSEmptyState("No trips yet", body = "Plan the first one.", actionLabel = "Plan a trip", secondaryAction = "Look around")
    }

@Composable
private fun EmptySettings() {
    SettingSection("emptyState", "actionWidth") { DSEmptyState("No trips yet", body = "Plan the first one.", actionLabel = "Plan a trip") }
    SettingSection("emptyState", "bodyWidth") {
        DSEmptyState("No trips yet", body = "Plan the first one, and it is here on every device you use, with its tickets and its notes.")
    }
}
