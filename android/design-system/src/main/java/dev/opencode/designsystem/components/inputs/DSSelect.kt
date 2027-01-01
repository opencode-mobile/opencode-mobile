package dev.opencode.designsystem.components.inputs

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.LocalInlineOverlay
import dev.opencode.designsystem.components.overlays.MenuPanel
import dev.opencode.designsystem.components.primitives.DSThumbnail
import dev.opencode.designsystem.components.primitives.LocalDSThumbnail
import dev.opencode.designsystem.components.primitives.RoundMark
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSOverTint
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.dsPointer
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.draw.indication
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSSelectShape { field, chip }

/**
 * A field, or a chip, that opens a menu to pick one of the [options]. [value] is null before the first choice. [leading] is one `DSAvatar`,
 * `DSImage` or `DSIcon` before the value that shows what is chosen; the value says the same, so a screen reader skips it.
 */
@Composable
fun DSSelect(
    options: List<String>,
    value: String?,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    shape: DSSelectShape = DSSelectShape.field,
    enabled: Boolean = true,
    error: Boolean = false,
    accessibilityLabel: String? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val field = shape == DSSelectShape.field
    val fillWidth = if (field) Modifier.fillMaxWidth() else Modifier
    val name = accessibilityLabel ?: LocalFormField.current?.label ?: placeholder
    val items =
        options.map { option -> DSMenuItem(option, DSMenuItemKind.checked, checked = option == value) { onValueChange(option) } }
    if (LocalInlineOverlay.current != null) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            SelectTrigger(value, placeholder, shape, isOpen = true, enabled, error, accessibilityLabel, leading = leading) {}
            MenuPanel(listOf(items), {}, name, fillWidth)
        }
        return
    }
    DSMenu(open, { open = false }, listOf(items), name, modifier.then(fillWidth), matchAnchorWidth = field) {
        SelectTrigger(value, placeholder, shape, open, enabled, error, accessibilityLabel, leading = leading) { open = true }
    }
}

@Composable
private fun SelectTrigger(
    value: String?,
    placeholder: String,
    shape: DSSelectShape,
    isOpen: Boolean,
    enabled: Boolean,
    isError: Boolean,
    accessibilityLabel: String?,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
    onOpen: () -> Unit,
) {
    val style = DSTheme.component("select")
    val press = rememberInputPress(enabled)
    val form = LocalFormField.current
    val wrong = isError || form?.error != null
    val message = form?.error.orEmpty()
    val named =
        Modifier.inputLabel(accessibilityLabel).semantics {
            stateDescription = value ?: placeholder
            if (wrong) error(message)
        }
    val indicator = style.option("indicator")
    val accent = DSTheme.colors.accentText.takeIf { style.option("indicatorColor") == "accent" }
    if (shape == DSSelectShape.chip) {
        ChipFrame(onOpen, value != null, press, Role.DropdownList, modifier.then(named), wrong) { chips ->
            leading?.let { SelectLeading(inChip = true, it) }
            DSLabel(value ?: placeholder, chips.text("text"), Modifier.weight(1f, fill = false), maxLines = 1)
            SelectIndicator(indicator, accent ?: LocalDSContentColor.current)
        }
        return
    }
    val row = LocalFieldRow.current
    row?.Tells(isInUse = isOpen, isWrong = wrong)
    val look = row?.look ?: style.inputLook()
    val colors = DSTheme.colors
    val frame =
        if (row == null) {
            Modifier.fieldFrame(look, focused = isOpen || press.focused, isError = wrong, press = press)
        } else {
            Modifier.rowFrame(row, ring = press.focused, press = press)
        }
    Row(
        modifier =
            modifier
                .then(named)
                .fillMaxWidth()
                .focusShape()
                .dsPointer(press.takesInput)
                .clickable(
                    interactionSource = press.interactions,
                    indication = press.indication(DSOverTint(row?.place?.shape(look.radius) ?: look.shape, colors.text)),
                    enabled = press.takesInput,
                    role = Role.DropdownList,
                    onClick = onOpen,
                ).dsDisabled(!press.enabled)
                .then(frame)
                .defaultMinSize(minHeight = look.height)
                .padding(horizontal = look.padX),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InField {
            leading?.let { SelectLeading(inChip = false, it) }
            DSLabel(
                text = value ?: placeholder,
                type = (row?.style ?: style).text("text"),
                modifier = Modifier.weight(1f).padding(vertical = if (row == null) DSTheme.space.none else DSTheme.space.sm),
                color = if (value == null) look.ink(colors).placeholder else colors.text,
                maxLines = 1,
            )
            SelectIndicator(indicator, accent ?: colors.textMuted)
        }
    }
}

/** What shows the choice before the value, a picture `iconLg` wide. A round one stands as far from the start of a chip as from its top. */
@Composable
private fun SelectLeading(
    inChip: Boolean,
    content: @Composable () -> Unit,
) {
    val side = DSTheme.size.iconLg
    val space = DSTheme.space
    CompositionLocalProvider(LocalDSThumbnail provides DSThumbnail(side, side, set = true, avatarSide = side)) {
        Layout(content, Modifier.clearAndSetSemantics {}) { measurables, constraints ->
            val mark = measurables.firstOrNull()
            val part = mark?.measure(constraints.copy(minWidth = 0, minHeight = 0)) ?: return@Layout layout(0, 0) {}
            val round = inChip && mark.parentData == RoundMark
            // From the chip's `md` and `xs` round a glyph to `sm` at both sides.
            val before = if (round) (space.sm - space.md).roundToPx() else 0
            val after = if (round) (space.sm - space.xs).roundToPx() else 0
            layout((part.width + before + after).coerceAtLeast(0), part.height) { part.placeRelative(before, 0) }
        }
    }
}

/** `chevron` is one open arrow, `caret` a small solid triangle, `arrows` a pair pointing up and down. */
@Composable
private fun SelectIndicator(
    kind: String,
    color: Color,
) {
    val icon = DSTheme.size.iconSm
    when (kind) {
        "caret" ->
            Box(
                Modifier.size(icon * CARET_WIDTH, icon * CARET_HEIGHT).drawBehind {
                    val triangle =
                        Path().apply {
                            lineTo(size.width, 0f)
                            lineTo(size.width / 2, size.height)
                            close()
                        }
                    drawPath(triangle, color)
                },
            )
        "arrows" ->
            Box(Modifier.size(icon, icon * (2 - 4 * ARROWS_OVERLAP))) {
                DSGlyphMark(DSGlyph.chevronUp, icon, Modifier.align(Alignment.TopStart).offset(y = -icon * ARROWS_OVERLAP), color)
                DSGlyphMark(DSGlyph.chevronDown, icon, Modifier.align(Alignment.BottomStart).offset(y = icon * ARROWS_OVERLAP), color)
            }
        else -> DSGlyphMark(DSGlyph.chevronDown, icon, color = color)
    }
}

// Shares of the small icon size.
private const val CARET_WIDTH = 0.7f
private const val CARET_HEIGHT = 0.42f

/** How much of each arrow's empty edge the pair drops, above and below. */
private const val ARROWS_OVERLAP = 0.18f
