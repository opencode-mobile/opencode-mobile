package dev.opencode.mobile.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember

/**
 * An activity-result launcher (a picker, a save dialog, the camera, a permission prompt) whose
 * [launch] cannot crash the app: a device with no app for the request gets a snackbar and a
 * result instead of an ActivityNotFoundException (#1229).
 */
@Stable
class GuardedLauncher<I> internal constructor(
    private val launcher: ActivityResultLauncher<I>,
    private val opener: ExternalOpener,
) {
    /** Starts the request. [quiet] shows nothing, for a caller that tells the user itself. */
    fun launch(
        input: I,
        quiet: Boolean = false,
    ): ExternalLaunchResult = opener.launchForResult(quiet) { launcher.launch(input) }
}

/**
 * The app's `rememberLauncherForActivityResult`: the only one screens use. [onResult] runs with
 * the result when the request did start.
 */
@Composable
fun <I, O> rememberGuardedLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): GuardedLauncher<I> {
    val launcher = rememberLauncherForActivityResult(contract, onResult)
    val opener = LocalExternalOpener.current
    return remember(launcher, opener) { GuardedLauncher(launcher, opener) }
}
