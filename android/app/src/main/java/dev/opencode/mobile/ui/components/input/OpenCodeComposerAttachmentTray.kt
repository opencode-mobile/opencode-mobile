package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import kotlin.math.roundToInt

/** How much of the prompt's attachment list shows before it scrolls. */
internal object ComposerAttachmentTrayRules {
    /** The half row shows that the list goes on. */
    const val MAX_VISIBLE_ROWS = 2.5f

    /**
     * Height of the list for [count] equal rows that are [contentHeight] tall together, with
     * [spacing] between them. Taken from the measured rows, so it follows the text size.
     */
    fun visibleHeight(
        contentHeight: Int,
        count: Int,
        spacing: Int,
    ): Int {
        if (count <= MAX_VISIBLE_ROWS) return contentHeight
        val rowHeight = (contentHeight - spacing * (count - 1)) / count.toFloat()
        val fullRows = MAX_VISIBLE_ROWS.toInt()
        return (rowHeight * MAX_VISIBLE_ROWS + spacing * fullRows).roundToInt().coerceAtMost(contentHeight)
    }
}

/**
 * The prompt's attachments: a list that scrolls past [ComposerAttachmentTrayRules.MAX_VISIBLE_ROWS]
 * rows, and shrinks further when offered less, so the text field and Send always stay on screen.
 */
@Composable
internal fun OpenCodeComposerAttachmentTray(
    attachments: List<OpenCodeAttachmentPresentation>,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()
    var shownCount by remember { mutableIntStateOf(attachments.size) }
    LaunchedEffect(attachments.size) {
        val added = attachments.size > shownCount
        shownCount = attachments.size
        if (added) {
            // The new row is measured in this frame; its scroll range is known in the next one.
            withFrameNanos {}
            scrollState.animateScrollTo(scrollState.maxValue)
        }
    }
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .layout { measurable, constraints ->
                    val visible =
                        ComposerAttachmentTrayRules.visibleHeight(
                            contentHeight = measurable.maxIntrinsicHeight(constraints.maxWidth),
                            count = attachments.size,
                            spacing = RowSpacing.roundToPx(),
                        )
                    val maxHeight = visible.coerceIn(constraints.minHeight, constraints.maxHeight)
                    val placeable = measurable.measure(constraints.copy(maxHeight = maxHeight))
                    layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                }.testTag("sessionComposerAttachments")
                .verticalScroll(scrollState),
        verticalArrangement = Arrangement.spacedBy(RowSpacing),
    ) {
        attachments.forEach { attachment ->
            OpenCodeAttachmentChip(attachment = attachment, onRemove = onRemove)
        }
    }
}

private val RowSpacing = 8.dp
