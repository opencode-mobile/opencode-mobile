package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSActionTile
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.libraryGlyph

private val ActionTileShape = RoundedCornerShape(14.dp)
private val ActionTileBadgeDotSize = 10.dp
private val ActionTileBadgeCountHeight = 18.dp

/** Semantic tone for the corner badge on an action tile. */
enum class OpenCodeActionTileBadgeTone {
    Success,
    Warning,
    Error,
    Neutral,
}

/**
 * Corner status badge for [OpenCodeActionTile]: a dot when [count] is null,
 * otherwise a small count pill. Tone conveys health, never raw colour.
 */
data class OpenCodeActionTileBadge(
    val tone: OpenCodeActionTileBadgeTone,
    val count: Int? = null,
)

/** The Design System library draws it, all but the badge. */
@Composable
fun OpenCodeActionTile(
    icon: ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    accessibilityLabel: String = label,
    badge: OpenCodeActionTileBadge? = null,
) = DSActionTile(
    glyph = icon.libraryGlyph,
    label = label,
    onClick = onClick,
    // Cut out as well as filled, with the app's own focus ring inside the edge.
    modifier = modifier.clip(ActionTileShape).openCodeFocusRing(ActionTileShape, enabled),
    enabled = enabled,
    labelMaxLines = 1,
    badge = badge?.let { shown -> @Composable { ActionTileBadge(shown) } },
    accessibilityLabel = accessibilityLabel,
)

@Composable
private fun ActionTileBadge(badge: OpenCodeActionTileBadge) {
    val color =
        when (badge.tone) {
            OpenCodeActionTileBadgeTone.Success -> openCodeColor("success")
            OpenCodeActionTileBadgeTone.Warning -> openCodeColor("warning")
            OpenCodeActionTileBadgeTone.Error -> openCodeColor("error")
            OpenCodeActionTileBadgeTone.Neutral -> openCodeColor("text-weak")
        }
    val count = badge.count
    if (count == null) {
        Box(
            modifier =
                Modifier
                    .size(ActionTileBadgeDotSize)
                    .clip(CircleShape)
                    .background(color),
        )
    } else {
        Box(
            modifier =
                Modifier
                    .defaultMinSize(minWidth = ActionTileBadgeCountHeight, minHeight = ActionTileBadgeCountHeight)
                    .clip(RoundedCornerShape(ActionTileBadgeCountHeight / 2))
                    .background(color)
                    .padding(horizontal = 5.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = if (count > 99) "99+" else count.toString(),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.surface,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun OpenCodeActionTileGrid(
    itemCount: Int,
    modifier: Modifier = Modifier,
    item: @Composable (index: Int) -> Unit,
) {
    val columns =
        if (currentOpenCodeLayoutWidth() == OpenCodeLayoutWidth.Regular) {
            OpenCodeLayout.actionTileColumnCount(OpenCodeLayout.SheetMaxWidth)
        } else {
            OpenCodeLayout.ACTION_TILE_GRID_MIN_COLUMNS
        }
    DSGrid(
        modifier = modifier.fillMaxWidth().padding(horizontal = OpenCodeLayout.ActionTileGridPaddingHorizontal),
        columns = DSGridColumns.adaptive,
        minColumns = columns,
        maxColumns = columns,
    ) {
        repeat(itemCount) { index -> Box { item(index) } }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionTilePreview() {
    OpenCodeTheme(darkTheme = false) {
        OpenCodeActionTile(
            icon = OpenCodeIcons.Add,
            label = "New",
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionTileDarkPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeActionTile(
            icon = OpenCodeIcons.Add,
            label = "New",
            onClick = {},
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionTileBadgePreview() {
    OpenCodeTheme(darkTheme = false) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            OpenCodeActionTile(
                icon = OpenCodeIcons.Plug,
                label = "MCP servers",
                onClick = {},
                badge = OpenCodeActionTileBadge(OpenCodeActionTileBadgeTone.Success),
                modifier = Modifier.weight(1f),
            )
            OpenCodeActionTile(
                icon = OpenCodeIcons.Plug,
                label = "MCP servers",
                onClick = {},
                badge = OpenCodeActionTileBadge(OpenCodeActionTileBadgeTone.Error, count = 2),
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeActionTileDisabledPreview() {
    OpenCodeTheme(darkTheme = true) {
        OpenCodeActionTile(
            icon = OpenCodeIcons.Add,
            label = "New",
            onClick = {},
            enabled = false,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
