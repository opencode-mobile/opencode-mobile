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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.error
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import dev.opencode.designsystem.components.overlays.DSMenu
import dev.opencode.designsystem.components.overlays.DSMenuItem
import dev.opencode.designsystem.components.overlays.DSMenuItemKind
import dev.opencode.designsystem.components.overlays.LocalInlineOverlay
import dev.opencode.designsystem.components.overlays.MenuPanel
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.InField
import dev.opencode.designsystem.draw.dsDisabled
import dev.opencode.designsystem.draw.focusShape
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.LocalDSContentColor

enum class DSSelectShape { field, chip }

/** A field, or a chip, that opens a menu to pick one of the [options]. [value] is null before the first choice. */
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
) {
    var open by rememberSaveable { mutableStateOf(false) }
    val field = shape == DSSelectShape.field
    val fillWidth = if (field) Modifier.fillMaxWidth() else Modifier
    val name = accessibilityLabel ?: LocalFormField.current?.label ?: placeholder
    val items =
        options.map { option -> DSMenuItem(option, DSMenuItemKind.checked, checked = option == value) { onValueChange(option) } }
    if (LocalInlineOverlay.current != null) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            SelectTrigger(value, placeholder, shape, isOpen = true, enabled, error, accessibilityLabel) {}
            MenuPanel(listOf(items), {}, name, fillWidth)
        }
        return
    }
    DSMenu(open, { open = false }, listOf(items), name, modifier.then(fillWidth), matchAnchorWidth = field) {
        SelectTrigger(value, placeholder, shape, open, enabled, error, accessibilityLabel) { open = true }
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
    if (shape == DSSelectShape.chip) {
        ChipFrame(onOpen, value != null, press, Role.DropdownList, modifier.then(named), wrong) { chips ->
            DSLabel(value ?: placeholder, chips.text("text"), Modifier.weight(1f, fill = false), maxLines = 1)
            SelectIndicator(indicator, LocalDSContentColor.current)
        }
        return
    }
    val look = style.inputLook()
    val colors = DSTheme.colors
    Row(
        modifier =
            modifier
                .then(named)
                .fillMaxWidth()
                .focusShape()
                .clickable(
                    interactionSource = press.interactions,
                    indication = null,
                    enabled = press.takesInput,
                    role = Role.DropdownList,
                    onClick = onOpen,
                ).dsDisabled(!press.enabled)
                .fieldFrame(look, focused = isOpen || press.focused, isError = wrong, press = press)
                .defaultMinSize(minHeight = look.height)
                .padding(horizontal = look.padX),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        InField {
            DSLabel(
                text = value ?: placeholder,
                type = style.text("text"),
                modifier = Modifier.weight(1f),
                color = if (value == null) colors.textFaint else colors.text,
                maxLines = 1,
            )
            SelectIndicator(indicator, colors.textMuted)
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
