package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.navigation.DSMiniPlayer
import dev.opencode.designsystem.components.navigation.DSMiniPlayerAction
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSIconFill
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

/** What is playing. A tap outside its buttons would open the player. */
@Composable
internal fun MusicPlayer() {
    var on by sample("playing") { false }
    DSMiniPlayer(
        source = picture(6),
        title = "Night Ferry",
        subtitle = "Low Tide Club",
        accessibilityLabel = "Now playing, Night Ferry, Low Tide Club",
        actions =
            listOf(
                DSMiniPlayerAction(DSGlyph.devices, "Devices", onClick = tapNotice("Devices")),
                DSMiniPlayerAction(DSGlyph.plusCircle, "Add", onClick = tapNotice("Add")),
                DSMiniPlayerAction(if (on) DSGlyph.pause else DSGlyph.play, if (on) "Pause" else "Play", DSIconFill.solid) { on = !on },
            ),
        onClick = tapNotice("Now playing"),
        progress = 0.3f,
    )
}

/** Parts in groups: `lg` apart inside a [ScreenColumn], and the groups [gap]. */
@Composable
internal fun Groups(
    gap: Dp = DSTheme.space.xl,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), content = content)
