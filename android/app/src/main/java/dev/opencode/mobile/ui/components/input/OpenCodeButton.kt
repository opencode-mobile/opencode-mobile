package dev.opencode.mobile.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.theme.OpenCodePillShape
import dev.opencode.mobile.theme.OpenCodeSmallShape
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val OpenCodeButtonCornerRadius = OpenCodeSmallShape
internal val OpenCodeButtonBorderWidth = 1.dp
internal val OpenCodeButtonTextHorizontalPadding = 14.dp
internal val OpenCodeButtonTextVerticalPadding = 10.dp
private val OpenCodeButtonFullMinHeight = 48.dp
internal val OpenCodeButtonCompactMinHeight = 40.dp
private val OpenCodeButtonIconSquareSize = 40.dp
private val OpenCodeButtonIconCircleSize = 40.dp
private val OpenCodeButtonIconSize = 18.dp
private val OpenCodeButtonPillMinWidth = 96.dp
private val OpenCodeButtonPillHorizontalPadding = 18.dp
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

    /** [Low] without the hairline, for icon buttons that sit beside a leading title. */
    Quiet,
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

@OptIn(ExperimentalFoundationApi::class)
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
    if (variant is OpenCodeButtonVariant.Link) {
        Text(
            text = variant.title,
            modifier =
                modifier
                    .openCodeFocusRing(OpenCodeButtonCornerRadius, enabled)
                    .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
            style =
                MaterialTheme.typography.bodyMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    textDecoration = TextDecoration.Underline,
                ),
            color = if (enabled) openCodeColor("text-strong") else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        return
    }
    val targetColors = openCodeButtonColors(contrast, enabled)
    val targetContainer = targetColors.container
    val targetBorder = targetColors.border
    val targetContent = targetColors.content
    val isAccent = contrast == OpenCodeButtonContrast.Accent
    val accentColorSpring =
        spring<Color>(
            dampingRatio = 0.68f,
            stiffness = Spring.StiffnessMediumLow,
        )
    val animatedContainer by animateColorAsState(
        targetValue = targetContainer,
        animationSpec = accentColorSpring,
        label = "OpenCodeButton container",
    )
    val animatedBorder by animateColorAsState(
        targetValue = targetBorder,
        animationSpec = accentColorSpring,
        label = "OpenCodeButton border",
    )
    val animatedContent by animateColorAsState(
        targetValue = targetContent,
        animationSpec = accentColorSpring,
        label = "OpenCodeButton content",
    )
    val containerColor = if (isAccent) animatedContainer else targetContainer
    val borderColor = if (isAccent) animatedBorder else targetBorder
    val contentColor = if (isAccent) animatedContent else targetContent
    val accentScale by animateFloatAsState(
        targetValue = if (isAccent && !enabled) 0.96f else 1f,
        animationSpec =
            spring(
                dampingRatio = 0.68f,
                stiffness = Spring.StiffnessMediumLow,
            ),
        label = "OpenCodeButton accent scale",
    )

    val variantMinHeight =
        when (size) {
            OpenCodeButtonSize.Large -> OpenCodeButtonFullMinHeight
            OpenCodeButtonSize.Medium -> OpenCodeButtonCompactMinHeight
        }
    val iconSize =
        when (size) {
            OpenCodeButtonSize.Large -> 48.dp
            OpenCodeButtonSize.Medium -> 40.dp
        }
    val variantModifier =
        when (variant) {
            is OpenCodeButtonVariant.FullWidthText -> Modifier.fillMaxWidth().defaultMinSize(minHeight = variantMinHeight)
            is OpenCodeButtonVariant.CompactText -> Modifier.defaultMinSize(minHeight = variantMinHeight)
            is OpenCodeButtonVariant.PillText ->
                Modifier.defaultMinSize(minWidth = OpenCodeButtonPillMinWidth, minHeight = variantMinHeight)
            is OpenCodeButtonVariant.IconSquare -> Modifier.size(iconSize)
            is OpenCodeButtonVariant.IconCircle -> Modifier.size(iconSize)
            is OpenCodeButtonVariant.IconCircleText -> Modifier.size(iconSize)
            is OpenCodeButtonVariant.Link -> Modifier
        }
    val shape =
        when (variant) {
            is OpenCodeButtonVariant.IconCircle -> CircleShape
            is OpenCodeButtonVariant.IconCircleText -> CircleShape
            is OpenCodeButtonVariant.PillText -> OpenCodePillShape
            else -> OpenCodeButtonCornerRadius
        }

    val haptic = LocalHapticFeedback.current
    // Icon-only buttons carry their label on the clickable node itself, so it is
    // announced (and listed by accessibility tooling) whether or not it is enabled.
    val iconLabel =
        when (variant) {
            is OpenCodeButtonVariant.IconSquare -> variant.contentDescription
            is OpenCodeButtonVariant.IconCircle -> variant.contentDescription
            is OpenCodeButtonVariant.IconCircleText -> variant.contentDescription
            else -> null
        }
    val clickable =
        if (onLongClick != null) {
            Modifier.combinedClickable(
                enabled = enabled,
                role = Role.Button,
                onClick = onClick,
                onLongClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onLongClick()
                },
            )
        } else {
            Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick)
        }
    val interaction =
        iconLabel?.let { label -> clickable.semantics { contentDescription = label } } ?: clickable
    Surface(
        modifier =
            modifier
                .then(variantModifier)
                .graphicsLayer {
                    scaleX = accentScale
                    scaleY = accentScale
                }.clip(shape)
                .openCodeFocusRing(shape, enabled)
                .openCodeSecondaryClick(enabled = enabled && onLongClick != null) { onLongClick?.invoke() }
                .then(interaction),
        shape = shape,
        color = containerColor,
        contentColor = contentColor,
        border = BorderStroke(OpenCodeButtonBorderWidth, borderColor),
    ) {
        when (variant) {
            is OpenCodeButtonVariant.FullWidthText ->
                Box(
                    modifier =
                        Modifier.padding(
                            horizontal = OpenCodeButtonTextHorizontalPadding,
                            vertical = OpenCodeButtonTextVerticalPadding,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = variant.title, style = MaterialTheme.typography.labelLarge)
                }
            is OpenCodeButtonVariant.CompactText ->
                Box(
                    modifier =
                        Modifier.padding(
                            horizontal = OpenCodeButtonTextHorizontalPadding,
                            vertical = OpenCodeButtonTextVerticalPadding,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = variant.title,
                        style = MaterialTheme.typography.labelLarge,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                    )
                }
            is OpenCodeButtonVariant.PillText -> PillLabel(title = variant.title, color = contentColor)
            is OpenCodeButtonVariant.IconSquare ->
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = variant.imageVector,
                        contentDescription = null,
                        modifier = Modifier.size(OpenCodeButtonIconSize),
                        tint = contentColor,
                    )
                }
            is OpenCodeButtonVariant.IconCircle ->
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = variant.imageVector,
                        contentDescription = null,
                        modifier = Modifier.size(OpenCodeButtonIconSize),
                        tint = contentColor,
                    )
                }
            is OpenCodeButtonVariant.IconCircleText ->
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = variant.text,
                        style = MaterialTheme.typography.titleMedium,
                        color = contentColor,
                    )
                }
            is OpenCodeButtonVariant.Link -> Unit
        }
    }
}

@Composable
private fun PillLabel(
    title: String,
    color: Color,
) {
    val style = MaterialTheme.typography.labelLarge
    Box(
        modifier =
            Modifier.padding(
                horizontal = OpenCodeButtonPillHorizontalPadding,
                vertical = OpenCodeButtonTextVerticalPadding,
            ),
        contentAlignment = Alignment.Center,
    ) {
        BasicText(
            text = title,
            style = style.copy(color = color, textAlign = TextAlign.Center),
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis,
            autoSize =
                TextAutoSize.StepBased(
                    minFontSize = style.fontSize * OPEN_CODE_BUTTON_PILL_MIN_LABEL_SCALE,
                    maxFontSize = style.fontSize,
                ),
        )
    }
}

/** Fill, border and content colors of a filled [OpenCodeButton]; [OpenCodeSplitButton] shares them. */
internal data class OpenCodeButtonColors(
    val container: Color,
    val border: Color,
    val content: Color,
)

@Composable
internal fun openCodeButtonColors(
    contrast: OpenCodeButtonContrast,
    enabled: Boolean,
): OpenCodeButtonColors {
    if (contrast == OpenCodeButtonContrast.Text) {
        // No fill or hairline in any state; press feedback is the clickable's ripple, as for Low.
        return OpenCodeButtonColors(
            container = Color.Transparent,
            border = Color.Transparent,
            content = openCodeColor(if (enabled) "text-base" else "text-weak"),
        )
    }
    if (contrast == OpenCodeButtonContrast.Quiet) {
        return OpenCodeButtonColors(
            container = MaterialTheme.colorScheme.surfaceVariant,
            border = Color.Transparent,
            content = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    val disabledAccent = lerp(openCodeColor("surface-raised-base"), openCodeColor("interactive"), 0.10f)
    return OpenCodeButtonColors(
        container =
            when {
                !enabled && contrast == OpenCodeButtonContrast.Accent -> disabledAccent
                !enabled -> MaterialTheme.colorScheme.surfaceVariant
                contrast == OpenCodeButtonContrast.Low -> MaterialTheme.colorScheme.surfaceVariant
                contrast == OpenCodeButtonContrast.Accent -> openCodeColor("interactive")
                contrast == OpenCodeButtonContrast.Destructive -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        border =
            when {
                !enabled && contrast == OpenCodeButtonContrast.Accent -> disabledAccent
                !enabled -> MaterialTheme.colorScheme.outlineVariant
                contrast == OpenCodeButtonContrast.Low -> MaterialTheme.colorScheme.outlineVariant
                contrast == OpenCodeButtonContrast.Accent -> openCodeColor("interactive")
                contrast == OpenCodeButtonContrast.Destructive -> MaterialTheme.colorScheme.error
                else -> MaterialTheme.colorScheme.onSurface
            },
        content =
            when {
                !enabled && contrast == OpenCodeButtonContrast.Accent -> openCodeColor("text-weak")
                !enabled -> MaterialTheme.colorScheme.onSurfaceVariant
                contrast == OpenCodeButtonContrast.Low -> MaterialTheme.colorScheme.onSurface
                contrast == OpenCodeButtonContrast.Accent -> openCodeColor("text-on-brand-base")
                contrast == OpenCodeButtonContrast.Destructive -> MaterialTheme.colorScheme.onError
                else -> MaterialTheme.colorScheme.surface
            },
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
