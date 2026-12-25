package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** The one message a sample screen shows at a time. A new one replaces the one showing. */
@Stable
internal class TapNotices(
    private val scope: CoroutineScope,
) {
    val host = DSSnackbarHostState()
    private var showing: Job? = null

    fun show(
        message: String,
        tone: DSSnackbarTone = DSSnackbarTone.neutral,
        action: String? = null,
    ) {
        showing?.cancel()
        showing =
            scope.launch {
                val acted = host.show(message, tone, action, time = if (action == null) NOTICE_TIME else ACTION_TIME)
                // The sample restores nothing; its button is one more thing to tap.
                if (acted && action != null) host.show(action, time = NOTICE_TIME)
            }
    }
}

@Composable
internal fun rememberTapNotices(): TapNotices {
    val scope = rememberCoroutineScope()
    return remember(scope) { TapNotices(scope) }
}

private val LocalTapNotices = staticCompositionLocalOf<TapNotices> { error("Only inside a SampleScaffold") }

/** What a tap does on something with no behaviour of its own: a notice with the [label] of what was tapped. */
@Composable
internal fun tapNotice(label: String): () -> Unit {
    val notices = LocalTapNotices.current
    return remember(notices, label) { { notices.show(label) } }
}

/**
 * The Screen Scaffold of every sample screen, with its [notices] above the bars and buttons at the bottom. With
 * [noticesOver] something else shows them, over an overlay.
 */
@Composable
internal fun SampleScaffold(
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    besideBar: (@Composable () -> Unit)? = null,
    floating: (@Composable () -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    notices: TapNotices = rememberTapNotices(),
    noticesOver: Boolean = false,
    content: @Composable ColumnScope.() -> Unit,
) = CompositionLocalProvider(LocalTapNotices provides notices) {
    DSScreenScaffold(
        topBar = topBar,
        bottomBar = bottomBar,
        besideBar = besideBar,
        floating = floating,
        message = { if (!noticesOver) DSSnackbarHost(notices.host) },
        scroll = scroll,
        content = content,
    )
}

/** Milliseconds a message stays: a tap notice, and one with a button. */
private const val NOTICE_TIME = 2500L
private const val ACTION_TIME = 5000L
