package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.feedback.DSProgressBar
import dev.opencode.designsystem.components.feedback.DSProgressBarKind
import dev.opencode.designsystem.components.feedback.DSProgressBarTone
import dev.opencode.designsystem.components.feedback.DSProgressRing
import dev.opencode.designsystem.components.feedback.DSProgressRingSize
import dev.opencode.designsystem.components.feedback.DSSnackbar
import dev.opencode.designsystem.components.feedback.DSSnackbarAction
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.feedback.DSSpinner
import dev.opencode.designsystem.components.feedback.DSSpinnerSize
import dev.opencode.designsystem.components.feedback.DSSpinnerTone
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.playground.SpecimenRow
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

val FeedbackPages: PageMap =
    mapOf(
        "spinner" to { SpinnerSpecimens() },
        "progressBar" to { ProgressBarSpecimens() },
        "progressRing" to { ProgressRingSpecimens() },
        "inlineNotice" to { InlineNoticeSpecimens() },
        "banner" to { BannerSpecimens() },
        "snackbar" to { SnackbarSpecimens() },
        "emptyState" to { EmptyStateSpecimens() },
        "statusLabel" to { StatusLabelSpecimens() },
    )

@Composable
private fun SpinnerSpecimens() {
    Section("Size") {
        SpecimenRow { DSSpinnerSize.entries.forEach { size -> Specimen(size.name) { DSSpinner(size = size) } } }
    }
    Section("Tone") {
        SpecimenRow {
            (DSSpinnerTone.entries - DSSpinnerTone.inverse).forEach { tone ->
                Specimen(tone.name) { DSSpinner(size = DSSpinnerSize.large, tone = tone) }
            }
            Specimen(DSSpinnerTone.inverse.name) {
                DSSurface(level = DSSurfaceLevel.inverse) {
                    DSSpinner(Modifier.padding(DSTheme.space.sm), DSSpinnerSize.large, DSSpinnerTone.inverse)
                }
            }
        }
    }
}

@Composable
private fun ProgressBarSpecimens() {
    Section("Tone") {
        DSProgressBarTone.entries.forEach { tone ->
            Specimen(tone.name) { DSProgressBar(0.64f, tone = tone, accessibilityLabel = "Upload") }
        }
    }
    Section("Kind and state") {
        Specimen("indeterminate") {
            DSProgressBar(0f, kind = DSProgressBarKind.indeterminate, accessibilityLabel = "Upload")
        }
        Specimen("complete") { DSProgressBar(0.64f, complete = true, accessibilityLabel = "Upload") }
    }
    Section("Value") {
        var value by remember { mutableFloatStateOf(0.08f) }
        DSProgressBar(value, accessibilityLabel = "Upload")
        SpecimenRow {
            listOf(0f, 0.08f, 0.5f, 1f).forEach { step ->
                DSButton(
                    "${(step * 100).roundToInt()}%",
                    { value = step },
                    emphasis = DSButtonEmphasis.secondary,
                    size = DSButtonSize.compact,
                )
            }
        }
    }
}

@Composable
private fun ProgressRingSpecimens() {
    Section("Size") {
        SpecimenRow { DSProgressRingSize.entries.forEach { size -> Specimen(size.name) { DSProgressRing(0.64f, "Synced", size = size) } } }
    }
    Section("Complete") {
        SpecimenRow {
            DSProgressRingSize.entries.forEach { size ->
                Specimen(size.name) { DSProgressRing(1f, "Synced", size = size, complete = true) }
            }
        }
    }
    Section("Value") {
        SpecimenRow { listOf(0f, 0.08f, 0.5f, 1f).forEach { DSProgressRing(it, "Synced") } }
    }
}

@Composable
private fun InlineNoticeSpecimens() {
    Section("Tone") {
        DSInlineNotice("Backup finished", body = "Twelve photos were added to the album.")
        DSInlineNotice("Trip saved", body = "Find it under your trips.", tone = DSInlineNoticeTone.success)
        DSInlineNotice("Storage is almost full", body = "Remove old files to keep saving.", tone = DSInlineNoticeTone.warning)
        DSInlineNotice("Upload failed", body = "Check the connection and try again.", tone = DSInlineNoticeTone.danger)
        DSInlineNotice("Quiet hours are on", body = "Alerts start again at eight.", tone = DSInlineNoticeTone.neutral)
    }
    Section("Action") {
        Specimen(DSInlineNoticeAction.link.name) {
            DSInlineNotice(
                title = "Backup finished",
                body = "Twelve photos were added to the album.",
                action = DSInlineNoticeAction.link,
                actionLabel = "Show album",
            )
        }
        Dismissable(DSInlineNoticeAction.dismiss.name) { dismiss ->
            DSInlineNotice(
                title = "Storage is almost full",
                body = "Remove old files to keep saving.",
                tone = DSInlineNoticeTone.warning,
                action = DSInlineNoticeAction.dismiss,
                actionLabel = "Dismiss",
                onAction = dismiss,
            )
        }
    }
    Section("Own icon, title only") { DSInlineNotice("The pier opens at nine", glyph = DSGlyph.clock) }
}

@Composable
private fun BannerSpecimens() {
    Section("Tone") {
        DSBanner("A new version is ready to install.")
        DSBanner("Back online.", tone = DSBannerTone.success)
        DSBanner("The connection is slow.", tone = DSBannerTone.warning)
        DSBanner("You are offline. Changes are saved on this device.", tone = DSBannerTone.danger)
        DSBanner("Quiet hours are on.", tone = DSBannerTone.neutral)
    }
    Section("Action") {
        Specimen(DSBannerAction.button.name) {
            DSBanner("A new version is ready to install.", action = DSBannerAction.button, actionLabel = "Update")
        }
        Dismissable(DSBannerAction.dismiss.name) { dismiss ->
            DSBanner(
                message = "You are offline. Changes are saved on this device.",
                tone = DSBannerTone.danger,
                action = DSBannerAction.dismiss,
                actionLabel = "Dismiss",
                onAction = dismiss,
            )
        }
    }
}

/** A message its own button takes away, and a way to get it back. */
@Composable
private fun Dismissable(
    name: String,
    message: @Composable (dismiss: () -> Unit) -> Unit,
) {
    var shown by remember { mutableStateOf(true) }
    Specimen(name) {
        if (shown) {
            message { shown = false }
        } else {
            DSButton("Show again", { shown = true }, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
        }
    }
}

@Composable
private fun SnackbarSpecimens() {
    Section("Tone and action") {
        Specimen("neutral, button") {
            DSSnackbar("Moved to the archive", action = DSSnackbarAction.button, actionLabel = "Undo")
        }
        Specimen("success") { DSSnackbar("Link copied", tone = DSSnackbarTone.success) }
        Specimen("danger, button") {
            DSSnackbar("Could not save", tone = DSSnackbarTone.danger, action = DSSnackbarAction.button, actionLabel = "Retry")
        }
        Specimen("long message") {
            DSSnackbar(
                message = "The map of the old town is ready to use without a connection",
                action = DSSnackbarAction.button,
                actionLabel = "Open",
            )
        }
    }
    Section("State") {
        DSSnackbarState.entries.forEach { state ->
            Specimen(state.name) {
                // Room for how far down the bar is drawn at the ends of its movement.
                val room = if (state == DSSnackbarState.shown) DSTheme.space.none else DSTheme.size.controlMd
                DSSnackbar("Moved to the archive", Modifier.padding(bottom = room), state = state)
            }
        }
    }
    Section("Over a screen", "It goes away by itself. A second message waits for the first.") { LiveSnackbars() }
}

@Composable
private fun LiveSnackbars() {
    val host = remember { DSSnackbarHostState() }
    val scope = rememberCoroutineScope()
    var archived by remember { mutableStateOf(false) }
    DSSurface(Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(DSTheme.space.lg).padding(bottom = DSTheme.size.controlLg * 2),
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
private fun EmptyStateSpecimens() {
    Section(DSEmptyStateKind.empty.name) {
        DSEmptyState("Nothing here yet", body = "Trips you save show up in this list.", actionLabel = "Add a trip")
    }
    Section(DSEmptyStateKind.error.name) {
        DSEmptyState(
            title = "Could not load trips",
            body = "The list did not arrive. Check the connection and try again.",
            kind = DSEmptyStateKind.error,
            actionLabel = "Try again",
        )
    }
    Section(DSEmptyStateKind.noResults.name) {
        DSEmptyState(
            title = "No matches",
            body = "Try a shorter word or remove a filter.",
            kind = DSEmptyStateKind.noResults,
            actionLabel = "Clear search",
        )
    }
}

@Composable
private fun StatusLabelSpecimens() {
    val labels =
        mapOf(
            DSStatusLabelTone.neutral to "Paused",
            DSStatusLabelTone.success to "Connected",
            DSStatusLabelTone.warning to "Slow connection",
            DSStatusLabelTone.danger to "Offline",
            DSStatusLabelTone.working to "Connecting",
        )
    Section("Tone") {
        SpecimenRow { labels.forEach { (tone, label) -> Specimen(tone.name) { DSStatusLabel(label, tone = tone) } } }
    }
}
