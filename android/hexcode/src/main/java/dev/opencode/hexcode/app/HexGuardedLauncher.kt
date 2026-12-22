package dev.opencode.hexcode.app

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import dev.opencode.mobile.platform.ExternalLaunchResult

/**
 * An activity-result launcher (a picker, the camera, a permission prompt) whose [launch] cannot crash the app: a phone
 * with no app for the request gets a toast and a result instead of an ActivityNotFoundException.
 */
@Stable
class HexGuardedLauncher<I> internal constructor(
    private val launcher: ActivityResultLauncher<I>,
    private val opener: HexExternalOpener,
) {
    /** Starts the request. [quiet] shows nothing, for a caller that tells the user itself. */
    fun launch(
        input: I,
        quiet: Boolean = false,
    ): ExternalLaunchResult = opener.launchForResult(quiet) { launcher.launch(input) }
}

/** Hex Code's `rememberLauncherForActivityResult`: the only one screens use. */
@Composable
fun <I, O> rememberHexGuardedLauncher(
    contract: ActivityResultContract<I, O>,
    onResult: (O) -> Unit,
): HexGuardedLauncher<I> {
    val launcher = rememberLauncherForActivityResult(contract, onResult)
    val opener = LocalHexExternalOpener.current
    return remember(launcher, opener) { HexGuardedLauncher(launcher, opener) }
}
