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
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/**
 * Session Chat timeline motion while the list follows the end.
 *
 * - The newest row's height grows on a spring as text streams in, so each batch slides the
 *   thread up instead of jumping it a line at a time.
 * - Rows that arrive at the newest edge grow in from zero height and fade in.
 *
 * Both change row height each frame (a layout pass per frame on the newest rows only).
 * Compose scales every duration by the system animator scale, so animator scale 0 turns
 * the motion off. The iOS twin is `MessageListTimelineMotion.swift`.
 */
internal object MessageListTimelineMotion {
    const val ARRIVAL_DURATION_MS = 260

    /** How far an arriving row rises while it fades in. iOS uses the same 12 pt. */
    val arrivalRise = 12.dp

    /** Only the newest rows can arrive: the last message and the turn indicator below it. */
    const val ARRIVAL_NEWEST_EDGE = 2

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
 * Keys that arrive between two snapshots of the timeline, oldest first: new keys among the
 * newest [newestEdge] of [next]. Nothing arrives on the first load, on an older-page prepend
 * (the newest rows are unchanged), or when a key replaced another one (a server echo taking
 * over an optimistic row is the same message, not a new one). Shared rule with iOS
 * `MessageListTimelineMotion.arrivalIDs`.
 */
internal fun <K> messageListArrivalKeys(
    previous: List<K>,
    next: List<K>,
    newestEdge: Int = MessageListTimelineMotion.ARRIVAL_NEWEST_EDGE,
): Set<K> {
    if (previous.isEmpty()) return emptySet()
    val nextSet = next.toHashSet()
    if (!previous.all { it in nextSet }) return emptySet()
    val previousSet = previous.toHashSet()
    return next.takeLast(newestEdge).filterTo(LinkedHashSet()) { it !in previousSet }
}

/**
 * Tracks the timeline's keys across compositions and hands out each arrival once.
 * Arrivals count only after the list has settled on open and only while it follows the end.
 */
internal class MessageListArrivals {
    private var previousKeys: List<Any>? = null
    private val pending = HashSet<Any>()
    internal var settled = false

    /** Records a new key snapshot. Call when the keys change. */
    fun update(
        keys: List<Any>,
        following: Boolean,
    ) {
        val previous = previousKeys
        previousKeys = keys
        pending.retainAll(keys.toHashSet())
        if (previous == null || !settled || !following) return
        pending.addAll(messageListArrivalKeys(previous, keys))
    }

    /** True once for a key that arrived; false for every other key and later calls. */
    fun consume(key: Any): Boolean = pending.remove(key)
}

@Composable
internal fun rememberMessageListArrivals(
    keys: List<Any>,
    following: Boolean,
): MessageListArrivals {
    val arrivals = remember { MessageListArrivals() }
    // Runs during composition on purpose: the items composed in this pass must see the
    // arrivals of this key snapshot.
    remember(keys) { arrivals.update(keys, following) }
    LaunchedEffect(arrivals) {
        // Two frames: the initial page composes and the end snap lands before arrivals count.
        withFrameNanos { }
        withFrameNanos { }
        arrivals.settled = true
    }
    return arrivals
}

/**
 * Row motion for a timeline item: the indicator fades out when removed and, when [arriving],
 * the row grows in from zero height (content bottom-aligned, so it rises from the composer
 * edge) while fading and rising.
 */
@Composable
internal fun LazyItemScope.messageListRowMotion(arriving: Boolean): Modifier {
    val risePx = with(LocalDensity.current) { MessageListTimelineMotion.arrivalRise.toPx() }
    val progress = remember { Animatable(if (arriving) 0f else 1f) }
    LaunchedEffect(progress) {
        if (progress.value < 1f) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(MessageListTimelineMotion.ARRIVAL_DURATION_MS, easing = FastOutSlowInEasing),
            )
        }
    }
    val base =
        Modifier.animateItem(
            fadeInSpec = null,
            // Rows above an arrival move because its height grows, which is already smooth.
            // A placement spring on top would chase every streaming batch.
            placementSpec = null,
            fadeOutSpec = MessageListTimelineMotion.indicatorFadeOut,
        )
    if (progress.value >= 1f) return base
    return base
        // Clip only while arriving: a settled row keeps its shadows and overflow.
        .clipToBounds()
        .layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val height = (placeable.height * progress.value).roundToInt()
            layout(placeable.width, height) { placeable.place(0, height - placeable.height) }
        }.graphicsLayer {
            val p = progress.value
            alpha = p
            translationY = (1f - p) * risePx
        }
}
