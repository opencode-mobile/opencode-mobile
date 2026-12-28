package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.opencode.designsystem.components.layout.dsPageScroll
import dev.opencode.designsystem.spec.DSGlyph

/** A line of the tool round a stage or a field. */
@Composable
internal fun Modifier.toolEdge(
    shape: Shape,
    color: Color = Tool.colors.edge,
): Modifier = border(1.dp, color, shape)

/** A value with a small chevron that opens [options] to choose from. [framed], it has the line of a field round it. */
@Composable
internal fun ToolMenu(
    name: String,
    options: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    framed: Boolean = false,
    /** What a screen reader says in place of each option. */
    spoken: List<String> = options,
) = ToolMenuAnchor(name, options, chosen, onChoose, modifier, spoken) { open ->
    val shape = RoundedCornerShape(ToolRadius.control)
    ToolRow(
        Modifier
            .toolControl(open, role = Role.DropdownList, semantics = Modifier.menuSemantics(name, spoken.getOrNull(chosen)))
            .then(if (framed) Modifier.toolEdge(shape) else Modifier)
            .heightIn(min = 32.dp)
            .padding(horizontal = if (framed) 10.dp else TOOL_BUTTON_PAD, vertical = 4.dp),
    ) { MenuValue(options.getOrNull(chosen).orEmpty()) }
}

/** Has a screen reader say [spoken] where that is not the [text] that is drawn. */
internal fun Modifier.saysInstead(
    text: String,
    spoken: String,
): Modifier = if (spoken == text) this else clearAndSetSemantics { contentDescription = spoken }

internal fun Modifier.menuSemantics(
    name: String,
    value: String?,
): Modifier =
    semantics(mergeDescendants = true) {
        contentDescription = name
        value?.let { stateDescription = it }
    }

@Composable
internal fun RowScope.MenuValue(value: String) {
    ToolText(value, Modifier.weight(1f, fill = false), ToolType.strong, maxLines = 1)
    ToolGlyph(DSGlyph.chevronDown, size = 12.dp)
}

/** Opens a list of [options] under whatever [content] draws, which gets what opens it. */
@Composable
internal fun ToolMenuAnchor(
    name: String,
    options: List<String>,
    chosen: Int,
    onChoose: (Int) -> Unit,
    modifier: Modifier = Modifier,
    spoken: List<String> = options,
    content: @Composable (open: () -> Unit) -> Unit,
) {
    var isOpen by remember { mutableStateOf(false) }
    Box(modifier) {
        content { isOpen = true }
        if (isOpen) {
            val gap = with(LocalDensity.current) { 4.dp.roundToPx() }
            Popup(remember(gap) { UnderAnchor(gap) }, { isOpen = false }, PopupProperties(focusable = true)) {
                MenuPanel(name, options, spoken, chosen, { isOpen = false }) {
                    isOpen = false
                    onChoose(it)
                }
            }
        }
    }
}

@Composable
private fun MenuPanel(
    name: String,
    options: List<String>,
    spoken: List<String>,
    chosen: Int,
    onClose: () -> Unit,
    onChoose: (Int) -> Unit,
) {
    val colors = Tool.colors
    val shape = RoundedCornerShape(ToolRadius.track)
    val window = LocalWindowInfo.current.containerSize
    val most = with(LocalDensity.current) { (window.height * MOST_OF_WINDOW).toDp() }
    val scroll = rememberScrollState()
    val first = remember { FocusRequester() }
    var top by remember { mutableIntStateOf(0) }
    val byKeys = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    LaunchedEffect(Unit) {
        withFrameNanos {}
        // The choice stands in the middle of a list that is longer than the panel.
        scroll.scrollTo((top - scroll.viewportSize / 2).coerceAtLeast(0))
        if (byKeys) first.requestFocus()
    }
    Column(
        Modifier
            .shadow(12.dp, shape)
            .clip(shape)
            .background(colors.page)
            .toolEdge(shape)
            .width(IntrinsicSize.Max)
            .widthIn(min = 160.dp, max = 320.dp)
            .heightIn(max = most)
            .onKeyEvent { (it.key == Key.Escape).also { isEscape -> if (isEscape) onClose() } }
            .semantics { contentDescription = name }
            .dsPageScroll(scroll, edge = 4.dp)
            .padding(4.dp),
    ) {
        options.forEachIndexed { index, option ->
            val isChosen = index == chosen
            ToolRow(
                (if (index == chosen.coerceAtLeast(0)) Modifier.focusRequester(first) else Modifier)
                    .onPlaced { if (isChosen) top = it.positionInParent().y.toInt() }
                    .fillMaxWidth()
                    .toolControl(
                        { onChoose(index) },
                        inside = true,
                        semantics = Modifier.semantics { selected = isChosen }.saysInstead(option, spoken[index]),
                    ).heightIn(min = 40.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                gap = 16.dp,
            ) {
                ToolText(
                    option,
                    Modifier.weight(1f),
                    if (isChosen) ToolType.strong else ToolType.ui,
                    if (isChosen) colors.text else colors.muted,
                )
                ToolGlyph(DSGlyph.check, Modifier.alpha(if (isChosen) 1f else 0f), color = colors.text)
            }
        }
    }
}

private const val MOST_OF_WINDOW = 0.6f

/** Under the anchor, from its end edge or, in the first half of the window, its start edge; over it where there is no room under it. */
private class UnderAnchor(
    private val gap: Int,
) : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowSize: IntSize,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
    ): IntOffset {
        val middle = Alignment.CenterHorizontally.align(anchorBounds.width, windowSize.width, layoutDirection)
        val x = if (anchorBounds.left < middle) anchorBounds.left else anchorBounds.right - popupContentSize.width
        val under = anchorBounds.bottom + gap
        val y = if (under + popupContentSize.height <= windowSize.height) under else anchorBounds.top - gap - popupContentSize.height
        return IntOffset(
            x.coerceIn(gap, (windowSize.width - popupContentSize.width - gap).coerceAtLeast(gap)),
            y.coerceIn(0, (windowSize.height - popupContentSize.height).coerceAtLeast(0)),
        )
    }
}
