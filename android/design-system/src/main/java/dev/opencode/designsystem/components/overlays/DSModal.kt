package dev.opencode.designsystem.components.overlays

import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CornerSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.LocalDSEdgeShift
import dev.opencode.designsystem.components.layout.LocalDSPageMargin
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.components.layout.LocalDSToEdge
import dev.opencode.designsystem.components.navigation.DSBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSFill
import dev.opencode.designsystem.draw.ground
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSModalLook
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.WithSettings
import dev.opencode.designsystem.theme.dsShape

enum class DSModalLeading { close, back }

/** `centered` is a card in the middle for something short to read: only the content and a close button. */
enum class DSModalKind { page, centered }

/**
 * A page over the app for one task. Its [leading] button, called [leadingLabel] for a screen reader, and Back call [onDismiss];
 * a tap on the page behind does not, since a form could be lost. A form ends in one [action] at the end of the bar, a
 * `DSBarButton` or a `DSBarAction`, or in the [actions] at its foot, not in both. The [content] scrolls between the two. When it
 * opens, its first text field has the focus.
 *
 * [headEnd] is up to three icon buttons, or one with a label, in place of the [action]. [foot] stays in view under what scrolls, over the
 * actions.
 *
 * With [kind] `centered` it has no bar, foot or actions, only the [content] under a close button called [leadingLabel], and a tap outside
 * closes it. [dismissOutside] says something else about that tap. [accessibilityLabel], or else the [title], names it for a screen reader.
 */
@Composable
fun DSModal(
    open: Boolean,
    onDismiss: () -> Unit,
    title: String,
    leadingLabel: String,
    leading: DSModalLeading = DSModalLeading.close,
    action: DSBarItem? = null,
    actions: List<DSOverlayAction> = emptyList(),
    headEnd: List<DSBarItem> = emptyList(),
    foot: (@Composable ColumnScope.() -> Unit)? = null,
    look: DSModalLook? = null,
    kind: DSModalKind = DSModalKind.page,
    accessibilityLabel: String? = null,
    dismissOutside: Boolean? = null,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val name = accessibilityLabel ?: title
    if (kind == DSModalKind.centered) {
        CenteredModal(open, onDismiss, name, leadingLabel, dismissOutside ?: true, look, modifier, content)
        return
    }
    val style = DSTheme.component("modal", look)
    val slow = DSTheme.motion.slowSpec<Float>()
    val moves = OverlayMoves(style.move("enter", slow), style.move("leave", slow))
    OverlayWindow(open, onDismiss, OverlaySpeed.Slow, moves = moves) { motion ->
        Scrim(motion) { if (dismissOutside == true) onDismiss() }
        val padX = style.space("padX")
        val hasFoot = foot != null || actions.isNotEmpty()
        val inline = LocalInlineOverlay.current != null
        val card = style.option("cover") == "card"
        val entry = remember { EntryField() }
        val first = remember { FocusRequester() }
        val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
        LaunchedEffect(Unit) {
            val field = entry.first
            // Fields take the focus from a touch too. A button gets it only from a keyboard.
            when {
                inline -> Unit
                field != null -> field.requestFocus()
                keyboard -> first.requestFocus()
            }
        }
        ModalPanel(
            title = name,
            card = card,
            color = style.ground(DSTheme.colors),
            radius = if (card) style.radius("radius") else DSTheme.shape.none,
            motion = motion,
            onDismiss = onDismiss,
            modifier = modifier.focusRequester(first).focusGroup(),
        ) {
            val scroll = rememberScrollState()
            val scrolled by remember { derivedStateOf { scroll.value > 0 } }
            val space = DSTheme.space
            val width = Modifier.widthIn(max = DSTheme.size.touch * MAX_WIDTH_TOUCHES).fillMaxWidth()
            OverlayColumn(
                fills = true,
                scroll = scroll,
                head = {
                    val solid = if (headEnd.isEmpty()) emptyMap() else mapOf("actionMaterial" to "solid")
                    WithSettings("topBar", style.barSettings() + solid) {
                        CompositionLocalProvider(LocalDSEdgeShift provides padX - space.screen) {
                            DSTopBar(
                                title = title,
                                leading = if (leading == DSModalLeading.back) DSTopBarLeading.back else DSTopBarLeading.close,
                                onLeading = onDismiss,
                                leadingLabel = leadingLabel,
                                actions = headEnd.ifEmpty { listOfNotNull(action) },
                                scrolled = scrolled,
                            )
                        }
                    }
                },
                foot = {
                    if (hasFoot) {
                        Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
                            Column(
                                width.footRoom(space.xl).padding(horizontal = padX).padding(top = space.sm),
                                Arrangement.spacedBy(space.sm),
                            ) {
                                foot?.let { InModal(padX) { it() } }
                                actions.forEach { OverlayActionButton(it) }
                            }
                        }
                    }
                },
            ) {
                Box(Modifier.fillMaxWidth(), Alignment.TopCenter) {
                    val room = if (hasFoot) Modifier.padding(bottom = space.xl) else Modifier.footRoom(space.xl)
                    Column(width.then(room).padding(horizontal = padX).padding(top = space.md)) {
                        CompositionLocalProvider(LocalEntryField provides entry) { InModal(padX) { content() } }
                    }
                }
            }
        }
    }
}

/** What the panel of a Modal is filled with. */
internal fun DSComponentStyle.ground(colors: DSColors): Color =
    when (option("fill")) {
        "surface" -> colors.ground(colors.surface)
        "quiet" -> colors.ground(colors.surfaceQuiet)
        else -> colors.bg
    }

/** What the bar of a Modal has in place of the Top Bar's own settings. The bar of a card is not under the status bar and keeps no room to it. */
internal fun DSComponentStyle.barSettings(): Map<String, String> =
    buildMap {
        put("titleAlign", option("titleAlign"))
        put("fill", "transparent")
        option("titleText").takeIf { it != "auto" }?.let { put("titleText", it) }
        if (option("cover") == "card") put("topGap", "none")
    }

/** What reaches out to the sides of a Modal goes [padX] far. */
@Composable
private fun InModal(
    padX: Dp,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalDSPageMargin provides padX, LocalDSToEdge provides padX, content = content)

/** Slides up over the page. A [card] starts under the status bar and shows the page over its round corners. */
@Composable
private fun BoxScope.ModalPanel(
    title: String,
    card: Boolean,
    color: Color,
    radius: Dp,
    motion: OverlayMotion,
    onDismiss: () -> Unit,
    modifier: Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val space = DSTheme.space
    val inline = LocalInlineOverlay.current != null
    val flat = CornerSize(0.dp)
    val dismiss by rememberUpdatedState(onDismiss)
    var height by remember { mutableIntStateOf(0) }
    val sides = if (inline) WindowInsets(0) else WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)
    val status = if (inline) WindowInsets(0) else WindowInsets.safeDrawing.only(WindowInsetsSides.Top)
    val below =
        when {
            inline -> Modifier.padding(top = space.xl)
            else -> Modifier.windowInsetsPadding(status.union(WindowInsets(top = space.xl)))
        }
    DSContainer(
        fill = DSFill(color, DSTheme.colors.text),
        shape = dsShape(radius).copy(bottomStart = flat, bottomEnd = flat),
        modifier =
            Modifier
                .align(Alignment.BottomCenter)
                .then(if (card) below.widthIn(max = DSTheme.size.touch * MAX_WIDTH_TOUCHES) else Modifier)
                .fillMaxSize()
                .onSizeChanged { height = it.height }
                .graphicsLayer { translationY = (1f - motion.fraction).coerceAtLeast(0f) * height }
                .semantics {
                    paneTitle = title
                    dismiss {
                        dismiss()
                        true
                    }
                }.outsideTap {}
                .then(modifier),
        clipContent = true,
    ) {
        CompositionLocalProvider(LocalDSScreenColor provides color) {
            Column(
                Modifier
                    .fillMaxSize()
                    .then(if (card) Modifier.consumeWindowInsets(status).padding(top = space.sm) else Modifier)
                    .windowInsetsPadding(sides)
                    .then(if (inline) Modifier else Modifier.windowInsetsPadding(WindowInsets.ime)),
                content = content,
            )
        }
    }
}

/** At least [least] of room below, or as much as the system's bar needs. Over the keyboard a little is enough. */
@Composable
private fun Modifier.footRoom(least: Dp): Modifier {
    val little = DSTheme.space.sm
    return padding(bottom = little).windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets(bottom = least - little)))
}

private const val MAX_WIDTH_TOUCHES = 14
