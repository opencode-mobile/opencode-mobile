package dev.opencode.mobile.ui.main

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import kotlinx.coroutines.delay

/**
 * Home across a server switch: a still of Home as it was when the user picked the next server
 * stays on top until that server's Home paints, then fades out over it. Title, status, rows and
 * dock change together, and nothing of the previous server redraws with the next one's state on
 * the way out. The still only draws, so touches reach the next server's Home at once.
 */
@Stable
internal class ServerSwitchCrossfadeState {
    internal var layer: GraphicsLayer? = null
    internal var still by mutableStateOf<ImageBitmap?>(null)
    internal val stillAlpha = Animatable(0f)

    /** Takes the still of what Home shows now; call it before starting the switch. */
    suspend fun freeze() {
        val shown = layer ?: return
        if (shown.size.width <= 0 || shown.size.height <= 0) return
        still = shown.toImageBitmap()
        stillAlpha.snapTo(1f)
    }

    internal suspend fun release() {
        if (still == null) return
        stillAlpha.animateTo(0f, tween(durationMillis = CROSSFADE_MS, easing = LinearOutSlowInEasing))
        still = null
    }
}

@Composable
internal fun rememberServerSwitchCrossfadeState(): ServerSwitchCrossfadeState = remember { ServerSwitchCrossfadeState() }

@Composable
internal fun ServerSwitchCrossfade(
    state: ServerSwitchCrossfadeState,
    serverId: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val layer = rememberGraphicsLayer()
    state.layer = layer
    // The next server's Home painted in the step that changed the id: the still fades out over it.
    LaunchedEffect(serverId) { state.release() }
    // A switch that never paints (it failed) still lets go of the still.
    LaunchedEffect(state.still) {
        if (state.still == null) return@LaunchedEffect
        delay(RELEASE_TIMEOUT_MS)
        state.release()
    }
    Box(
        modifier =
            modifier.drawWithContent {
                drawContent()
                val still = state.still ?: return@drawWithContent
                val alpha = state.stillAlpha.value
                if (alpha > 0f) drawImage(still, alpha = alpha)
            },
    ) {
        Box(
            modifier =
                Modifier.fillMaxSize().drawWithContent {
                    layer.record { this@drawWithContent.drawContent() }
                    drawLayer(layer)
                },
        ) {
            content()
        }
    }
}

private const val CROSSFADE_MS = 220
private const val RELEASE_TIMEOUT_MS = 1_500L
