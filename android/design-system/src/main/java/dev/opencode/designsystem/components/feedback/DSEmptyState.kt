package dev.opencode.designsystem.components.feedback

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import dev.opencode.designsystem.theme.DSTheme

enum class DSEmptyStateKind { empty, error, noResults }

/** What a screen shows when there is nothing to list, or loading failed. The action shows when it has a label. */
@Composable
fun DSEmptyState(
    title: String,
    modifier: Modifier = Modifier,
    body: String? = null,
    kind: DSEmptyStateKind = DSEmptyStateKind.empty,
    glyph: DSGlyph? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    val style = DSTheme.component("emptyState")
    val space = DSTheme.space
    // A scaffold already has the page margin.
    val inScreen = LocalDSScreenColor.current != null
    val type = DSTheme.type
    val centered = style.option("align") == "center"
    val align = if (centered) TextAlign.Center else TextAlign.Start
    val lineLength = with(LocalDensity.current) { (type.body.text.fontSize * LINE_LENGTH).toDp() }

    Column(
        modifier = modifier.fillMaxWidth().padding(horizontal = if (inScreen) space.none else space.screen, vertical = space.xl),
        horizontalAlignment = if (centered) Alignment.CenterHorizontally else Alignment.Start,
        verticalArrangement = Arrangement.spacedBy(space.sm),
    ) {
        EmptyStateGlyph(glyph ?: kind.glyph(), kind, style.option("iconContainer"))
        DSLabel(title, style.text("titleText"), Modifier.semantics { heading() }, align = align)
        body?.let {
            DSLabel(it, type.body, Modifier.widthIn(max = lineLength), color = DSTheme.colors.textMuted, align = align)
        }
        actionLabel?.let { label ->
            val emphasis = kind.emphasis()
            // A see-through button lines its label up with the text above it.
            val flush = !centered && emphasis == DSButtonEmphasis.tertiary
            val reach = if (flush) DSTheme.component("button").space("padX") else space.none
            DSButton(label, onAction, Modifier.padding(top = space.md).outset(start = reach), emphasis = emphasis)
        }
    }
}

@Composable
private fun EmptyStateGlyph(
    glyph: DSGlyph,
    kind: DSEmptyStateKind,
    container: String,
) {
    val failed = kind == DSEmptyStateKind.error
    val size = DSTheme.size.iconLg
    val below = Modifier.padding(bottom = DSTheme.space.xs)
    if (container == "none") {
        DSGlyphMark(glyph, size, below, color = if (failed) DSTheme.colors.dangerText else DSTheme.colors.textMuted)
    } else {
        DSContainer(
            fill = dsFill(container, if (failed) DSTone.danger else DSTone.neutral),
            shape = DSTheme.component("surface").shape("radius"),
            modifier = below,
        ) {
            Box(Modifier.size(size * BOX), contentAlignment = Alignment.Center) { DSGlyphMark(glyph, size) }
        }
    }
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
