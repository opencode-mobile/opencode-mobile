package dev.opencode.mobile.ui.components

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import dev.opencode.designsystem.components.feedback.DSStatusLabel
import dev.opencode.designsystem.components.feedback.DSStatusLabelTone
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor

enum class OpenCodeSessionConnectionStatus(
    @param:StringRes val label: Int,
) {
    Live(R.string.live_updates_status_live),
    Connecting(R.string.live_updates_status_connecting),
    Offline(R.string.live_updates_status_offline),
    AuthFailed(R.string.live_updates_status_auth_failed),
}

/** "Live updates <status>", read by accessibility services. */
@Composable
internal fun OpenCodeSessionConnectionStatus.accessibilityLabel(): String =
    stringResource(R.string.live_updates_accessibility_label, stringResource(label))

/** A dot and a word for the connection. The Design System library draws it. */
@Composable
fun OpenCodeConnectionStatusLabel(
    status: OpenCodeSessionConnectionStatus,
    modifier: Modifier = Modifier,
) {
    val description = status.accessibilityLabel()
    DSStatusLabel(
        label = stringResource(status.label),
        modifier = modifier.semantics { contentDescription = description },
        tone = status.libraryTone,
        maxLines = 1,
    )
}

/** For a dot that stands apart from the word, as in the quiet title of a top bar. */
@Composable
internal fun OpenCodeSessionConnectionStatus.dotColor(): Color =
    when (this) {
        OpenCodeSessionConnectionStatus.Live -> openCodeColor("success")
        OpenCodeSessionConnectionStatus.Connecting -> openCodeColor("warning")
        OpenCodeSessionConnectionStatus.Offline,
        OpenCodeSessionConnectionStatus.AuthFailed,
        -> openCodeColor("error")
    }

private val OpenCodeSessionConnectionStatus.libraryTone: DSStatusLabelTone
    get() =
        when (this) {
            OpenCodeSessionConnectionStatus.Live -> DSStatusLabelTone.success
            OpenCodeSessionConnectionStatus.Connecting -> DSStatusLabelTone.warning
            OpenCodeSessionConnectionStatus.Offline,
            OpenCodeSessionConnectionStatus.AuthFailed,
            -> DSStatusLabelTone.danger
        }
