package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsSelection
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSMiniPlayer
import dev.opencode.designsystem.components.navigation.DSMiniPlayerAction
import dev.opencode.designsystem.components.navigation.DSMiniPlayerActionTone
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.primitives.DSIconFill
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.spec.DSChipsLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.theme.DSTheme

// What the music screens share.

/** Glyphs of this app that the library has in another shape or not at all. */
internal object MusicGlyphs {
    private fun glyph(
        name: String,
        vararg paths: String,
        solid: Boolean = false,
        filled: List<Int>? = null,
        shape: Boolean = false,
    ): DSGlyph {
        DSGlyph.register("app.$name", paths.toList(), solid = solid, filled = filled, shape = shape)
        return DSGlyph.own("app.$name")
    }

    val nodes =
        glyph(
            "nodes",
            "M15.5 5a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0",
            "M2.9 12a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0",
            "M15.5 19a2.8 2.8 0 1 0 5.6 0a2.8 2.8 0 1 0-5.6 0",
            "m8.2 10.6 7.6-4.2",
            "m8.2 13.4 7.6 4.2",
        )
    val mixer = glyph("mixer", "M7 3v9", "M7 19v2", "M3.5 15.5h7", "M17 3v2", "M17 12v9", "M13.5 8.5h7")
    val order = glyph("order", "M3 12h18", "m8 7 4-4 4 4", "m8 17 4 4 4-4")
    val down = glyph("down", "m3 8 9 8 9-8")
    val shelf = glyph("shelf", "M4 3.5v17", "M10 3.5v17", "M15.5 3.8 21 7v13.5h-5.5z", solid = true, filled = listOf(2))
    val saved =
        glyph(
            "saved",
            "M12 1.5a10.5 10.5 0 1 0 0 21a10.5 10.5 0 1 0 0-21z",
            "M6.9 12.3 10.7 16.1 17.4 9.4 15.8 7.8 10.7 12.9 8.5 10.7z",
            solid = true,
            shape = true,
        )
    val filter =
        glyph(
            "filter",
            "M2.5 7H5",
            "M5 7a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M11 7h10.5",
            "M2.5 17H13",
            "M13 17a3 3 0 1 0 6 0a3 3 0 1 0-6 0",
            "M19 17h2.5",
        )
    val previous = glyph("previous", "M21 3v18L7 12.6v-1.2z", "M3.6 3v18", solid = true)
    val next = glyph("next", "M3 3v18l14-8.4v-1.2z", "M20.4 3v18", solid = true)
    val again =
        glyph(
            "again",
            "M8.5 18.5H6a3.5 3.5 0 0 1-3.5-3.5V7A3.5 3.5 0 0 1 6 3.5h12A3.5 3.5 0 0 1 21.5 7v8a3.5 3.5 0 0 1-3.5 3.5h-5.5",
            "m15.5 15.2-3.3 3.3 3.3 3.3",
        )
    val upNext = glyph("upNext", "M5.8 3.5h12.4a2.5 2.5 0 0 1 0 5H5.8a2.5 2.5 0 0 1 0-5z", "M3.3 14.5h17.4", "M3.3 20.5h17.4")
}

/** Pictures of our own for covers. */
internal object MusicCovers {
    /** A lighthouse on a hill, in the colours the player's page takes over. */
    val lighthouse =
        drawing(
            64,
            64,
            """<path fill="#547F75" d="M0 0h64v64H0z"/><circle cx="32" cy="21" r="16" fill="#F3E3B5"/>""" +
                """<path fill="#E4572E" d="M28 21h8l3 28H25z"/><path fill="#fff" d="M27.2 29h9.6l.8 7H26.4z"/>""" +
                """<path fill="#22312D" d="M27 16h10v5H27zM32 11l6 5H26z"/><path fill="#2F4A43" d="M0 50q18-10 34-3t30-4v21H0z"/>""",
        )

    /** A jar of buttons, for what is kept. */
    val jar =
        drawing(
            64,
            64,
            """<path fill="#E9C46A" d="M0 0h64v64H0z"/>""" +
                """<path fill="#FFF6DD" d="M20 22h24q4 4 4 10v16q0 6-6 6H22q-6 0-6-6V32q0-6 4-10z"/>""" +
                """<path fill="#7A4B2A" d="M19 14h26v7H19z"/><circle cx="25" cy="46" r="5" fill="#E4572E"/>""" +
                """<circle cx="37" cy="47" r="5" fill="#2F6F62"/><circle cx="31" cy="38" r="5" fill="#5B4B8A"/>""",
        )

    /** Paper lanterns on lines, with nothing bright where the buttons stand. */
    val lanterns =
        drawing(
            80,
            80,
            """<path fill="#2B2D5B" d="M0 0h80v80H0z"/>""" +
                """<path fill="none" stroke="#5B4B8A" stroke-width=".8" d="M-2 14q42 16 84-4M-2 40q36 14 84-2"/>""" +
                listOf(
                    lantern(12, 27, 5, "#E4572E"),
                    lantern(30, 31, 6, "#F2A65A"),
                    lantern(49, 28, 5, "#C44E8A"),
                    lantern(66, 26, 6, "#F2A65A"),
                    lantern(8, 54, 6, "#F2A65A"),
                    lantern(25, 57, 5, "#C44E8A"),
                    lantern(44, 58, 7, "#E4572E"),
                    lantern(64, 55, 5, "#F2A65A"),
                ).joinToString(""),
        )

    private fun lantern(
        x: Int,
        y: Int,
        r: Int,
        paint: String,
    ): String {
        val tall = r * LANTERN
        return """<path stroke="#5B4B8A" stroke-width=".8" d="M$x ${y - r - 6}v6"/>""" +
            """<ellipse cx="$x" cy="$y" rx="$r" ry="$tall" fill="$paint"/>""" +
            """<path stroke="#1F1D3D" stroke-width=".5" opacity=".5" d="M$x ${y - tall}v${tall * 2}"/>"""
    }

    /** How much taller than wide a lantern is. */
    private const val LANTERN = 1.2f
}

/** A wash is one colour in both modes, and words stand on this one, so light mode gets a paler one. */
@Composable
internal fun tinted(
    dark: Long,
    light: Long,
): Color = Color(if (DSTheme.isDark) dark else light)

/** The places of the app. What [onMake] does is up to the screen. */
@Composable
internal fun MusicTabBar(
    selected: Int,
    shelf: DSGlyph = DSGlyph.library,
    onMake: (() -> Unit)? = null,
) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Home"),
            DSTabBarItem(DSGlyph.search, "Find"),
            DSTabBarItem(shelf, "Shelf"),
            DSTabBarItem(DSGlyph.plus, "Make"),
        )
    val notice = tabNotices(items.map { it.label }, selected)
    DSTabBar(items, selected, { if (it == items.lastIndex && onMake != null) onMake() else notice(it) })
}

/** What is playing. A tap outside its buttons would open the player. One that is [kept] says so in place of the button to add it. */
@Composable
internal fun MusicPlayer(
    title: String = "Night Ferry",
    artist: String = "Low Tide Club",
    source: Painter = picture(6),
    progress: Float = 0.3f,
    kept: Boolean = false,
    tint: Color? = null,
) {
    var on by sample("playing") { false }
    val saved = DSMiniPlayerAction(MusicGlyphs.saved, "Saved", DSIconFill.solid, DSMiniPlayerActionTone.accent, tapNotice("Saved"))
    val add = DSMiniPlayerAction(DSGlyph.plusCircle, "Add", onClick = tapNotice("Add"))
    DSMiniPlayer(
        source = source,
        title = title,
        subtitle = artist,
        accessibilityLabel = "Now playing, $title, $artist",
        actions =
            listOf(
                DSMiniPlayerAction(DSGlyph.devices, "Devices", onClick = tapNotice("Devices")),
                if (kept) saved else add,
                DSMiniPlayerAction(if (on) DSGlyph.pause else DSGlyph.play, if (on) "Pause" else "Play", DSIconFill.solid) { on = !on },
            ),
        onClick = tapNotice("Now playing"),
        progress = progress,
        tint = tint,
    )
}

/** The button that plays the page. The Mini Player plays the same thing, so the two change together. */
@Composable
internal fun PlayButton(
    size: DSIconButtonSize = DSIconButtonSize.regular,
    look: DSIconButtonLook? = null,
) {
    var on by sample("playing") { false }
    DSIconButton(
        glyph = if (on) DSGlyph.pause else DSGlyph.play,
        accessibilityLabel = if (on) "Pause" else "Play",
        onClick = { on = !on },
        emphasis = DSIconButtonEmphasis.primary,
        size = size,
        glyphFill = DSIconFill.solid,
        look = look,
    )
}

/** A row of a list of songs. */
@Composable
internal fun SongRow(
    title: String,
    artist: String,
    cover: Painter,
) = DSListItem(
    title = title,
    subtitle = artist,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = { DSImage(cover, "Cover") },
    trailing = DSListItemTrailing.control,
    trailingContent = { PlainButton(DSGlyph.moreVertical, "More for $title") },
    onClick = tapNotice(title),
)

/** What can be done with a list, in one line that scrolls. */
@Composable
internal fun MusicTools(
    label: String,
    tools: List<DSChip>,
    selected: Set<Int>? = null,
) {
    val notices = LocalTapNotices.current
    var chosen by sample("tools") { selected.orEmpty() }
    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
        DSChips(
            items = tools,
            selected = chosen,
            onSelectedChange = { chosen = it },
            onPress = { notices.demo(tools[it].label) },
            selection = if (selected == null) DSChipsSelection.none else DSChipsSelection.multiple,
            accessibilityLabel = label,
            look = DSChipsLook.action,
        )
    }
}

/** Parts in groups: `lg` apart inside a [ScreenColumn], and the groups [gap]. */
@Composable
internal fun Groups(
    gap: Dp = DSTheme.space.xl,
    content: @Composable ColumnScope.() -> Unit,
) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(gap), content = content)
