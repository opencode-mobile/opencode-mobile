package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.feedback.DSProgressBar
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSSmallImageCorners
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceCorner
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

// What the two music screens share.

@Composable
internal fun MusicTabBar(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Home"),
            DSTabBarItem(DSGlyph.search, "Search"),
            DSTabBarItem(DSGlyph.library, "Your Library"),
            DSTabBarItem(DSGlyph.plus, "Create"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected))
}

/** What is playing, on a strip over the page. */
@Composable
internal fun MiniPlayer() {
    val space = DSTheme.space
    Box {
        DSSurface(Modifier.matchParentSize(), level = DSSurfaceLevel.raised, corner = DSSurfaceCorner.sm) {}
        Line(Modifier.fillMaxWidth().padding(space.sm)) {
            DSSmallImageCorners { DSImage(picture(6), "Cover", Modifier.width(COVER)) }
            Column(Modifier.weight(1f)) {
                DSText("Night Ferry", role = DSTextRole.label, maxLines = 1)
                DSText("Low Tide Club", role = DSTextRole.caption, tone = DSTextTone.muted, maxLines = 1)
            }
            PlayerButtons()
        }
        DSProgressBar(
            value = 0.3f,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = space.sm),
            accessibilityLabel = "Night Ferry",
        )
    }
}

/** Their touch areas are side by side and reach into the room above and below, so the picture sets the height. */
@Composable
private fun PlayerButtons() {
    val side = DSTheme.component("iconButton").size("size")
    val reach = DSTheme.space.sm
    val room =
        Modifier.layout { measurable, constraints ->
            val row = measurable.measure(constraints.copy(maxHeight = Constraints.Infinity))
            val over = reach.roundToPx()
            layout(row.width, (row.height - 2 * over).coerceAtLeast(0)) { row.place(0, -over) }
        }
    Line(room, gap = (DSTheme.size.touch - side).coerceAtLeast(DSTheme.space.none)) {
        PlainButton(DSGlyph.devices, "Devices")
        PlainButton(DSGlyph.plusCircle, "Add")
        var on by sample("playing") { false }
        DSIconButton(
            glyph = if (on) DSGlyph.pause else DSGlyph.play,
            accessibilityLabel = if (on) "Pause" else "Play",
            onClick = { on = !on },
            emphasis = DSIconButtonEmphasis.tertiary,
            glyphFill = DSIconFill.solid,
        )
    }
}

/** Parts in groups: `lg` apart inside a [ScreenColumn], and the groups `xl`. */
@Composable
internal fun Groups(content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.xl), content = content)

/** A picture with words under it, for a Carousel. */
internal fun covered(
    source: Int,
    description: String,
    words: @Composable () -> Unit,
): @Composable () -> Unit =
    {
        Together {
            DSImage(picture(source), description)
            words()
        }
    }

private val COVER = 40.dp
