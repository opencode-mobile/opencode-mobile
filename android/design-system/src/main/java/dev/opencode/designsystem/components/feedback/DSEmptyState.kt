package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.layout.LocalDSScreenColor
import dev.opencode.designsystem.draw.DSContainer
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSTone
import dev.opencode.designsystem.draw.dsFill
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme

enum class DSEmptyStateKind { empty, error, noResults }

/**
 * What a screen shows when there is nothing to list, or loading failed. An action shows when it has a label, or as a control of the
 * caller's own: [actionContent] and [secondaryActionContent]. Without a [glyph] it shows the kind's own, and with [showsGlyph] off none.
 */
@Composable
fun DSEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    kind: DSEmptyStateKind = DSEmptyStateKind.empty,
    glyph: DSGlyph? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
    showsGlyph: Boolean = true,
    secondaryAction: String? = null,
    onSecondaryAction: () -> Unit = {},
    actionContent: (@Composable () -> Unit)? = null,
    secondaryActionContent: (@Composable () -> Unit)? = null,
    /** Whether a screen reader hears the title as a heading. */
    titleIsHeading: Boolean = true,
) {
    val style = DSTheme.component("emptyState")
    val space = DSTheme.space
    // A scaffold already has the page margin.
    val inScreen = LocalDSScreenColor.current != null
    val centered = style.option("align") == "center"
    val align = if (centered) TextAlign.Center else TextAlign.Start
    val bodyType = style.text("bodyText")
    val lineLength = with(LocalDensity.current) { (bodyType.text.fontSize * LINE_LENGTH).toDp() }
    val measured = if (style.option("bodyWidth") == "fill") Modifier else Modifier.widthIn(max = lineLength)
    val wide = if (style.option("actionWidth") == "fill") Modifier.fillMaxWidth() else Modifier

    Column(
        modifier =
            modifier.fillMaxWidth().padding(
                horizontal = if (inScreen) space.none else style.space("padX"),
                vertical = style.space("padY"),
            ),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
    ) {
        if (showsGlyph) {
            val under = style.gapAbove("iconGap", space.xs)
            EmptyStateGlyph(glyph ?: kind.glyph(), kind, style.option("iconContainer"), style.size("iconSize"), under)
        }
        DSLabel(title, style.text("titleText"), if (titleIsHeading) Modifier.semantics { heading() } else Modifier, align = align)
        body?.let {
            val above = style.gapAbove("bodyGap", space.none)
            DSLabel(it, bodyType, above.then(measured), color = DSTheme.colors.textMuted, align = align)
        }
        val above = style.gapAbove("actionGap", space.md)
        if (actionContent != null) {
            Box(above.then(wide)) { actionContent() }
        } else if (actionLabel != null) {
            val emphasis = kind.emphasis()
            // A see-through button lines its label up with the text above it.
            val flush = !centered && emphasis == DSButtonEmphasis.tertiary
            val reach = if (flush) DSTheme.component("button").space("padX") else space.none
            DSButton(actionLabel, onAction, above.outset(start = reach).then(wide), emphasis = emphasis)
        }
        val hasFirst = actionContent != null || actionLabel != null
        val aboveSecond = if (hasFirst) Modifier.padding(top = space.sm) else above
        if (secondaryActionContent != null) {
            Box(aboveSecond.then(wide)) { secondaryActionContent() }
        } else if (secondaryAction != null) {
            DSButton(secondaryAction, onSecondaryAction, aboveSecond.then(wide), emphasis = DSButtonEmphasis.secondary)
        }
    }
}

/** The room of the setting [key]. `auto` is `sm` and [more], each of which is rounded by itself. */
@Composable
private fun DSComponentStyle.gapAbove(
    key: String,
    more: Dp,
): Modifier {
    val space = DSTheme.space
    return when (option(key)) {
        "md" -> Modifier.padding(top = space.md)
        "lg" -> Modifier.padding(top = space.lg)
        else -> Modifier.padding(top = space.sm).padding(top = more)
    }
}

@Composable
private fun EmptyStateGlyph(
    glyph: DSGlyph,
    kind: DSEmptyStateKind,
    container: String,
    ownSize: Dp,
    /** The room under it, which stands in a [Spacer] of its own. */
    under: Modifier,
) {
    val failed = kind == DSEmptyStateKind.error
    // `iconSize` is for a glyph without a box.
    val size = if (container == "none") ownSize else DSTheme.size.iconLg
    if (container == "none") {
        DSGlyphMark(glyph, size, color = if (failed) DSTheme.colors.dangerText else DSTheme.colors.textMuted)
    } else {
        DSContainer(
            fill = dsFill(container, if (failed) DSTone.danger else DSTone.neutral),
            shape = DSTheme.component("surface").shape("radius"),
        ) {
            Box(Modifier.size(size * BOX), contentAlignment = Alignment.Center) { DSGlyphMark(glyph, size) }
        }
    }
    Spacer(under)
}

private fun DSEmptyStateKind.glyph(): DSGlyph =
    when (this) {
        DSEmptyStateKind.empty -> DSGlyph.inbox
        DSEmptyStateKind.error -> DSGlyph.warning
        DSEmptyStateKind.noResults -> DSGlyph.search
    }

/** Adding the first item is the screen's main action; trying again or clearing a search is not. */
private fun DSEmptyStateKind.emphasis(): DSButtonEmphasis =
    when (this) {
        DSEmptyStateKind.empty -> DSButtonEmphasis.primary
        DSEmptyStateKind.error -> DSButtonEmphasis.secondary
        DSEmptyStateKind.noResults -> DSButtonEmphasis.tertiary
    }

/** The body's longest line, in font sizes: about 36 characters. */
private const val LINE_LENGTH = 20

/** The icon's box, in icon sizes. */
private const val BOX = 2.5f
