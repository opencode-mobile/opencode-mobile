package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R

/** How the composer's one row of attachment tiles is divided. Widths are in dp. */
internal object ComposerAttachmentTileRules {
    const val SPACING = 8f
    const val PREFERRED_TILE = 64f

    /** Narrow phones get smaller tiles rather than fewer. */
    const val MIN_COLUMNS = 5

    fun columns(width: Float): Int = ((width + SPACING) / (PREFERRED_TILE + SPACING)).toInt().coerceAtLeast(MIN_COLUMNS)

    /** Width of a tile that spans [span] of [columns]; the row always fills [width]. */
    fun tileWidth(
        width: Float,
        columns: Int,
        span: Int = 1,
    ): Float {
        val column = (width - SPACING * (columns - 1)) / columns
        return (column * span + SPACING * (span - 1)).coerceAtLeast(0f)
    }

    /** A picture is one column; a file takes two, so its name can be read. */
    fun span(variant: OpenCodeAttachmentVariant): Int = if (variant == OpenCodeAttachmentVariant.Image) 1 else 2

    /**
     * How many of the attachments with these [spans] show: all of them when they fit, else as many
     * as fit beside the "Show all" tile, which takes the columns that are left.
     */
    fun visibleCount(
        spans: List<Int>,
        columns: Int,
    ): Int {
        if (spans.sum() <= columns) return spans.size
        var used = 0
        return spans.takeWhile { span ->
            used += span
            used < columns
        }.size
    }
}

/**
 * The prompt's attachments in one row of tiles, whatever their number: a few show in full, and
 * past that the last tile is "+N, Show all". Offered less height than a tile, the row gets
 * shorter, so the text field and Send always stay on screen.
 */
@Composable
internal fun OpenCodeComposerAttachmentTray(
    attachments: List<OpenCodeAttachmentPresentation>,
    onOpen: (String) -> Unit,
    onShowAll: () -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth().testTag("sessionComposerAttachments")) {
        val width = maxWidth.value
        val columns = ComposerAttachmentTileRules.columns(width)
        val spans = attachments.map { ComposerAttachmentTileRules.span(it.variant) }
        val visible = ComposerAttachmentTileRules.visibleCount(spans, columns)
        val height = minOf(ComposerAttachmentTileRules.tileWidth(width, columns).dp, maxHeight)
        Row(horizontalArrangement = Arrangement.spacedBy(ComposerAttachmentTileRules.SPACING.dp)) {
            attachments.take(visible).forEachIndexed { index, attachment ->
                key(attachment.id) {
                    ComposerAttachmentTile(
                        attachment = attachment,
                        label = ComposerAttachmentTileLabel.Name,
                        onOpen = onOpen,
                        onRemove = onRemove,
                        modifier = Modifier.size(ComposerAttachmentTileRules.tileWidth(width, columns, spans[index]).dp, height),
                    )
                }
            }
            if (visible < attachments.size) {
                val left = columns - spans.take(visible).sum()
                ComposerAttachmentOverflowTile(
                    next = attachments[visible],
                    hiddenCount = attachments.size - visible,
                    description =
                        pluralStringResource(
                            R.plurals.component_composer_attachments_show_all_count,
                            attachments.size,
                            attachments.size,
                        ),
                    onClick = onShowAll,
                    modifier = Modifier.size(ComposerAttachmentTileRules.tileWidth(width, columns, left).dp, height),
                )
            }
        }
    }
}
