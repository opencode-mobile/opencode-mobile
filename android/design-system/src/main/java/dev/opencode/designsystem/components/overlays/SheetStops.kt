package dev.opencode.designsystem.components.overlays

import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.SnapSpec
import androidx.compose.animation.core.animate
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

// How high a sheet with stops is. All heights but those of the panel are without the room `under` everything in it.

/** Whether the content has been measured, and then whether it all shows or scrolls. */
internal enum class SheetFit { measuring, fits, scrolls }

/** The two heights at which a sheet rests; one if they are the same. */
internal data class SheetStops(
    val low: Dp,
    val high: Dp,
)

/** The parts of a sheet as they were measured. The [head] is 0 before its first layout. */
internal data class SheetParts(
    val head: Dp = 0.dp,
    val top: Dp = 0.dp,
    val content: Dp = 0.dp,
    val foot: Dp = 0.dp,
)

/** The fixed measures of a sheet, and what follows from them for a window. */
internal data class SheetMeasures(
    /** What stays free under the system's bar at the top. */
    val topGap: Dp,
    val under: Dp,
    val halfPlus: Dp,
    val compactMost: Dp,
    /** Whether [compactMost] is for the panel, or for the content alone. */
    val countsPanel: Boolean,
    /** The height of a head that is not measured yet. */
    val headGuess: Dp,
) {
    /** Half of the [room], which is what a sheet has half of: the window less an inset, or the window without the system's bars. */
    fun half(room: Dp): Dp = room / 2 + halfPlus - under

    /** The highest panel, [topInset] and a gap from the top and [bottom] from the bottom. In a low window it is that of half. */
    fun fullPanel(
        window: Dp,
        topInset: Dp,
        bottom: Dp,
        room: Dp,
    ): Dp = (window - topInset - topGap - bottom).coerceAtLeast(half(room) + under)

    fun natural(parts: SheetParts): Dp = (if (parts.head > 0.dp) parts.head else headGuess) + parts.top + parts.content + parts.foot

    /** [scrolled] is a sheet that has scrolled before: it keeps its stops when its content gets shorter. */
    fun fit(
        detent: DSBottomSheetDetent,
        scrolled: Boolean,
        parts: SheetParts,
        fullPanel: Dp,
    ): SheetFit {
        val hasOwnHeight = detent == DSBottomSheetDetent.content || detent == DSBottomSheetDetent.compact
        if (!hasOwnHeight || scrolled) return SheetFit.scrolls
        if (parts.content == 0.dp) return SheetFit.measuring
        val panel = natural(parts) + under
        val isTooHigh = detent == DSBottomSheetDetent.compact && (if (countsPanel) panel else parts.content) > compactMost
        return if (isTooHigh || panel > fullPanel) SheetFit.scrolls else SheetFit.fits
    }

    /** Null until the content is measured. */
    fun stops(
        detent: DSBottomSheetDetent,
        grows: DSBottomSheetGrows,
        fit: SheetFit,
        parts: SheetParts,
        room: Dp,
        fullPanel: Dp,
    ): SheetStops? {
        val half = half(room)
        val full = fullPanel - under
        val hasOne = grows == DSBottomSheetGrows.none
        val isWhole = detent == DSBottomSheetDetent.full || detent == DSBottomSheetDetent.content
        return when {
            fit == SheetFit.measuring -> null
            // A compact one that shows all has nothing to grow for.
            fit == SheetFit.fits -> natural(parts).let { SheetStops(it, if (hasOne || !isWhole) it else maxOf(it, full)) }
            isWhole -> SheetStops(full, full)
            else -> SheetStops(half, if (hasOne) half else maxOf(half, full))
        }
    }
}

/**
 * The height over a keyboard that is [now] this high and [settled] at that one. [room] is what there is without it. `keep` stays at
 * [resting] as long as that fits; `expand` goes with the keyboard to all of the room over it.
 */
internal fun heightOverKeyboard(
    resting: Dp,
    room: Dp,
    now: Dp,
    settled: Dp,
    keyboard: DSBottomSheetKeyboard,
): Dp {
    if (keyboard == DSBottomSheetKeyboard.dismiss || now <= 0.dp || settled <= 0.dp) return resting
    if (keyboard != DSBottomSheetKeyboard.expand) return minOf(resting, (room - now).coerceAtLeast(LEAST_OVER_KEYBOARD))
    val full = (room - settled).coerceAtLeast(LEAST_OVER_KEYBOARD)
    return resting + (full - resting) * (now / settled).coerceIn(0f, 1f)
}

/** How far a sheet goes up for a keyboard that is [now] this high, where it stands [over] the edge of the window by this much already. */
internal fun liftOverKeyboard(
    now: Dp,
    over: Dp,
): Dp = (now - over).coerceAtLeast(0.dp)

/** One row. */
private val LEAST_OVER_KEYBOARD = 48.dp

/**
 * Where a sheet goes that is let go [extent] high at [velocity], down being positive, or null when it closes. Faster than [flick] it
 * goes the way of the finger: up to [high], down to [low], and from there it closes. Slower it closes under this share of [low]:
 * [closeUnder].
 */
internal fun letGoAt(
    extent: Float,
    velocity: Float,
    low: Float,
    high: Float,
    flick: Float,
    closeUnder: Float = CLOSE_UNDER,
): Float? =
    when {
        velocity > flick -> if (extent > low + 1f) low else null
        velocity < -flick -> high
        extent < low * closeUnder -> null
        extent < (low + high) / 2f -> low
        else -> high
    }

/** In dp a second. */
internal const val FLICK = 900f

internal const val CLOSE_UNDER = 0.6f

/** With `letGo: quarter`. */
internal const val CLOSE_UNDER_QUARTER = 0.75f

/**
 * How high a sheet is while it is open: its [extent] in pixels. Between the stops it is as high as that; under the lowest it keeps its
 * height and goes down by [offset]. The head pulls it, and the content through [nestedScroll].
 */
@Stable
internal class SheetPull(
    private val scope: CoroutineScope,
    private val settleSpec: () -> FiniteAnimationSpec<Float>,
    private val resizeSpec: () -> FiniteAnimationSpec<Float> = settleSpec,
) {
    var extent by mutableFloatStateOf(Float.NaN)
        private set
    private var low by mutableFloatStateOf(0f)
    private var high by mutableFloatStateOf(0f)

    /** Whether it rests at the higher stop, or is on its way there. */
    var isHigh by mutableStateOf(false)
        private set

    /** Off on the way out. */
    var enabled = true
    var flick = 0f
    var closeUnder = CLOSE_UNDER
    var onDismiss: () -> Unit = {}

    private var opening = Int.MIN_VALUE
    private var isHeld = false
    private var settling: Job? = null

    val hasStops: Boolean get() = high > 0f
    val canGrow: Boolean get() = high > low + 1f
    private val now: Float get() = if (extent.isNaN()) low else extent
    val height: Float get() = now.coerceIn(low, high)
    val offset: Float get() = (low - now).coerceAtLeast(0f)

    fun reset() {
        settling?.cancel()
        isHeld = false
        isHigh = false
        extent = Float.NaN
    }

    /** The first stops of an [opening] count at once. To later ones, by more content or another window, the sheet moves. */
    fun setStops(
        low: Float,
        high: Float,
        opening: Int,
    ) {
        if (opening != this.opening) {
            this.opening = opening
            this.low = low
            this.high = high
            extent = low
            return
        }
        if (low == this.low && high == this.high) return
        extent = now
        this.low = low
        this.high = high
        if (!canGrow) isHigh = false
        if (isHeld) extent = extent.coerceAtMost(high) else moveTo(if (isHigh) high else low, resizeSpec())
    }

    /** Moves it with a finger, down being positive, and says how much of [by] it took. */
    fun pull(by: Float): Float {
        if (!enabled || !hasStops) return 0f
        settling?.cancel()
        isHeld = true
        val before = now
        extent = (before - by).coerceIn(0f, high)
        return before - extent
    }

    fun letGo(velocity: Float) {
        if (!isHeld) return
        isHeld = false
        val target = letGoAt(now, velocity, low, high, flick, closeUnder)
        if (target == null) {
            onDismiss()
            return
        }
        isHigh = canGrow && target >= high
        moveTo(target)
    }

    /** For a screen reader. Says whether it could. */
    fun rest(high: Boolean): Boolean {
        if (!enabled || high && !canGrow) return false
        isHigh = high
        moveTo(if (high) this.high else low)
        return true
    }

    private fun moveTo(
        target: Float,
        spec: FiniteAnimationSpec<Float> = settleSpec(),
    ) {
        settling?.cancel()
        // At once is in this frame, and not in the next.
        if (spec is SnapSpec) {
            extent = target
            return
        }
        val start = now
        settling = scope.launch { animate(start, target, animationSpec = spec) { value, _ -> extent = value } }
    }

    val nestedScroll =
        object : NestedScrollConnection {
            override fun onPreScroll(
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val grows = source == NestedScrollSource.UserInput && available.y < 0f && now < high
                return if (grows) Offset(0f, pull(available.y)) else Offset.Zero
            }

            override fun onPostScroll(
                consumed: Offset,
                available: Offset,
                source: NestedScrollSource,
            ): Offset {
                val shrinks = source == NestedScrollSource.UserInput && available.y > 0f
                return if (shrinks) Offset(0f, pull(available.y)) else Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                if (!isHeld) return Velocity.Zero
                if (now >= high - HALF_A_PIXEL) {
                    // All the way up the content has taken over, and goes on by itself.
                    isHeld = false
                    isHigh = canGrow
                    return Velocity.Zero
                }
                letGo(available.y)
                return available
            }
        }
}

private const val HALF_A_PIXEL = 0.5f
