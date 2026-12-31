package dev.opencode.designsystem.components.navigation

import androidx.compose.foundation.background
import androidx.compose.foundation.focusable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.traversalIndex
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.localPercent
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** What is between two panes: a [strip] with the line and its handle, or the [line] and the [handle] each for itself. */
internal enum class DividerPart { strip, line, handle }

/** What a screen reader hears of the divider. */
@Immutable
internal data class DividerWords(
    val label: String,
    val hint: String?,
    val closed: String,
)

/** The [room] a fold takes between the panes, 0 for none, and whether the divider is [locked] there. */
@Immutable
internal data class DividerPlace(
    val room: Dp,
    val locked: Boolean,
)

/** What is on the divider besides a finger. */
@Stable
internal class DividerHold {
    val focus = FocusRequester()
    var focused by mutableStateOf(false)

    /** Whether a finger is on the handle, where the style colours it from the touch on. */
    var touched by mutableStateOf(false)
    val pointer = MutableInteractionSource()
}

/** The divider's state, its limits, the width both panes share, and which way is on. */
private class DividerReach(
    val state: DSSplitPaneState,
    val limits: DSSplitPaneLimits,
    val all: Dp,
    val reading: Int,
) {
    val width: Dp get() = limits.held(state.width, all)

    fun step(by: Dp) = state.moveTo(if (state.closed) limits.least else width + by, all, limits)

    fun onKey(key: Key): Boolean {
        when (key) {
            Key.DirectionRight -> step(PaneWidths.STEP * reading)
            Key.DirectionLeft -> step(-PaneWidths.STEP * reading)
            Key.PageUp -> step(PaneWidths.PAGE)
            Key.PageDown -> step(-PaneWidths.PAGE)
            Key.MoveHome -> state.moveTo(limits.least, all, limits)
            Key.MoveEnd -> state.moveTo(all, all, limits)
            Key.Enter, Key.NumPadEnter, Key.Spacebar, Key.DirectionCenter -> state.toggle(limits)
            else -> return false
        }
        return true
    }
}

/** What is between the panes. With `grab: handle` a drag starts on the handle alone, and the line is no more than a line. */
@Composable
internal fun Divider(
    state: DSSplitPaneState,
    limits: DSSplitPaneLimits,
    all: Dp,
    words: DividerWords,
    place: DividerPlace,
    hold: DividerHold,
    grouped: Boolean,
    lineShows: () -> Boolean,
) {
    val style = DSTheme.component("splitPane")
    val reading = if (LocalLayoutDirection.current == LayoutDirection.Rtl) -1 else 1
    val reach = remember(state, limits, all, reading) { DividerReach(state, limits, all, reading) }
    val ink = dividerInk(state, hold)
    val onHandle = style.option("grab") == "handle"
    if ((onHandle || place.locked) && lineShows()) DividerLine(ink, place)
    val gone = state.closed && !state.isDragged && style.option("closedHandle") == "none"
    if (place.locked || gone) return
    DisposableEffect(hold) { onDispose { hold.focused = false } }
    if (onHandle) DividerHandle(reach, ink, words, hold, grouped) else DividerStrip(reach, ink, words, hold, grouped)
}

/** The colours of the line and the handle, and whether the line is the thick one. */
private class DividerInk(
    val line: Color,
    val bar: Color,
    val thick: Boolean,
)

@Composable
private fun dividerInk(
    state: DSSplitPaneState,
    hold: DividerHold,
): DividerInk {
    val style = DSTheme.component("splitPane")
    val colors = DSTheme.colors
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    val hovered by hold.pointer.collectIsHoveredAsState()
    val held = state.held || state.isDragged || hold.focused && keyboard
    val onLine = held && style.option("activeOn") == "divider"
    val onBar = held || hold.touched || hovered && style.option("handleHover") == "active"
    val bar =
        when (style.option("handleColor")) {
            "textSubtle" -> colors.textSubtle
            "textFaint" -> colors.textFaint
            else -> colors.borderStrong
        }
    return DividerInk(if (onLine) style.activeColor() else colors.border, if (onBar) style.activeColor() else bar, onLine)
}

@Composable
private fun DSComponentStyle.activeColor(): Color =
    when (option("activeColor")) {
        "text" -> DSTheme.colors.text
        "accentFill" -> DSTheme.colors.accent
        "onAccentSoft" -> DSTheme.colors.onAccentSoft
        else -> DSTheme.colors.accentText
    }

/** The line alone. In the room of a fold it stands in the middle and is shorter. */
@Composable
private fun DividerLine(
    ink: DividerInk,
    place: DividerPlace,
) {
    val stroke = if (ink.thick) DSTheme.stroke.thick else DSTheme.component("splitPane").stroke("stroke")
    val short = if (place.room > 0.dp) DSTheme.space.md else 0.dp
    Box(Modifier.layoutId(DividerPart.line).padding(vertical = short), Alignment.Center) {
        Box(Modifier.requiredWidth(stroke).fillMaxHeight().background(ink.line))
    }
}

/** The handle alone, in the middle of the area that takes a finger. */
@Composable
private fun DividerHandle(
    reach: DividerReach,
    ink: DividerInk,
    words: DividerWords,
    hold: DividerHold,
    grouped: Boolean,
) {
    val style = DSTheme.component("splitPane")
    val state = reach.state
    val grip = style.gripWidth()
    val own = if (state.closed) Modifier.systemGestureExclusion() else Modifier
    val taps = style.option("tap") == "toggles"
    Box(
        modifier =
            Modifier
                .layoutId(DividerPart.handle)
                .size(style.targetWidth(), style.targetHeight())
                .then(own)
                .dividerStop(reach, words, hold, grouped)
                .then(if (style.option("handleHover") == "active") Modifier.hoverable(hold.pointer) else Modifier)
                .handleDrag(
                    start = { if (state.closed) 0.dp else reach.width },
                    reading = reach.reading,
                    onMove = { state.drag(it, reach.all, reach.limits, style.follows()) },
                    onEnd = state::letGo,
                    onCancel = state::forgetDrag,
                    onTap = { if (taps || state.closed) state.toggle(reach.limits) },
                ).then(style.handleTouch(hold)),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.size(grip, style.gripHeight()).clip(dsShape(grip / 2)).background(ink.bar))
    }
}

/** The line between the panes, in the middle of a strip as wide as a touch. Only the line itself and its handle take a finger. */
@Composable
private fun DividerStrip(
    reach: DividerReach,
    ink: DividerInk,
    words: DividerWords,
    hold: DividerHold,
    grouped: Boolean,
) {
    val style = DSTheme.component("splitPane")
    val state = reach.state
    val touch = DSTheme.size.touch
    val stroke = if (ink.thick) DSTheme.stroke.thick else style.stroke("stroke")
    val grip = style.gripWidth()
    val gripHeight = style.gripHeight()
    val closed = state.closed
    val dragging = state.held || state.isDragged
    val handled = closed || style.option("handle") == "bar"
    val taps = style.option("tap") == "toggles"
    val hover = if (style.option("handleHover") == "active") Modifier.hoverable(hold.pointer) else Modifier
    val finger =
        Modifier.dividerDrag(
            start = { if (state.closed) 0.dp else reach.width },
            reading = reach.reading,
            onMove = { state.drag(it, reach.all, reach.limits, style.follows()) },
            onEnd = state::letGo,
            onCancel = if (style.follows()) state::forgetDrag else state::letGo,
            onTap = { if (taps || state.closed) state.toggle(reach.limits) },
        )
    Box(
        modifier =
            Modifier
                .layoutId(DividerPart.strip)
                .width(touch)
                .fillMaxHeight()
                .dividerStop(reach, words, hold, grouped)
                .drawBehind {
                    val middle = size.width / 2
                    val line = stroke.toPx()
                    if (line > 0f) drawRect(ink.line, Offset(middle - line / 2, 0f), Size(line, size.height))
                    if (handled) {
                        val wide = grip.toPx()
                        val high = gripHeight.toPx()
                        // A closed pane's handle stands inside the edge of the window.
                        val left = middle - wide / 2 + if (closed) reach.reading * wide * 1.5f else 0f
                        drawRoundRect(ink.bar, Offset(left, (size.height - high) / 2), Size(wide, high), CornerRadius(wide / 2))
                    }
                },
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(DSTheme.space.md * 2).fillMaxHeight().then(finger))
        // The drag that opens the pane goes on after it is open, so what it began on stays until it ends.
        if (handled || dragging) {
            val inside = if (closed) touch / 2 else 0.dp
            // The system's own swipe from the edge would take the drag that opens it.
            val own = if (closed || dragging) Modifier.systemGestureExclusion() else Modifier
            Box(
                Modifier
                    .offset(x = inside)
                    .then(own)
                    .width(style.targetWidth())
                    .height(style.targetHeight())
                    .then(hover)
                    .then(finger)
                    .then(style.handleTouch(hold)),
            )
        }
    }
}

/** `handlePress: touch`: the handle is told of a finger on it before that is a drag. */
private fun DSComponentStyle.handleTouch(hold: DividerHold): Modifier =
    if (option("handlePress") == "touch") Modifier.saysTouched { hold.touched = it } else Modifier

@Composable
private fun DSComponentStyle.gripWidth(): Dp = sizeBetween("grip") ?: DSTheme.space.xs

@Composable
private fun DSComponentStyle.gripHeight(): Dp = sizeBetween("gripHeight") ?: DSTheme.size.controlSm

@Composable
internal fun DSComponentStyle.targetWidth(): Dp = sizeBetween("targetWidth") ?: DSTheme.size.touch

@Composable
private fun DSComponentStyle.targetHeight(): Dp = sizeBetween("targetHeight") ?: (DSTheme.size.touch * 1.5f)

/** What a keyboard and a screen reader find: a stop with its keys, unless `handleKeys` is `off`, and what is heard there. */
@Composable
private fun Modifier.dividerStop(
    reach: DividerReach,
    words: DividerWords,
    hold: DividerHold,
    grouped: Boolean,
): Modifier {
    val style = DSTheme.component("splitPane")
    val heard = if (style.option("heardAs") == "button") heardAsButton(reach, words, grouped) else heardAsWidth(reach, words, grouped)
    if (style.option("handleKeys") == "off") return then(heard)
    return this
        .focusRequester(hold.focus)
        .onFocusChanged { hold.focused = it.isFocused }
        .onKeyEvent {
            // Letting go of a key that moved it is no key of its own either.
            if (it.type == KeyEventType.KeyDown) reach.onKey(it.key) else it.key in dividerKeys
        }.then(heard)
        .focusShape()
        .focusable()
}

private fun heardAsButton(
    reach: DividerReach,
    words: DividerWords,
    grouped: Boolean,
): Modifier =
    Modifier.semantics {
        if (grouped) traversalIndex = 1f
        role = Role.Button
        contentDescription = words.label
        onClick(label = words.hint) {
            reach.state.toggle(reach.limits)
            true
        }
    }

@Composable
private fun heardAsWidth(
    reach: DividerReach,
    words: DividerWords,
    grouped: Boolean,
): Modifier {
    val limits = reach.limits
    val all = reach.all
    val share = if (reach.state.closed) 0f else reach.width / all
    val shareText = if (reach.state.closed) words.closed else localPercent(share)
    val most = minOf(1f - limits.leastSecond / all, (limits.most ?: all) / all)
    return Modifier.semantics {
        if (grouped) traversalIndex = 1f
        contentDescription = words.label
        stateDescription = shareText
        progressBarRangeInfo = ProgressBarRangeInfo(share, 0f..most)
        setProgress { to ->
            if (to != share) reach.step(if (to > share) PaneWidths.PAGE else -PaneWidths.PAGE)
            to != share
        }
        onClick {
            reach.state.toggle(limits)
            true
        }
    }
}

/** What [DividerReach.onKey] takes. */
private val dividerKeys =
    setOf(
        Key.DirectionRight,
        Key.DirectionLeft,
        Key.PageUp,
        Key.PageDown,
        Key.MoveHome,
        Key.MoveEnd,
        Key.Enter,
        Key.NumPadEnter,
        Key.Spacebar,
        Key.DirectionCenter,
    )
