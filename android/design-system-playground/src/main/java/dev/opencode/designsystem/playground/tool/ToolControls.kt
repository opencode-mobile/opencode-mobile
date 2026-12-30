package dev.opencode.designsystem.playground.tool

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.LocalTextSelectionColors
import androidx.compose.foundation.text.selection.TextSelectionColors
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSPlainGlyph
import dev.opencode.designsystem.components.layout.dsFocusShape
import dev.opencode.designsystem.spec.DSGlyph

/** The corners of a control and a row, of a track, and of a stage. */
internal object ToolRadius {
    val control = 6.dp
    val track = 8.dp
    val stage = 10.dp
}

private val RING = 2.dp

/** Room round a control for the ring that shows the focus. */
internal val TOOL_RING_ROOM = RING * 2

/** One glyph of the library's set, in the tool's own line. */
@Composable
internal fun ToolGlyph(
    glyph: DSGlyph,
    modifier: Modifier = Modifier,
    size: Dp = 16.dp,
    color: Color = Tool.colors.muted,
) = DSPlainGlyph(glyph, size, color, line = 1.5.dp, modifier)

/**
 * Makes something of the tool a control: a quiet fill while it is pressed or under the mouse, and the tool's ring for a keyboard's
 * focus, round it or, where neighbours and edges would cut it, [inside]. Compose takes a touch in the 48 units round a smaller one.
 */
@Composable
internal fun Modifier.toolControl(
    onClick: () -> Unit,
    radius: Dp = ToolRadius.control,
    role: Role? = Role.Button,
    inside: Boolean = false,
    ground: Color = Color.Transparent,
    semantics: Modifier = Modifier,
): Modifier {
    val interactions = remember { MutableInteractionSource() }
    val pressed by interactions.collectIsPressedAsState()
    val hovered by interactions.collectIsHoveredAsState()
    val focused by interactions.collectIsFocusedAsState()
    val colors = Tool.colors
    val shape = RoundedCornerShape(radius)
    val tint =
        when {
            pressed -> colors.fill
            hovered -> colors.hover
            else -> Color.Transparent
        }
    return dsFocusShape(if (inside) 0.dp else TOOL_RING_ROOM)
        .toolRing(focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard, radius, inside)
        .background(ground, shape)
        .background(tint, shape)
        .clickable(interactions, indication = null, role = role, onClick = onClick)
        .then(semantics)
}

/** The ring round what has the focus: 2 wide and 2 clear of it. */
@Composable
internal fun Modifier.toolRing(
    shows: Boolean,
    radius: Dp = ToolRadius.control,
    inside: Boolean = false,
): Modifier {
    val color = Tool.colors.focus
    return drawWithContent {
        drawContent()
        if (!shows) return@drawWithContent
        val width = RING.toPx()
        val out = if (inside) -width / 2 else width * 1.5f
        drawRoundRect(
            color = color,
            topLeft = Offset(-out, -out),
            size = Size(size.width + out * 2, size.height + out * 2),
            cornerRadius = CornerRadius((radius.toPx() + out).coerceAtLeast(0f)),
            style = Stroke(width),
        )
    }
}

/** A line between parts of the tool. */
@Composable
internal fun ToolLine(modifier: Modifier = Modifier) = Spacer(modifier.fillMaxWidth().height(1.dp).background(Tool.colors.line))

/** A button with nothing round it. Its words stand [TOOL_BUTTON_PAD] in from its sides. */
@Composable
internal fun ToolButton(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    glyph: DSGlyph? = null,
    color: Color = Tool.colors.text,
    contentDescription: String? = null,
) = ToolRow(
    modifier
        .toolControl(
            onClick,
            semantics = Modifier.semantics { contentDescription?.let { this.contentDescription = it } },
        ).heightIn(min = 32.dp)
        .padding(horizontal = TOOL_BUTTON_PAD, vertical = 4.dp),
) {
    glyph?.let { ToolGlyph(it) }
    ToolText(label, color = color)
}

internal val TOOL_BUTTON_PAD = 8.dp

/** A button with only a [glyph]. [label] is what a screen reader says. */
@Composable
internal fun ToolGlyphButton(
    glyph: DSGlyph,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) = Box(
    modifier.toolControl(onClick, semantics = Modifier.semantics { contentDescription = label }).size(32.dp),
    Alignment.Center,
) { ToolGlyph(glyph) }

/** Nothing to see. A screen reader says [text] whenever it changes, and not what it is at first. */
@Composable
internal fun ToolSays(text: String) {
    val first = remember { text }
    var changed by remember { mutableStateOf(false) }
    if (text != first) changed = true
    Box(
        // Its own size in any place: a larger one over a page would hide that page from a screen reader.
        Modifier.requiredSize(1.dp).semantics {
            liveRegion = LiveRegionMode.Polite
            if (changed) contentDescription = text
        },
    )
}

@Composable
internal fun ToolRow(
    modifier: Modifier = Modifier,
    gap: Dp = 6.dp,
    content: @Composable RowScope.() -> Unit,
) = Row(modifier, Arrangement.spacedBy(gap), Alignment.CenterVertically, content)

/** The field that filters a list. It has a line round it, as the only kind of control that has. */
@Composable
internal fun ToolSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
) {
    val colors = Tool.colors
    val interactions = remember { MutableInteractionSource() }
    val focused by interactions.collectIsFocusedAsState()
    val shape = RoundedCornerShape(ToolRadius.control)
    val byKeys = focused && LocalInputModeManager.current.inputMode == InputMode.Keyboard
    CompositionLocalProvider(LocalTextSelectionColors provides TextSelectionColors(colors.text, colors.text.copy(alpha = 0.2f))) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            modifier =
                modifier
                    .fillMaxWidth()
                    .dsFocusShape(TOOL_RING_ROOM)
                    .toolRing(byKeys)
                    .semantics { contentDescription = placeholder },
            textStyle = ToolType.ui.copy(color = colors.text),
            singleLine = true,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            cursorBrush = SolidColor(colors.text),
            interactionSource = interactions,
        ) { field ->
            ToolRow(
                Modifier.toolEdge(shape, if (focused) colors.faint else colors.edge).heightIn(min = 40.dp).padding(start = 12.dp),
                gap = 8.dp,
            ) {
                ToolGlyph(DSGlyph.search)
                Box(Modifier.weight(1f).padding(vertical = 8.dp)) {
                    if (value.isEmpty()) ToolText(placeholder, color = colors.faint, maxLines = 1)
                    field()
                }
                if (value.isNotEmpty()) {
                    Box(
                        Modifier
                            .padding(end = 4.dp)
                            .toolControl({ onValueChange("") }, semantics = Modifier.semantics { contentDescription = "Clear" })
                            .padding(8.dp),
                    ) { ToolGlyph(DSGlyph.close) }
                }
            }
        }
    }
}
