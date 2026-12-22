package dev.opencode.mobile.platform

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import dev.opencode.mobile.ProductAnalytics
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.ui.components.OpenCodeSnackbarHost
import dev.opencode.mobile.ui.components.OpenCodeSnackbarMessage

/**
 * The one way a screen hands something to the system: a link, a settings screen, a share sheet.
 * It never throws when no app takes it; it tells the user and returns the result (#1229).
 * Read it with `LocalExternalOpener.current`.
 */
@Stable
interface ExternalOpener {
    /**
     * Opens [target]. When nothing opens it, a snackbar says so, with a Copy link action for a
     * link. [quiet] shows nothing, for a caller that recovers on its own; [offerCopy] false
     * drops the action, for a screen that already has a copy button next to the link.
     */
    fun open(
        target: ExternalTarget,
        quiet: Boolean = false,
        offerCopy: Boolean = true,
    ): ExternalLaunchResult

    /**
     * Runs [launch], an activity-result launcher's `launch` (a picker, a save dialog, a
     * permission prompt). When no app takes it, a snackbar says so unless [quiet].
     * Screens call this through [rememberGuardedLauncher].
     */
    fun launchForResult(
        quiet: Boolean = false,
        launch: () -> Unit,
    ): ExternalLaunchResult
}

/** What the user is told after a failed launch. [copyable] adds the Copy link action. */
internal data class ExternalOpenFeedback(
    @param:StringRes val message: Int,
    val copyable: String? = null,
)

/** The message for [result], or null when there is nothing to say. */
internal fun externalOpenFeedback(
    target: ExternalTarget,
    result: ExternalLaunchResult,
    offerCopy: Boolean = true,
): ExternalOpenFeedback? {
    val copyable =
        when (result) {
            ExternalLaunchResult.Opened, ExternalLaunchResult.Rejected -> return null
            is ExternalLaunchResult.NoHandler -> result.copyable
            is ExternalLaunchResult.Blocked -> result.copyable
        }.takeIf { offerCopy }
    return when (target) {
        ExternalTarget.AppSettings, ExternalTarget.AppNotificationSettings ->
            ExternalOpenFeedback(R.string.external_open_settings_failed)
        is ExternalTarget.Share -> ExternalOpenFeedback(R.string.external_open_no_app_action)
        is ExternalTarget.Web, is ExternalTarget.SystemLink, is ExternalTarget.StoreListing ->
            if (result is ExternalLaunchResult.Blocked) {
                ExternalOpenFeedback(R.string.external_open_link_blocked, copyable)
            } else {
                ExternalOpenFeedback(R.string.external_open_no_handler_link, copyable)
            }
    }
}

/** The message when an activity-result launch found no app, or null when it started. */
internal fun activityResultFeedback(result: ExternalLaunchResult): ExternalOpenFeedback? =
    when (result) {
        ExternalLaunchResult.Opened, ExternalLaunchResult.Rejected -> null
        is ExternalLaunchResult.NoHandler, is ExternalLaunchResult.Blocked -> ExternalOpenFeedback(R.string.external_open_no_app_action)
    }

/** Launches through [launcher] and keeps the one message [ExternalOpenFeedbackHost] shows. */
@Stable
internal class FeedbackExternalOpener(
    private val launcher: ExternalLauncher,
    private val copy: (String) -> Unit,
    private val onFailure: (ExternalLaunchFailure) -> Unit = ::reportExternalOpenFailure,
    /** Compose state is written on the main thread; a launch may come from another one. */
    private val onMain: (() -> Unit) -> Unit = ::onMainThread,
) : ExternalOpener {
    /** The message on screen. [shownCount] makes a repeat of the same message show again. */
    var feedback by mutableStateOf<ExternalOpenFeedback?>(null)
        private set
    var shownCount by mutableLongStateOf(0L)
        private set

    override fun open(
        target: ExternalTarget,
        quiet: Boolean,
        offerCopy: Boolean,
    ): ExternalLaunchResult {
        val result = launcher.open(target)
        if (!quiet) externalOpenFeedback(target, result, offerCopy)?.let(::show)
        return result
    }

    override fun launchForResult(
        quiet: Boolean,
        launch: () -> Unit,
    ): ExternalLaunchResult {
        val result = GuardedLaunch.run(onFailure, launch)
        if (!quiet) activityResultFeedback(result)?.let(::show)
        return result
    }

    fun show(message: ExternalOpenFeedback) {
        onMain {
            feedback = message
            shownCount += 1
        }
    }

    /** The snackbar's Copy link action. */
    fun copyLink() {
        feedback?.copyable?.let(copy)
    }

    fun dismissed() {
        feedback = null
    }
}

/** A launcher with no snackbar: outside [ProvideExternalOpener] (a preview, a screen under test) a launch still cannot crash. */
private class SilentExternalOpener(
    private val launcher: ExternalLauncher,
) : ExternalOpener {
    override fun open(
        target: ExternalTarget,
        quiet: Boolean,
        offerCopy: Boolean,
    ): ExternalLaunchResult = launcher.open(target)

    override fun launchForResult(
        quiet: Boolean,
        launch: () -> Unit,
    ): ExternalLaunchResult = GuardedLaunch.run(::reportExternalOpenFailure, launch)
}

private val LocalProvidedExternalOpener = staticCompositionLocalOf<ExternalOpener?> { null }

object LocalExternalOpener {
    /** The opener [ProvideExternalOpener] installed, or a silent guarded one outside it. */
    val current: ExternalOpener
        @Composable get() {
            LocalProvidedExternalOpener.current?.let { return it }
            val context = LocalContext.current
            return remember(context) { SilentExternalOpener(androidExternalLauncher(context, ::reportExternalOpenFailure)) }
        }
}

/**
 * A failed launch in the diagnostic log and, with the user's consent, product analytics. Both
 * get the kind and the reason only: never the link.
 */
internal fun reportExternalOpenFailure(failure: ExternalLaunchFailure) {
    DiagnosticLog.warning(DiagnosticLogArea.System, "external_open_failed kind=${failure.kind} reason=${failure.reason}")
    ProductAnalytics.logExternalOpenFailed(kind = failure.kind, reason = failure.reason)
}

/**
 * Installs the app's [ExternalOpener] for [content] and hosts its snackbar, above sheets and
 * full-screen covers. Compose's own link taps ([LocalUriHandler]) go the same way. Call it once,
 * at the activity's root; [launcher] is for tests.
 */
@Composable
fun ProvideExternalOpener(
    launcher: ExternalLauncher? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val opener =
        remember(context, launcher) {
            FeedbackExternalOpener(
                launcher = launcher ?: androidExternalLauncher(context, ::reportExternalOpenFailure),
                copy = { AppClipboard.copyText(context, it) },
            )
        }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalProvidedExternalOpener provides opener) {
            ProvideExternalUriHandler(content)
        }
        ExternalOpenFeedbackHost(opener)
    }
}

/**
 * Routes [LocalUriHandler] for [content] through the [ExternalOpener]. Every Compose root
 * re-provides the platform handler, including a ComposeView that shares a parent composition
 * (sheet overlays), so call this at each such root, like [ProvideGuardedClipboard].
 */
@Composable
fun ProvideExternalUriHandler(content: @Composable () -> Unit) {
    val opener = LocalExternalOpener.current
    val handler =
        remember(opener) {
            object : UriHandler {
                override fun openUri(uri: String) {
                    opener.open(ExternalTarget.Web(uri))
                }
            }
        }
    CompositionLocalProvider(LocalUriHandler provides handler, content = content)
}

/**
 * The opener's snackbar. Sheets and covers are views added to the window above the activity's
 * content, so the snackbar is a popup: its own window, above all of them. It exists only while
 * a message shows and never takes focus.
 */
@Composable
private fun ExternalOpenFeedbackHost(opener: FeedbackExternalOpener) {
    val feedback = opener.feedback ?: return
    val message =
        OpenCodeSnackbarMessage(
            text = stringResource(feedback.message),
            actionLabel = feedback.copyable?.let { stringResource(R.string.external_open_copy_link) },
            id = opener.shownCount,
        )
    // Read here: a popup window does not get the activity window's insets.
    val insets = WindowInsets.safeDrawing.union(WindowInsets.ime).asPaddingValues()
    Popup(alignment = Alignment.BottomCenter) {
        OpenCodeTheme {
            OpenCodeSnackbarHost(
                message = message,
                onDismissed = opener::dismissed,
                onAction = { opener.copyLink() },
                modifier = Modifier.padding(insets).widthIn(max = ExternalOpenFeedbackMaxWidth),
            )
        }
    }
}

/** Material's widest snackbar; on a tablet the message does not span the screen. */
private val ExternalOpenFeedbackMaxWidth = 600.dp
