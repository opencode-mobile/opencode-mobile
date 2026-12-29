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
import androidx.compose.ui.graphics.Color
import dev.opencode.designsystem.components.feedback.DSSnackbarHost
import dev.opencode.designsystem.components.feedback.DSSnackbarHostState
import dev.opencode.designsystem.components.feedback.DSSnackbarTone
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.DSScreenScaffoldFloatingEdge
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.layout.DSScreenScaffoldStartPlace
import dev.opencode.designsystem.components.layout.DSScreenScaffoldWashReach
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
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
                if (acted && action != null) host.show(demoNotice(action), time = NOTICE_TIME)
            }
    }

    /** The tap notice of something called [label]. */
    fun demo(label: String) = show(demoNotice(label))
}

/** What a tap notice says: the playground speaks, not the app. */
internal fun demoNotice(label: String): String = "$label · demo"

@Composable
internal fun rememberTapNotices(): TapNotices {
    val scope = rememberCoroutineScope()
    return remember(scope) { TapNotices(scope) }
}

internal val LocalTapNotices = staticCompositionLocalOf<TapNotices> { error("Only inside a SampleScaffold") }

/** What a tap does on something with no behaviour of its own: a notice with the [label] of what was tapped. */
@Composable
internal fun tapNotice(label: String): () -> Unit {
    val notices = LocalTapNotices.current
    return remember(notices, label) { { notices.demo(label) } }
}

/**
 * The Screen Scaffold of every sample screen, with its [notices] above the bars and buttons at the bottom. With
 * [noticesOver] something else shows them, over an overlay.
 */
@Composable
internal fun SampleScaffold(
    topBar: (@Composable () -> Unit)? = null,
    bottomBar: (@Composable () -> Unit)? = null,
    side: (@Composable () -> Unit)? = null,
    besideBar: (@Composable () -> Unit)? = null,
    floating: (@Composable () -> Unit)? = null,
    strip: (@Composable () -> Unit)? = null,
    scroll: ScrollState = rememberScrollState(),
    notices: TapNotices = rememberTapNotices(),
    noticesOver: Boolean = false,
    wash: Color? = null,
    placement: DSScreenScaffoldPlacement = DSScreenScaffoldPlacement.top,
    foot: (@Composable () -> Unit)? = null,
    floatingStart: (@Composable () -> Unit)? = null,
    floatingCenter: (@Composable () -> Unit)? = null,
    floatingBar: (@Composable () -> Unit)? = null,
    floatingTop: (@Composable () -> Unit)? = null,
    floatingEdge: DSScreenScaffoldFloatingEdge = DSScreenScaffoldFloatingEdge.inset,
    startPlace: DSScreenScaffoldStartPlace = DSScreenScaffoldStartPlace.corner,
    washReach: DSScreenScaffoldWashReach = DSScreenScaffoldWashReach.regular,
    look: DSScreenScaffoldLook? = null,
    scrolls: Boolean = true,
    content: @Composable ColumnScope.() -> Unit,
) = CompositionLocalProvider(LocalTapNotices provides notices) {
    DSScreenScaffold(
        topBar = topBar,
        bottomBar = bottomBar,
        side = side,
        besideBar = besideBar,
        floating = floating,
        strip = strip,
        message = { if (!noticesOver) DSSnackbarHost(notices.host) },
        wash = wash,
        placement = placement,
        foot = foot,
        scrolls = scrolls,
        scroll = scroll,
        floatingStart = floatingStart,
        floatingCenter = floatingCenter,
        floatingBar = floatingBar,
        floatingTop = floatingTop,
        floatingEdge = floatingEdge,
        look = look,
        washReach = washReach,
        startPlace = startPlace,
        content = content,
    )
}

/** Milliseconds a message stays: a tap notice, and one with a button. */
private const val NOTICE_TIME = 2500L
private const val ACTION_TIME = 5000L
