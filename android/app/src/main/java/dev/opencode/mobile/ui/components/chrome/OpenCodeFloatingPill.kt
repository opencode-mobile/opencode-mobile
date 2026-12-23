package dev.opencode.mobile.ui.components

import android.content.ContentResolver
import android.content.res.Configuration
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.domain.text.UiTextLookup
import dev.opencode.mobile.domain.text.resolve
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.ResourcesUiTextLookup

internal val FloatingPillShape = RoundedCornerShape(percent = 50)
private val FloatingPillPaddingHorizontal = 14.dp
private val FloatingPillPaddingVertical = 8.dp

/** Closes the round body to [FloatingPillMinHeight] around a 16 dp mark. */
private val FloatingPillCompactPaddingHorizontal = 10.dp

/** How long folding between full and compact takes. */
private const val FloatingPillMorphMs = 260
internal val FloatingPillMinHeight = 36.dp
private val FloatingPillIconSize = 16.dp
private val FloatingPillDotSize = 8.dp
private val FloatingPillIconSpacing = 6.dp
private val FloatingPillShadowElevation = 4.dp
private val FloatingPillCloseSlotWidth = 28.dp
private val FloatingPillCloseTouchTarget = 48.dp
private val FloatingPillBadgeSize = 16.dp

// Centring the 16 dp icon in the 28 dp slot puts it 6 dp in; the btw pill draws it 2 dp in.
private val FloatingPillCloseIconShift = 4.dp

/** What a floating pill shows. Every layout shares the btw pill height, type and chrome. */
sealed interface OpenCodeFloatingPillLayout {
    /** Visible label, or the spoken label for [IconOnly]. */
    val label: String

    /** Leading icon and a label, e.g. a branch or todos pill. */
    data class IconLabel(
        val icon: ImageVector,
        override val label: String,
    ) : OpenCodeFloatingPillLayout

    /** Round, icon only. [label] is what TalkBack speaks. */
    data class IconOnly(
        val icon: ImageVector,
        override val label: String,
    ) : OpenCodeFloatingPillLayout

    /**
     * Live counter such as "3 subagents". Shows a spinner while live; with [waiting],
     * needs attention swaps it for a pulsing dot.
     */
    data class Counter(
        override val label: String,
        val waiting: Boolean = false,
    ) : OpenCodeFloatingPillLayout

    /** Label with an optional leading icon and a trailing close ✕ that calls `onClose`. */
    data class Closable(
        override val label: String,
        val icon: ImageVector? = null,
    ) : OpenCodeFloatingPillLayout

    /** Plain short label with no mark and no close, e.g. a "+3" overflow button. */
    data class Label(
        override val label: String,
    ) : OpenCodeFloatingPillLayout

    /** A download in progress: a ring that fills with [fraction] (0..1) and a label such as "Speech model 42%". */
    data class Progress(
        override val label: String,
        val fraction: Float,
    ) : OpenCodeFloatingPillLayout
}

/** Where the thing a floating pill stands for is. */
enum class OpenCodeFloatingPillState(
    /** Spoken after the label. */
    @param:StringRes val spokenName: Int,
) {
    /** Work is running. */
    Live(R.string.component_floating_pill_state_live),

    /** Something is ready to open. */
    Ready(R.string.component_floating_pill_state_ready),

    /** Waiting on the user: amber text and a thin amber ring. */
    NeedsAttention(R.string.component_floating_pill_state_needs_attention),

    /** Something failed. */
    Error(R.string.component_floating_pill_state_error),

    /** Finished: a check in the content color. */
    Done(R.string.component_floating_pill_state_done),
}

/** Leading mark of a floating pill, resolved from layout and state. */
internal sealed interface OpenCodeFloatingPillLeading {
    data object None : OpenCodeFloatingPillLeading

    data class Icon(
        val icon: ImageVector,
    ) : OpenCodeFloatingPillLeading

    data object Spinner : OpenCodeFloatingPillLeading

    data object PulsingDot : OpenCodeFloatingPillLeading

    data object DoneCheck : OpenCodeFloatingPillLeading

    /** Determinate ring, 0..1. */
    data class Ring(
        val fraction: Float,
    ) : OpenCodeFloatingPillLeading

    /** Compact fallback for layouts without a mark: a small dot in the state's tone. */
    data object StateDot : OpenCodeFloatingPillLeading
}

/** Semantic colour role of a floating pill's text and icon. */
internal enum class OpenCodeFloatingPillTone { Base, Strong, Warning, Error }

internal fun floatingPillLeading(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
): OpenCodeFloatingPillLeading {
    if (state == OpenCodeFloatingPillState.Done) return OpenCodeFloatingPillLeading.DoneCheck
    return when (layout) {
        is OpenCodeFloatingPillLayout.IconLabel -> OpenCodeFloatingPillLeading.Icon(layout.icon)
        is OpenCodeFloatingPillLayout.IconOnly -> OpenCodeFloatingPillLeading.Icon(layout.icon)
        is OpenCodeFloatingPillLayout.Counter ->
            when (state) {
                OpenCodeFloatingPillState.Live -> OpenCodeFloatingPillLeading.Spinner
                OpenCodeFloatingPillState.NeedsAttention ->
                    if (layout.waiting) OpenCodeFloatingPillLeading.PulsingDot else OpenCodeFloatingPillLeading.Spinner
                else -> OpenCodeFloatingPillLeading.None
            }
        is OpenCodeFloatingPillLayout.Closable ->
            layout.icon?.let(OpenCodeFloatingPillLeading::Icon) ?: OpenCodeFloatingPillLeading.None
        is OpenCodeFloatingPillLayout.Label -> OpenCodeFloatingPillLeading.None
        is OpenCodeFloatingPillLayout.Progress -> OpenCodeFloatingPillLeading.Ring(layout.fraction.coerceIn(0f, 1f))
    }
}

/** Mark a compact pill draws in its round body: the regular mark, or a state dot when there is none. */
internal fun floatingPillCompactLeading(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
): OpenCodeFloatingPillLeading =
    floatingPillLeading(layout, state).takeUnless { it == OpenCodeFloatingPillLeading.None }
        ?: OpenCodeFloatingPillLeading.StateDot

/** Whether the pill shows its ✕: closable layouts with a close action, and never when compact. */
internal fun floatingPillShowsClose(
    layout: OpenCodeFloatingPillLayout,
    compact: Boolean,
    hasCloseAction: Boolean,
): Boolean = layout is OpenCodeFloatingPillLayout.Closable && hasCloseAction && !compact

/** Live and waiting counters are a polite live region. Other pills stay quiet. */
internal fun floatingPillAnnouncesUpdates(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
): Boolean =
    layout is OpenCodeFloatingPillLayout.Counter &&
        (state == OpenCodeFloatingPillState.Live || state == OpenCodeFloatingPillState.NeedsAttention)

internal fun floatingPillTone(state: OpenCodeFloatingPillState): OpenCodeFloatingPillTone =
    when (state) {
        OpenCodeFloatingPillState.Live -> OpenCodeFloatingPillTone.Base
        OpenCodeFloatingPillState.Ready, OpenCodeFloatingPillState.Done -> OpenCodeFloatingPillTone.Strong
        OpenCodeFloatingPillState.NeedsAttention -> OpenCodeFloatingPillTone.Warning
        OpenCodeFloatingPillState.Error -> OpenCodeFloatingPillTone.Error
    }

internal fun floatingPillHasRing(state: OpenCodeFloatingPillState): Boolean = state == OpenCodeFloatingPillState.NeedsAttention

/** What the pill speaks: the caller's [override], or "label, state". */
internal fun floatingPillDescription(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
    lookup: UiTextLookup,
    override: String? = null,
): String =
    override
        ?: UiText
            .resource(
                R.string.component_floating_pill_accessibility_label,
                UiText.verbatim(layout.label),
                UiText.resource(state.spokenName),
            ).resolve(lookup)

internal fun floatingPillCloseDescription(
    layout: OpenCodeFloatingPillLayout,
    lookup: UiTextLookup,
    override: String? = null,
): String = UiText.resource(R.string.component_floating_pill_dismiss, UiText.verbatim(override ?: layout.label)).resolve(lookup)

/** Width of a compact (round) floating pill. */
internal val FloatingPillCompactWidth = FloatingPillIconSize + FloatingPillCompactPaddingHorizontal * 2

/** Everything in a full pill except its label text: padding, the mark and its gap, the ✕. */
internal fun floatingPillChromeWidth(
    hasMark: Boolean,
    hasClose: Boolean,
): Dp =
    FloatingPillPaddingHorizontal * 2 +
        (if (hasMark) FloatingPillIconSize + FloatingPillIconSpacing else 0.dp) +
        (if (hasClose) FloatingPillCloseSlotWidth else 0.dp)

/** [floatingPillChromeWidth] for a pill with this [layout] and [state]. */
internal fun floatingPillChromeWidth(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
): Dp =
    floatingPillChromeWidth(
        hasMark = floatingPillLeading(layout, state) != OpenCodeFloatingPillLeading.None,
        hasClose = layout is OpenCodeFloatingPillLayout.Closable,
    )

/**
 * Shared floating pill for Session Chat: one look, five layouts, five states.
 * Without [onClick] the pill is a status, not a button. [compact] shrinks it to its round
 * mark (icon, spinner, dot or check) and hides the text and ✕, still speaking the full
 * label; changing it folds the same pill's width rather than swapping pills.
 * [accessibilityLabel] replaces the default "label, state" speech; [closeSubject] names what the ✕
 * dismisses when that speech also says what a tap does. [badgeCount], when above 1,
 * adds a small count badge on the pill's top corner (a round pill standing for several items).
 */
@Composable
fun OpenCodeFloatingPill(
    layout: OpenCodeFloatingPillLayout,
    state: OpenCodeFloatingPillState,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    accessibilityLabel: String? = null,
    closeSubject: String? = null,
    badgeCount: Int = 0,
    onClick: (() -> Unit)? = null,
    onClose: (() -> Unit)? = null,
) {
    val contentColor =
        when (floatingPillTone(state)) {
            OpenCodeFloatingPillTone.Base -> openCodeColor("text-base")
            OpenCodeFloatingPillTone.Strong -> openCodeColor("text-strong")
            OpenCodeFloatingPillTone.Warning -> openCodeColor("warning")
            OpenCodeFloatingPillTone.Error -> MaterialTheme.colorScheme.error
        }
    val border =
        if (floatingPillHasRing(state)) BorderStroke(1.dp, openCodeColor("warning")) else OpenCodeFloatingPillStyle.border()
    val lookup = ResourcesUiTextLookup(LocalResources.current)
    val description = floatingPillDescription(layout, state, lookup, accessibilityLabel)
    val closeDescription = floatingPillCloseDescription(layout, lookup, closeSubject ?: accessibilityLabel)
    val announcesUpdates = floatingPillAnnouncesUpdates(layout, state)
    val iconOnly = layout is OpenCodeFloatingPillLayout.IconOnly
    val hasFullMark = floatingPillLeading(layout, state) != OpenCodeFloatingPillLeading.None
    // Full and compact share one structure, so a change of [compact] animates the pill's width:
    // the label and ✕ fold away, the padding closes up around the mark, and a mark only the
    // compact form has (the state dot) folds in. Nothing cross-fades between two pills.
    val markShown = compact || iconOnly || hasFullMark
    val labelShown = !compact && !iconOnly
    val closeShown = onClose != null && floatingPillShowsClose(layout, compact, hasCloseAction = true)
    val paddingHorizontal by animateDpAsState(
        targetValue = if (compact || iconOnly) FloatingPillCompactPaddingHorizontal else FloatingPillPaddingHorizontal,
        animationSpec = tween(FloatingPillMorphMs, easing = FastOutSlowInEasing),
        label = "floatingPillPadding",
    )
    val widthSpec = tween<IntSize>(FloatingPillMorphMs, easing = FastOutSlowInEasing)
    val foldIn = expandHorizontally(widthSpec, expandFrom = Alignment.Start) + fadeIn(tween(FloatingPillMorphMs))
    val foldOut = shrinkHorizontally(widthSpec, shrinkTowards = Alignment.Start) + fadeOut(tween(FloatingPillMorphMs / 2))
    val lateFadeIn = tween<Float>(FloatingPillMorphMs / 2, delayMillis = FloatingPillMorphMs / 2)

    // The surface sits behind the content instead of wrapping it, so its clip doesn't cut
    // the ✕'s 48 dp touch target down to the 36 dp pill.
    Box(
        modifier = modifier.defaultMinSize(minHeight = FloatingPillMinHeight),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            modifier = Modifier.matchParentSize(),
            shape = FloatingPillShape,
            color = OpenCodeFloatingPillStyle.fill(),
            border = border,
            tonalElevation = 2.dp,
            shadowElevation = FloatingPillShadowElevation,
        ) {}
        CompositionLocalProvider(LocalContentColor provides contentColor) {
            // Unbounded, so a width that is still animating crops the content instead of squeezing it.
            Row(verticalAlignment = Alignment.CenterVertically) {
                Row(
                    modifier =
                        Modifier
                            .clip(FloatingPillShape)
                            .then(
                                if (onClick != null) {
                                    Modifier
                                        .openCodeFocusRing(FloatingPillShape)
                                        .clickable(role = Role.Button, onClick = onClick)
                                } else {
                                    Modifier
                                },
                            )
                            // Only the description is spoken: clearing drops the visible label and
                            // spinner below it, so TalkBack doesn't repeat them after a custom label.
                            // The click action and role above stay on the same node.
                            .clearAndSetSemantics {
                                contentDescription = description
                                if (announcesUpdates) liveRegion = LiveRegionMode.Polite
                            }.defaultMinSize(minHeight = FloatingPillMinHeight)
                            .padding(horizontal = paddingHorizontal, vertical = FloatingPillPaddingVertical),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AnimatedVisibility(visible = markShown, enter = foldIn, exit = foldOut) {
                        // The compact mark is the full mark when there is one, so it never swaps.
                        FloatingPillLeadingMark(floatingPillCompactLeading(layout, state), contentColor)
                    }
                    AnimatedVisibility(visible = labelShown, enter = foldIn, exit = foldOut) {
                        Text(
                            text = layout.label,
                            // Direction follows the label, so "+12 −5" stays left to right in RTL.
                            style = MaterialTheme.typography.labelLarge.copy(textDirection = TextDirection.ContentOrLtr),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = if (hasFullMark) FloatingPillIconSpacing else 0.dp),
                        )
                    }
                }
                if (onClose != null) {
                    // Unclipped, so the ✕'s 48 dp touch target survives. It fades in only once the
                    // width has mostly opened, so it never shows past the pill's edge.
                    AnimatedVisibility(
                        visible = closeShown,
                        enter = expandHorizontally(widthSpec, expandFrom = Alignment.Start, clip = false) + fadeIn(lateFadeIn),
                        exit = shrinkHorizontally(widthSpec, shrinkTowards = Alignment.Start, clip = false) + fadeOut(tween(FloatingPillMorphMs / 2)),
                    ) {
                        FloatingPillClose(
                            description = closeDescription,
                            onClose = onClose,
                        )
                    }
                }
            }
        }
        // Keeps the last count on screen while the badge fades out. Plain, not state: a new
        // [badgeCount] already recomposes this.
        val lastBadgeCount = remember { intArrayOf(badgeCount) }
        if (badgeCount > 1) lastBadgeCount[0] = badgeCount
        // Pops in once the pill is nearly round, instead of riding in on its closing edge.
        AnimatedVisibility(
            visible = badgeCount > 1,
            modifier = Modifier.align(Alignment.TopEnd).offset(x = 4.dp, y = (-4).dp),
            enter = fadeIn(lateFadeIn) + scaleIn(lateFadeIn, initialScale = 0.5f),
            exit = fadeOut(tween(FloatingPillMorphMs / 2)) + scaleOut(tween(FloatingPillMorphMs / 2), targetScale = 0.5f),
        ) {
            FloatingPillBadge(count = lastBadgeCount[0])
        }
    }
}

/** Small count badge on a round pill's corner; speech comes from the pill's own label. */
@Composable
private fun FloatingPillBadge(
    count: Int,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = FloatingPillBadgeSize, minHeight = FloatingPillBadgeSize)
                .background(MaterialTheme.colorScheme.primary, CircleShape)
                .padding(horizontal = 4.dp)
                .clearAndSetSemantics {},
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = count.toString(),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimary,
            maxLines = 1,
        )
    }
}

/** The ✕: drawn in a 28 × 36 dp slot, tappable across a 48 dp square centred on it. */
@Composable
internal fun FloatingPillClose(
    description: String,
    onClose: () -> Unit,
) {
    Box(
        modifier =
            Modifier
                .floatingPillTouchTarget(FloatingPillCloseSlotWidth, FloatingPillMinHeight, FloatingPillCloseTouchTarget)
                .openCodeFocusRing(FloatingPillShape)
                .clickable(
                    interactionSource = null,
                    indication = ripple(bounded = false, radius = FloatingPillMinHeight / 2),
                    role = Role.Button,
                    onClick = onClose,
                ).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            OpenCodeIcons.Close,
            contentDescription = null,
            tint = openCodeColor("icon-base"),
            // Same spot as the btw pill's ✕: 2 dp in from the slot's start, 10 dp from its end.
            modifier = Modifier.offset(x = -FloatingPillCloseIconShift).size(FloatingPillIconSize),
        )
    }
}

/** Measures at [target] × [target] but lays out as [width] × [height], centred, so the touch area outgrows the visual slot. */
private fun Modifier.floatingPillTouchTarget(
    width: Dp,
    height: Dp,
    target: Dp,
): Modifier =
    layout { measurable, _ ->
        val size = target.roundToPx()
        val placeable = measurable.measure(Constraints.fixed(size, size))
        val slotWidth = width.roundToPx()
        val slotHeight = height.roundToPx()
        layout(slotWidth, slotHeight) {
            placeable.place((slotWidth - size) / 2, (slotHeight - size) / 2)
        }
    }

@Composable
private fun FloatingPillLeadingMark(
    leading: OpenCodeFloatingPillLeading,
    contentColor: Color,
) {
    when (leading) {
        OpenCodeFloatingPillLeading.None -> Unit
        is OpenCodeFloatingPillLeading.Icon ->
            Icon(leading.icon, contentDescription = null, modifier = Modifier.size(FloatingPillIconSize))
        OpenCodeFloatingPillLeading.Spinner -> OpenCodeBinaryIndicator(contentColor)
        OpenCodeFloatingPillLeading.PulsingDot -> FloatingPillPulsingDot()
        is OpenCodeFloatingPillLeading.Ring ->
            CircularProgressIndicator(
                progress = { leading.fraction },
                modifier = Modifier.size(FloatingPillIconSize).padding(1.dp),
                color = contentColor,
                trackColor = contentColor.copy(alpha = FLOATING_PILL_RING_TRACK_ALPHA),
                strokeWidth = 2.dp,
                gapSize = 0.dp,
            )
        OpenCodeFloatingPillLeading.DoneCheck ->
            Icon(OpenCodeIcons.Check, contentDescription = null, modifier = Modifier.size(FloatingPillIconSize))
        OpenCodeFloatingPillLeading.StateDot ->
            Box(modifier = Modifier.size(FloatingPillIconSize), contentAlignment = Alignment.Center) {
                Box(modifier = Modifier.size(FloatingPillDotSize).background(contentColor, CircleShape))
            }
    }
}

private const val FLOATING_PILL_RING_TRACK_ALPHA = 0.25f

/** Amber dot that pulses while an item waits for the user; still when animations are off. */
@Composable
internal fun FloatingPillPulsingDot() {
    val alpha =
        if (rememberFloatingPillAnimationsOn()) {
            val pulse by rememberInfiniteTransition(label = "floatingPillDot").animateFloat(
                initialValue = 1f,
                targetValue = 0.35f,
                animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
                label = "floatingPillDotAlpha",
            )
            pulse
        } else {
            1f
        }
    Box(modifier = Modifier.size(FloatingPillIconSize), contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier
                    .size(FloatingPillDotSize)
                    .alpha(alpha)
                    .background(openCodeColor("warning"), CircleShape),
        )
    }
}

/** False with the system animator scale at 0 (Remove animations); follows the setting while shown. */
@Composable
internal fun rememberFloatingPillAnimationsOn(): Boolean {
    val resolver = LocalContext.current.contentResolver
    var animationsOn by remember(resolver) { mutableStateOf(floatingPillAnimationsOn(resolver)) }
    DisposableEffect(resolver) {
        val observer =
            object : ContentObserver(Handler(Looper.getMainLooper())) {
                override fun onChange(selfChange: Boolean) {
                    animationsOn = floatingPillAnimationsOn(resolver)
                }
            }
        resolver.registerContentObserver(Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE), false, observer)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return animationsOn
}

private fun floatingPillAnimationsOn(resolver: ContentResolver): Boolean =
    Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f

@Preview(showBackground = true, name = "Floating Pill")
@Preview(showBackground = true, uiMode = Configuration.UI_MODE_NIGHT_YES, name = "Floating Pill Dark")
@Composable
private fun OpenCodeFloatingPillPreview() {
    OpenCodeTheme {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            OpenCodeFloatingPillState.entries.forEach { state ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OpenCodeFloatingPill(OpenCodeFloatingPillLayout.IconLabel(OpenCodeIcons.CallSplit, "+128 −14"), state, onClick = {})
                    OpenCodeFloatingPill(OpenCodeFloatingPillLayout.IconOnly(OpenCodeIcons.ArrowDownward, "Scroll to end"), state, onClick = {})
                    OpenCodeFloatingPill(OpenCodeFloatingPillLayout.Counter("3 subagents", waiting = true), state)
                }
            }
        }
    }
}
