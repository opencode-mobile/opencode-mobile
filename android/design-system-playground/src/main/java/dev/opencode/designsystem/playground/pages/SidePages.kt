package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.navigation.DSForcedItem
import dev.opencode.designsystem.components.navigation.DSNavigationDrawer
import dev.opencode.designsystem.components.navigation.DSNavigationDrawerSection
import dev.opencode.designsystem.components.navigation.DSNavigationRail
import dev.opencode.designsystem.components.navigation.DSNavigationRailItem
import dev.opencode.designsystem.components.navigation.DSNavigationRailToggle
import dev.opencode.designsystem.components.navigation.DSNavigationRailWidth
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.components.navigation.rememberDSSplitPaneState
import dev.opencode.designsystem.components.overlays.DSInlineOverlays
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Block
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.Picture
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.WideSpecimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

private val places =
    listOf(
        DSNavigationRailItem(DSGlyph.home, "Home"),
        DSNavigationRailItem(DSGlyph.inbox, "Inbox", badge = 3, accessibilityLabel = "Inbox, 3 new"),
        DSNavigationRailItem(DSGlyph.calendar, "Plans"),
        DSNavigationRailItem(DSGlyph.user, "Profile"),
    )

private val dotted =
    places.map { if (it.label == "Plans") DSNavigationRailItem(it.glyph, it.label, accessibilityLabel = "Plans, new", dot = true) else it }

private val longLabel = listOf(places[0], DSNavigationRailItem(DSGlyph.bookmark, "Everything saved for the summer holidays"))

/** What stands down the side of a window, and what stands beside each other in it. */
val SidePages: PageMap =
    mapOf(
        "navigationRail" to
            ComponentSample(
                wide = { it["width"] == "expanded" },
                holdsStates = true,
                extra = { Rails() },
                settings = { RailSettings() },
            ) {
                val rail = @Composable { SampleRail(it.variant("width"), start = if (it.state == "selected") 1 else 0) }
                if (it.state == "pressed") DSForcedItem(1, DSInteractionState.pressed, rail) else rail()
            },
        "navigationDrawer" to
            ComponentSample(state = "open", extra = { LedDrawer() }) {
                if (it.state == "closed") OpenedDrawer() else FramedDrawer(dragging = it.state == "dragging")
            },
        "splitPane" to
            ComponentSample({ true }, settings = { PaneSettings() }) { SamplePanes(it.state) },
    )

@Composable
private fun SampleRail(
    width: DSNavigationRailWidth,
    items: List<DSNavigationRailItem> = places,
    start: Int = 0,
) {
    var selected by rememberSaveable { mutableIntStateOf(start) }
    DSNavigationRail(items, selected, { selected = it }, "Main", Modifier.height(DSTheme.size.row * RAIL_ROWS), width)
}

@Composable
private fun Rails() {
    val widths = DSNavigationRailWidth.entries
    Block("badge") { widths.forEach { width -> WideSpecimen("${width.name}, a count and a dot") { SampleRail(width, dotted) } } }
    Block("header, footer and toggle") {
        widths.forEach { start ->
            WideSpecimen(start.name) {
                var width by rememberSaveable { mutableStateOf(start) }
                var selected by rememberSaveable { mutableIntStateOf(0) }
                DSNavigationRail(
                    items = places,
                    selected = selected,
                    onSelect = { selected = it },
                    accessibilityLabel = "Main",
                    modifier = Modifier.height(DSTheme.size.row * RAIL_ROWS),
                    width = width,
                    header = { DSIconButton(DSGlyph.menu, "Open menu", {}, emphasis = DSIconButtonEmphasis.tertiary) },
                    footer = { DSIconButton(DSGlyph.settings, "Settings", {}, emphasis = DSIconButtonEmphasis.tertiary) },
                    toggle =
                        DSNavigationRailToggle("Show less of the sidebar", "Show all of the sidebar", "Collapsed", "Expanded") {
                            width =
                                it
                        },
                )
            }
        }
    }
    Block("a long label") { widths.forEach { width -> WideSpecimen(width.name) { SampleRail(width, longLabel) } } }
}

@Composable
private fun RailSettings() {
    val rail = @Composable { SampleRail(DSNavigationRailWidth.expanded) }
    listOf("fill", "restColor", "selectedGlyph", "badgeTone").forEach { key -> SettingSection("navigationRail", key, content = rail) }
    SettingSection("navigationRail", "barColor", hint = "With a bar.", with = mapOf("indicator" to "bar"), content = rail)
}

private val drawerSections =
    listOf(
        DSNavigationDrawerSection(places),
        DSNavigationDrawerSection(
            listOf("Weekend trips", "With the children", "Rainy days").map { DSNavigationRailItem(DSGlyph.folder, it) },
            "Collections",
        ),
    )

@Composable
private fun OpenedDrawer() {
    var open by rememberSaveable { mutableStateOf(false) }
    var selected by rememberSaveable { mutableIntStateOf(0) }
    DSButton("Open menu", { open = true }, emphasis = DSButtonEmphasis.secondary)
    DSNavigationDrawer(open, { open = false }, drawerSections, selected, { selected = it }, "Menu")
}

@Composable
private fun FramedDrawer(
    dragging: Boolean = false,
    header: (@Composable () -> Unit)? = null,
    footer: (@Composable () -> Unit)? = null,
) = ChromeFrame(height = DSTheme.size.row * DRAWER_ROWS) {
    DSInlineOverlays(dragging = dragging) { DSNavigationDrawer(true, {}, drawerSections, 0, {}, "Menu", header, footer) }
}

@Composable
private fun LedDrawer() =
    Block("header and footer") {
        FramedDrawer(
            header = {
                DSListItem(
                    title = "Sam Rivera",
                    subtitle = "sam@example.com",
                    lines = DSListItemLines.two,
                    leading = DSListItemLeading.avatar,
                    leadingContent = { DSAvatar("SR", accessibilityLabel = "") },
                )
            },
            footer = {
                DSButton(
                    "Settings",
                    {},
                    emphasis = DSButtonEmphasis.secondary,
                    size = DSButtonSize.compact,
                    leadingIcon = DSGlyph.settings,
                )
            },
        )
    }

private val walks =
    listOf(
        "Harbour walk" to "Two hours, mostly flat",
        "Lighthouse" to "Open until six",
        "Market hall" to "Closed on Mondays",
        "Old mill" to "Bring good shoes",
    )

/** Two panes need more width than a phone has, so they are drawn smaller. */
@Composable
private fun SamplePanes(state: String) {
    val touch = DSTheme.size.touch
    val wide = touch * if (state == "stacked") NARROW_TOUCHES else WIDE_TOUCHES
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = minOf(1f, maxWidth / wide)
        val own = LocalDensity.current
        val shape = dsShape(DSTheme.shape.md)
        CompositionLocalProvider(LocalDensity provides Density(own.density * scale, own.fontScale)) {
            Box(
                Modifier
                    .size(wide, touch * NARROW_TOUCHES)
                    .clip(shape)
                    .background(DSTheme.colors.bg)
                    .border(DSTheme.stroke.thin, DSTheme.colors.borderStrong, shape),
            ) {
                DSSplitPane(
                    label = "Width of the list",
                    closedLabel = "Closed",
                    state = rememberDSSplitPaneState(closed = state == "collapsed", dragging = state == "dragging"),
                    primary = { beside ->
                        PaneColumn {
                            walks.forEachIndexed { index, (title, detail) ->
                                DSListItem(title, subtitle = detail, lines = DSListItemLines.two, selected = beside && index == 0)
                            }
                        }
                    },
                ) {
                    PaneColumn {
                        DSText(walks[0].first, role = DSTextRole.title)
                        DSText("The path follows the shore for an hour, then climbs to a flat rock where the whole bay opens up.")
                    }
                }
            }
        }
    }
}

@Composable
private fun PaneColumn(content: @Composable () -> Unit) =
    Column(Modifier.fillMaxWidth().padding(DSTheme.space.lg), Arrangement.spacedBy(DSTheme.space.sm)) { content() }

@Composable
private fun PaneSettings() {
    SettingSection("splitPane", "handle") { SamplePanes("resting") }
    SettingSection("splitPane", "activeColor") { Picture("dragging") { SamplePanes("dragging") } }
    SettingSection("splitPane", "handlePress", hint = "Put a finger on the handle.") { SamplePanes("resting") }
}

private const val RAIL_ROWS = 8
private const val DRAWER_ROWS = 10
private const val WIDE_TOUCHES = 15
private const val NARROW_TOUCHES = 7
