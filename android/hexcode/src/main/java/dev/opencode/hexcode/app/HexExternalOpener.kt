package dev.opencode.hexcode.app

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Handler
import android.os.Looper
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.opencode.hexcode.R
import dev.opencode.hexcode.designsystem.components.HexToastHost
import dev.opencode.hexcode.designsystem.components.HexToastMessage
import dev.opencode.hexcode.designsystem.components.HexToastTone
import dev.opencode.mobile.domain.diagnostic.DiagnosticLog
import dev.opencode.mobile.domain.diagnostic.DiagnosticLogArea
import dev.opencode.mobile.platform.ExternalLaunchFailure
import dev.opencode.mobile.platform.ExternalLaunchResult
import dev.opencode.mobile.platform.ExternalLauncher
import dev.opencode.mobile.platform.ExternalTarget
import dev.opencode.mobile.platform.GuardedLaunch
import dev.opencode.mobile.platform.androidExternalLauncher

/**
 * The one way a Hex Code screen hands something to the system: a link, a settings screen, a share sheet. It never
 * throws when no app takes it; it shows a toast and returns the result. Read it with `LocalHexExternalOpener.current`.
 */
@Stable
interface HexExternalOpener {
    /** Opens [target]. When nothing opens it, a toast says so, with Copy link for a link. [quiet] shows nothing. */
    fun open(
        target: ExternalTarget,
        quiet: Boolean = false,
    ): ExternalLaunchResult

    /**
     * Runs [launch], an activity-result launcher's `launch` (a picker, the camera, a permission prompt). When no app
     * takes it, a toast says so unless [quiet]. Screens call this through [rememberHexGuardedLauncher].
     */
    fun launchForResult(
        quiet: Boolean = false,
        launch: () -> Unit,
    ): ExternalLaunchResult
}

/** What the user is told after a failed launch. [copyable] adds the Copy link button. */
internal data class HexExternalOpenFeedback(
    @param:StringRes val title: Int,
    val copyable: String? = null,
)

/** The toast for [result], or null when there is nothing to say. */
internal fun hexExternalOpenFeedback(
    target: ExternalTarget,
    result: ExternalLaunchResult,
): HexExternalOpenFeedback? {
    val copyable =
        when (result) {
            ExternalLaunchResult.Opened, ExternalLaunchResult.Rejected -> return null
            is ExternalLaunchResult.NoHandler -> result.copyable
            is ExternalLaunchResult.Blocked -> result.copyable
        }
    return when (target) {
        ExternalTarget.AppSettings, ExternalTarget.AppNotificationSettings ->
            HexExternalOpenFeedback(R.string.external_settings_failed)
        is ExternalTarget.Share -> HexExternalOpenFeedback(R.string.external_no_app_action)
        is ExternalTarget.Web, is ExternalTarget.SystemLink, is ExternalTarget.StoreListing ->
            if (result is ExternalLaunchResult.Blocked) {
                HexExternalOpenFeedback(R.string.external_link_blocked, copyable)
            } else {
                HexExternalOpenFeedback(R.string.external_no_handler_link, copyable)
            }
    }
}

/** The toast when an activity-result launch found no app, or null when it started. */
internal fun hexActivityResultFeedback(result: ExternalLaunchResult): HexExternalOpenFeedback? =
    when (result) {
        ExternalLaunchResult.Opened, ExternalLaunchResult.Rejected -> null
        is ExternalLaunchResult.NoHandler, is ExternalLaunchResult.Blocked -> HexExternalOpenFeedback(R.string.external_no_app_action)
    }

/** Launches through [launcher] and keeps the one toast [ProvideHexExternalOpener] shows. */
@Stable
internal class ToastHexExternalOpener(
    private val launcher: ExternalLauncher,
    private val copy: (String) -> Unit,
    private val onFailure: (ExternalLaunchFailure) -> Unit = ::reportHexExternalOpenFailure,
    /** Compose state is written on the main thread; a launch may come from another one. */
    private val onMain: (() -> Unit) -> Unit = ::onMainThread,
) : HexExternalOpener {
    /** The toast on screen. [shownCount] makes a repeat of the same one show again. */
    var feedback by mutableStateOf<HexExternalOpenFeedback?>(null)
        private set
    var shownCount by mutableLongStateOf(0L)
        private set

    override fun open(
        target: ExternalTarget,
        quiet: Boolean,
    ): ExternalLaunchResult {
        val result = launcher.open(target)
        if (!quiet) hexExternalOpenFeedback(target, result)?.let(::show)
        return result
    }

    override fun launchForResult(
        quiet: Boolean,
        launch: () -> Unit,
    ): ExternalLaunchResult {
        val result = GuardedLaunch.run(onFailure, launch)
        if (!quiet) hexActivityResultFeedback(result)?.let(::show)
        return result
    }

    private fun show(message: HexExternalOpenFeedback) {
        onMain {
            feedback = message
            shownCount += 1
        }
    }

    /** The toast's Copy link button. */
    fun copyLink() {
        feedback?.copyable?.let(copy)
    }

    fun dismissed() {
        feedback = null
    }
}

/** A launcher with no toast: outside [ProvideHexExternalOpener] (a preview, the gallery) a launch still cannot crash. */
private class SilentHexExternalOpener(
    private val launcher: ExternalLauncher,
) : HexExternalOpener {
    override fun open(
        target: ExternalTarget,
        quiet: Boolean,
    ): ExternalLaunchResult = launcher.open(target)

    override fun launchForResult(
        quiet: Boolean,
        launch: () -> Unit,
    ): ExternalLaunchResult = GuardedLaunch.run(::reportHexExternalOpenFailure, launch)
}

private val LocalProvidedHexExternalOpener = staticCompositionLocalOf<HexExternalOpener?> { null }

object LocalHexExternalOpener {
    /** The opener [ProvideHexExternalOpener] installed, or a silent guarded one outside it. */
    val current: HexExternalOpener
        @Composable get() {
            LocalProvidedHexExternalOpener.current?.let { return it }
            val context = LocalContext.current
            return remember(context) { SilentHexExternalOpener(androidExternalLauncher(context, ::reportHexExternalOpenFailure)) }
        }
}

/** A failed launch in the diagnostic log: the kind and the reason only, never the link. */
internal fun reportHexExternalOpenFailure(failure: ExternalLaunchFailure) {
    DiagnosticLog.warning(DiagnosticLogArea.System, "external_open_failed kind=${failure.kind} reason=${failure.reason}")
}

/**
 * Installs Hex Code's [HexExternalOpener] for [content] and shows its toast over everything, under the status bar.
 * Call it once, inside the theme at the activity's root; [launcher] is for tests.
 */
@Composable
fun ProvideHexExternalOpener(
    launcher: ExternalLauncher? = null,
    content: @Composable () -> Unit,
) {
    val context = LocalContext.current
    val opener =
        remember(context, launcher) {
            ToastHexExternalOpener(
                launcher = launcher ?: androidExternalLauncher(context, ::reportHexExternalOpenFailure),
                copy = { link ->
                    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("", link))
                },
            )
        }
    Box(Modifier.fillMaxSize()) {
        CompositionLocalProvider(LocalProvidedHexExternalOpener provides opener, content = content)
        val feedback = opener.feedback
        HexToastHost(
            message =
                feedback?.let {
                    HexToastMessage(
                        title = stringResource(it.title),
                        tone = HexToastTone.Info,
                        actionLabel = it.copyable?.let { stringResource(R.string.external_copy_link) },
                        id = opener.shownCount,
                    )
                },
            onDismissed = opener::dismissed,
            onAction = opener::copyLink,
            modifier = Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(top = 8.dp),
        )
    }
}

private fun onMainThread(block: () -> Unit) {
    val main = Looper.getMainLooper()
    if (Looper.myLooper() == main) block() else Handler(main).post(block)
}
