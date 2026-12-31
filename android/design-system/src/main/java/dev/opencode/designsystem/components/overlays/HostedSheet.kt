package dev.opencode.designsystem.components.overlays

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.rememberTransition
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.currentCompositionLocalContext
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import dev.opencode.designsystem.theme.DSTheme

/**
 * Where a scaffold shows a sheet that stands above its Tab Bar: over the page and under the bar, which stays in use. A window of its
 * own, as other overlays have, would lie over the bar too.
 */
@Stable
internal class SheetHost {
    private var sheet by mutableStateOf<HostedSheet?>(null)

    /** Whether there is a Tab Bar to stand above. */
    var hasPlaces by mutableStateOf(false)

    /** How far the top of the bar is from the bottom of the scaffold, and how far up the scrim ends. */
    var bar by mutableIntStateOf(0)
    var scrimEnd by mutableIntStateOf(0)
    var isUnderKeyboard by mutableStateOf(false)

    /** Whether a sheet lies over everything but the bar. */
    val covers: Boolean get() = sheet?.isOpen == true

    fun show(sheet: HostedSheet) {
        this.sheet = sheet
    }

    fun drop(sheet: HostedSheet) {
        if (this.sheet === sheet) this.sheet = null
    }

    /** Closes the sheet, as a tap on an item of the bar does before it goes there. */
    fun dismiss() {
        sheet?.takeIf { it.isOpen }?.onDismiss?.invoke()
    }

    /** The sheet, for the scaffold to draw. [onOpen] and [onClosed] are for the focus, which the sheet had when it was closed. */
    @Composable
    fun Sheet(
        onOpen: () -> Unit,
        onClosed: () -> Unit,
    ) {
        sheet?.Draw(onOpen, onClosed)
    }
}

internal val LocalDSSheetHost = staticCompositionLocalOf<SheetHost?> { null }

/** A sheet on its way to a [SheetHost], with everything around the place that asks for it. */
@Stable
internal class HostedSheet {
    var isOpen by mutableStateOf(false)
    var onDismiss: () -> Unit = {}
    var moves by mutableStateOf<OverlayMoves?>(null)
    var locals by mutableStateOf<CompositionLocalContext?>(null)
    var content by mutableStateOf<@Composable BoxScope.(OverlayMotion) -> Unit>({})
    private val shown = MutableTransitionState(false)

    @Composable
    fun Draw(
        onOpen: () -> Unit,
        onClosed: () -> Unit,
    ) {
        val around = locals ?: return
        CompositionLocalProvider(around) { Shown(onOpen, onClosed) }
    }

    @Composable
    private fun Shown(
        onOpen: () -> Unit,
        onClosed: () -> Unit,
    ) {
        if (LocalInlineOverlay.current != null) {
            if (isOpen) Layer(OverlayMotion(null))
            return
        }
        shown.targetState = isOpen
        if (!shown.currentState && !shown.targetState) return
        val slow = DSTheme.motion.slowSpec<Float>()
        val progress =
            rememberTransition(shown, label = "sheet")
                .animateFloat({ moves.at(targetState) ?: slow }, label = "sheet") { if (it) 1f else 0f }
        val focus = LocalFocusManager.current
        var hasFocus by remember { mutableStateOf(false) }
        LaunchedEffect(isOpen) {
            if (isOpen) {
                onOpen()
                focus.clearFocus()
            } else if (hasFocus) {
                onClosed()
            }
        }
        BackHandler(enabled = isOpen) { onDismiss() }
        Layer(
            remember(progress) { OverlayMotion(progress) },
            Modifier.onFocusChanged { hasFocus = it.hasFocus }.onKeyEvent {
                val closes = it.key == Key.Escape && isOpen
                if (closes && it.type == KeyEventType.KeyUp) onDismiss()
                closes
            },
        )
    }

    @Composable
    private fun Layer(
        motion: OverlayMotion,
        modifier: Modifier = Modifier,
    ) = Box(modifier.focusGroup().fillMaxSize()) {
        OutsideAnyPart { content(motion) }
    }
}

/** Hands the [content] to the [host] while this is composed. */
@Composable
internal fun HostedOverlay(
    host: SheetHost,
    open: Boolean,
    onDismiss: () -> Unit,
    moves: OverlayMoves? = null,
    content: @Composable BoxScope.(OverlayMotion) -> Unit,
) {
    val sheet = remember(host) { HostedSheet() }
    val locals = currentCompositionLocalContext
    SideEffect {
        sheet.isOpen = open
        sheet.onDismiss = onDismiss
        sheet.moves = moves
        sheet.locals = locals
        sheet.content = content
        // The one that opens last is the one that shows.
        if (open) host.show(sheet)
    }
    DisposableEffect(host, sheet) { onDispose { host.drop(sheet) } }
}

/** While a sheet [covers] this part of a scaffold, neither the focus nor a screen reader goes there. */
internal fun Modifier.behindSheet(covers: Boolean): Modifier =
    if (covers) clearAndSetSemantics {}.focusProperties { onEnter = { cancelFocusChange() } }.focusGroup() else this
