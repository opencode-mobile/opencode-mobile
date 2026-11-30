package dev.opencode.mobile.ui.scroll

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.lazy.LazyItemScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import kotlin.math.roundToInt
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Timeline motion: rows that arrive while the thread is open fade and rise into place,
 * rows already on screen slide to their new position instead of jumping, and the newest
 * row's height glides as text streams in.
 *
 * Every animation here is either draw-only (alpha, translation) or a lazy-list placement
 * animation, so layout settles in one frame and the bottom pin stays exact.
 */
internal object MessageListTimelineMotion {
    // Prototype A/B switches: `adb shell setprop debug.opencode.motion.grow 0` (or .enter 0),
    // then restart the app. Read once per process.
    val growEnabled: Boolean = prop("debug.opencode.motion.grow") != "0"
    val enterEnabled: Boolean = prop("debug.opencode.motion.enter") != "0"

    private fun prop(name: String): String =
        runCatching {
            Class.forName("android.os.SystemProperties")
                .getMethod("get", String::class.java)
                .invoke(null, name) as String
        }.getOrDefault("")

    const val ENTER_DURATION_MS = 260
    val enterRise = 14.dp

    /** Placement of rows pushed up by an insert: critically damped, no overshoot. */
    val placementSpec =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntOffset.VisibilityThreshold,
        )

    /**
     * Height growth of the streaming row. A spring keeps its velocity when the next batch
     * retargets it, so successive batches read as one continuous glide, not a pulse per batch.
     */
    val growSpec =
        spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow,
            visibilityThreshold = IntSize.VisibilityThreshold,
        )

    val indicatorFadeOut = tween<Float>(durationMillis = 140)
}

/**
 * Remembers which row keys were already on the list when it first settled, so only rows
 * that arrive afterwards play the enter animation (not the initial load or a reopen).
 */
internal class MessageListArrivals {
    private val seen = HashSet<Any>()
    var settled by mutableStateOf(false)
        internal set

    /** True once per key that arrives after the list settled. */
    fun isArrival(key: Any): Boolean = seen.add(key) && settled
}

@Composable
internal fun rememberMessageListArrivals(): MessageListArrivals {
    val arrivals = remember { MessageListArrivals() }
    LaunchedEffect(arrivals) {
        // Two frames: the initial page composes and the end-snap lands before arrivals count.
        withFrameNanos { }
        withFrameNanos { }
        arrivals.settled = true
    }
    return arrivals
}

/** Placement slide for every row, plus a fade-and-rise when [arriving]. */
@Composable
internal fun LazyItemScope.messageListRowMotion(arriving: Boolean): Modifier {
    val risePx = with(LocalDensity.current) { MessageListTimelineMotion.enterRise.toPx() }
    val progress = remember { Animatable(if (arriving && MessageListTimelineMotion.enterEnabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            launch {
                progress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(MessageListTimelineMotion.ENTER_DURATION_MS, easing = FastOutSlowInEasing),
                )
            }
        }
    }
    return Modifier
        // No placement spec: rows above an arrival move because its height grows, which
        // is already smooth. A placement spring on top would chase every streaming batch.
        .animateItem(
            fadeInSpec = null,
            placementSpec = null,
            fadeOutSpec = MessageListTimelineMotion.indicatorFadeOut,
        ).clipToBounds()
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val p = progress.value
            if (p >= 1f) {
                layout(placeable.width, placeable.height) { placeable.place(0, 0) }
            } else {
                // Grow from zero height with the content bottom-aligned, so the row rises
                // in from the composer edge and the thread above glides up with it.
                val height = (placeable.height * p).roundToInt()
                layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
            }
        }.graphicsLayer {
            val p = progress.value
            if (p < 1f) {
                alpha = p
                translationY = (1f - p) * risePx * 0.5f
            }
        }
}
