package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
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

/** What is playing, on a strip over the page. It is as tall as its picture and the room around it, whatever the text size. */
@Composable
internal fun MiniPlayer() {
    val space = DSTheme.space
    val side = DSTheme.component("iconButton").size("size")
    // Their touch areas are side by side.
    val gap = (DSTheme.size.touch - side).coerceAtLeast(space.none)
    BoxWithConstraints(Modifier.height(COVER + space.sm * 2)) {
        DSSurface(Modifier.matchParentSize(), level = DSSurfaceLevel.raised, corner = DSSurfaceCorner.sm) {}
        val shown = playerButtons(room = maxWidth - COVER - space.sm * 4, side = side, gap = gap)
        Line(Modifier.fillMaxSize().padding(horizontal = space.sm)) {
            DSSmallImageCorners { DSImage(picture(6), "Cover", Modifier.width(COVER)) }
            PlayerWords(Modifier.weight(1f))
            Line(gap = gap) {
                if (shown > 1) PlainButton(DSGlyph.devices, "Devices")
                if (shown > 2) PlainButton(DSGlyph.plusCircle, "Add")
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
        DSProgressBar(
            value = 0.3f,
            modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = space.sm),
            accessibilityLabel = "Night Ferry",
        )
    }
}

/** How many of the player's three buttons show in the [room] they share with the words, which keep [LEAST_WORDS]. The last always does. */
internal fun playerButtons(
    room: Dp,
    side: Dp,
    gap: Dp,
): Int = (3 downTo 2).firstOrNull { room - side * it - gap * (it - 1) >= LEAST_WORDS } ?: 1

/** The two lines. Without the height for both the second is not drawn, but a screen reader still reads it. */
@Composable
private fun PlayerWords(modifier: Modifier) {
    var both by remember { mutableStateOf(true) }
    Layout(
        modifier = modifier.fillMaxHeight(),
        content = {
            DSText("Night Ferry", role = DSTextRole.label, maxLines = 1)
            DSText(
                text = "Low Tide Club",
                modifier = Modifier.drawWithContent { if (both) drawContent() },
                role = DSTextRole.caption,
                tone = DSTextTone.muted,
                maxLines = 1,
            )
        },
    ) { lines, constraints ->
        val (name, artist) = lines.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        both = name.height + artist.height <= constraints.maxHeight
        layout(constraints.maxWidth, constraints.maxHeight) {
            val top = (constraints.maxHeight - name.height - if (both) artist.height else 0) / 2
            name.placeRelative(0, top)
            // Lower than the name even when it is not drawn: a screen reader skips text that lies under other text.
            artist.placeRelative(0, if (both) top + name.height else constraints.maxHeight - artist.height)
        }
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
private val LEAST_WORDS = 96.dp
