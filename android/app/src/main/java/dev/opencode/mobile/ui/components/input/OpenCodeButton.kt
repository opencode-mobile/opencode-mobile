package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonShape
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSButtonWidth
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonShape
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.actions.DSLink
import dev.opencode.designsystem.components.actions.LocalDSCircle
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLinkLook
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

private const val OPEN_CODE_BUTTON_PILL_MIN_LABEL_SCALE = 0.7f

sealed interface OpenCodeButtonVariant {
    data class FullWidthText(
        val title: String,
    ) : OpenCodeButtonVariant

    data class CompactText(
        val title: String,
    ) : OpenCodeButtonVariant

    /**
     * Fully rounded ends, hugging its label. The label stays on one line at any text size: it
     * shrinks first, then truncates.
     */
    data class PillText(
        val title: String,
    ) : OpenCodeButtonVariant

    data class Link(
        val title: String,
    ) : OpenCodeButtonVariant

    data class IconSquare(
        val imageVector: ImageVector,
        val contentDescription: String? = null,
    ) : OpenCodeButtonVariant

    data class IconCircle(
        val imageVector: ImageVector,
        val contentDescription: String? = null,
    ) : OpenCodeButtonVariant

    data class IconCircleText(
        val text: String,
        val contentDescription: String? = null,
    ) : OpenCodeButtonVariant
}

enum class OpenCodeButtonContrast {
    High,
    Low,
    Accent,
    Destructive,

    /**
     * Text only: no fill and no hairline, secondary ink, the same height as other buttons. The
     * quiet way out next to a primary action (Close while waiting).
     */
    Text,
}

enum class OpenCodeButtonSize {
    Large,
    Medium,
}

/**
 * A button drawn by the Design System library. A press shows Material's ripple in the colour of what is around the button. A disabled
 * Accent button shrinks a little and springs back when it is enabled again.
 */
@Composable
fun OpenCodeButton(
    variant: OpenCodeButtonVariant,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contrast: OpenCodeButtonContrast = OpenCodeButtonContrast.High,
    size: OpenCodeButtonSize = OpenCodeButtonSize.Medium,
    onLongClick: (() -> Unit)? = null,
) {
    val look = ButtonLook(modifier, enabled, contrast, size, onLongClick)
    // The words of a link are not cut to a shape.
    val isLink = variant is OpenCodeButtonVariant.Link
    OpenCodeLibraryPress(
        ring = LinkRing.takeIf { isLink },
        before = { shape, _ -> Modifier.clip(shape).openCodeLibraryControl() },
        ink = if (isLink) LocalContentColor.current else contrast.ink,
    ) {
        when (variant) {
            is OpenCodeButtonVariant.FullWidthText -> TextButton(variant.title, onClick, look, width = DSButtonWidth.fill)
            is OpenCodeButtonVariant.CompactText -> TextButton(variant.title, onClick, look, maxLines = 1)
            is OpenCodeButtonVariant.PillText -> TextButton(variant.title, onClick, look, maxLines = 1, shape = DSButtonShape.pill)
            is OpenCodeButtonVariant.Link -> DSLink(variant.title, onClick, modifier, enabled = enabled, look = DSLinkLook.strong)
            is OpenCodeButtonVariant.IconSquare ->
                IconButton(variant.imageVector.requiredGlyph, null, variant.contentDescription, onClick, look, DSIconButtonShape.square)
            is OpenCodeButtonVariant.IconCircle ->
                IconButton(variant.imageVector.requiredGlyph, null, variant.contentDescription, onClick, look, DSIconButtonShape.circle)
            is OpenCodeButtonVariant.IconCircleText ->
                IconButton(null, variant.text, variant.contentDescription, onClick, look, DSIconButtonShape.circle)
        }
    }
}

private val LinkRing: @Composable (Shape, Boolean) -> Modifier = { _, enabled -> Modifier.openCodeFocusRing(OpenCodeSmallShape, enabled) }

/** The colour of a button's own words, which its ripple is in. */
internal val OpenCodeButtonContrast.ink: Color
    @Composable
    get() =
        when (this) {
            OpenCodeButtonContrast.High -> MaterialTheme.colorScheme.surface
            OpenCodeButtonContrast.Low -> MaterialTheme.colorScheme.onSurface
            OpenCodeButtonContrast.Accent -> openCodeColor("text-on-brand-base")
            OpenCodeButtonContrast.Destructive -> DSTheme.colors.onDanger
            OpenCodeButtonContrast.Text -> openCodeColor("text-base")
        }

/** What all variants but the link have in common. */
private class ButtonLook(
    val modifier: Modifier,
    val enabled: Boolean,
    val contrast: OpenCodeButtonContrast,
    val size: OpenCodeButtonSize,
    val onLongClick: (() -> Unit)?,
)

@Composable
private fun TextButton(
    title: String,
    onClick: () -> Unit,
    look: ButtonLook,
    width: DSButtonWidth = DSButtonWidth.hug,
    maxLines: Int = Int.MAX_VALUE,
    shape: DSButtonShape = DSButtonShape.auto,
) = DSButton(
    label = title,
    onClick = onClick,
    modifier = look.modifier,
    emphasis =
        when (look.contrast) {
            OpenCodeButtonContrast.High -> DSButtonEmphasis.primary
            OpenCodeButtonContrast.Low -> DSButtonEmphasis.secondary
            OpenCodeButtonContrast.Accent -> DSButtonEmphasis.accent
            OpenCodeButtonContrast.Destructive -> DSButtonEmphasis.danger
            OpenCodeButtonContrast.Text -> DSButtonEmphasis.tertiary
        },
    size = if (look.size == OpenCodeButtonSize.Large) DSButtonSize.regular else DSButtonSize.medium,
    width = width,
    enabled = look.enabled,
    shape = shape,
    maxLines = maxLines,
    minScale = if (shape == DSButtonShape.pill) OPEN_CODE_BUTTON_PILL_MIN_LABEL_SCALE else 1f,
    longPress = look.onLongClick,
)

@Composable
private fun IconButton(
    glyph: DSGlyph?,
    letters: String?,
    contentDescription: String?,
    onClick: () -> Unit,
    look: ButtonLook,
    shape: DSIconButtonShape,
) = CompositionLocalProvider(LocalDSCircle provides CircleShape) {
    DSIconButton(
        glyph = glyph,
        accessibilityLabel = contentDescription.orEmpty(),
        onClick = onClick,
        modifier = look.modifier,
        emphasis =
            when (look.contrast) {
                OpenCodeButtonContrast.High -> DSIconButtonEmphasis.primary
                OpenCodeButtonContrast.Low -> DSIconButtonEmphasis.secondary
                OpenCodeButtonContrast.Accent -> DSIconButtonEmphasis.accent
                OpenCodeButtonContrast.Destructive -> DSIconButtonEmphasis.danger
                OpenCodeButtonContrast.Text -> DSIconButtonEmphasis.tertiary
            },
        size = if (look.size == OpenCodeButtonSize.Large) DSIconButtonSize.match else DSIconButtonSize.regular,
        enabled = look.enabled,
        shape = shape,
        letters = letters,
        longPress = look.onLongClick,
    )
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonFullWidthPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.FullWidthText("Run"),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonCompactPreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.CompactText("Build"),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Preview(showBackground = true, fontScale = 2f)
@Composable
private fun OpenCodeButtonPillPreview() {
    OpenCodeTheme(darkTheme = false) {
        Column(modifier = Modifier.width(180.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.PillText("Insert"),
                size = OpenCodeButtonSize.Large,
                onClick = {},
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.PillText("Alle Aufnahmen einfügen"),
                size = OpenCodeButtonSize.Large,
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonIconPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconSquare(OpenCodeIcons.ArrowUpward, "Send"),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonIconCirclePreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ArrowUpward, "Send"),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonIconCircleTextPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircleText("/", "Open commands"),
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonLowContrastPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.IconCircle(OpenCodeIcons.ArrowUpward, "Attach context"),
            contrast = OpenCodeButtonContrast.Low,
            onClick = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonTextContrastPreview() {
    OpenCodeTheme(darkTheme = true) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText("Close"),
                contrast = OpenCodeButtonContrast.Text,
                onClick = {},
            )
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText("Close"),
                contrast = OpenCodeButtonContrast.Text,
                enabled = false,
                onClick = {},
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeButtonDisabledPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeButton(
            variant = OpenCodeButtonVariant.FullWidthText("Run"),
            enabled = false,
            onClick = {},
        )
    }
}
