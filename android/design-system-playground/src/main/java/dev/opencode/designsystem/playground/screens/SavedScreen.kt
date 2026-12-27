package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.DSStatTile
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSFlowLayout
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSReadableColumn
import dev.opencode.designsystem.components.layout.DSReadableColumnWidth
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.layout.DSScreenScaffoldPlacement
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSNavigationDrawer
import dev.opencode.designsystem.components.navigation.DSNavigationDrawerSection
import dev.opencode.designsystem.components.navigation.DSNavigationRail
import dev.opencode.designsystem.components.navigation.DSNavigationRailItem
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.navigation.DSSplitPane
import dev.opencode.designsystem.components.navigation.DSSplitPaneSide
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.rememberDSSplitPaneState
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.spec.DSGlyph

/** One saved route: what its row says, and what its page shows. */
private class SavedRoute(
    val title: String,
    val detail: String,
    val picture: Int,
    val tags: List<Pair<String, DSTagTone>>,
    val text: String,
    /** Distance, walking time, climb and times walked. */
    val numbers: List<String>,
    val stops: List<String>,
)

private val easy = "Easy" to DSTagTone.success
private val steady = "Steady" to DSTagTone.warning

private val routes =
    listOf(
        SavedRoute(
            title = "Harbour and back",
            detail = "2.9 km, 35 min",
            picture = 1,
            tags = listOf(easy, "Step free" to DSTagTone.neutral),
            text = "Out along the harbour wall to the light, and back past the fish market. Flat all the way.",
            numbers = listOf("2.9 km", "35 min", "12 m", "4"),
            stops = listOf("Ferry steps", "Harbour light", "Fish market"),
        ),
        SavedRoute(
            title = "Hill path",
            detail = "5.1 km, 1 h 20 min",
            picture = 3,
            tags = listOf(steady),
            text = "Up through the pines to the flat rock where the whole bay opens up. Good shoes, and water.",
            numbers = listOf("5.1 km", "1 h 20", "240 m", "2"),
            stops = listOf("Mill gate", "Pine steps", "Flat rock"),
        ),
        SavedRoute(
            title = "Canal at dusk",
            detail = "3.6 km, 45 min",
            picture = 5,
            tags = listOf(easy, "Dog friendly" to DSTagTone.neutral),
            text = "The towpath as the lamps come on, under six bridges to the old lock.",
            numbers = listOf("3.6 km", "45 min", "5 m", "7"),
            stops = listOf("Boat yard", "Six bridges", "Old lock"),
        ),
        SavedRoute(
            title = "Old town loop",
            detail = "6.8 km, 1 h 50 min",
            picture = 2,
            tags = listOf(steady),
            text = "Cobbled lanes, two viewpoints and a bakery halfway round.",
            numbers = listOf("6.8 km", "1 h 50", "95 m", "1"),
            stops = listOf("Clock gate", "Upper terrace", "Corner bakery"),
        ),
        SavedRoute(
            title = "Lake shore",
            detail = "4.4 km, 55 min",
            picture = 4,
            tags = listOf(easy),
            text = "Reeds on one side and orchards on the other, with a bench wherever you want one.",
            numbers = listOf("4.4 km", "55 min", "18 m", "3"),
            stops = listOf("Reed pier", "Orchard bench", "Boat house"),
        ),
        SavedRoute(
            title = "Lighthouse road",
            detail = "7.2 km, 2 h",
            picture = 6,
            tags = listOf("Long" to DSTagTone.danger),
            text = "The long way out over the headland. The wind is part of it.",
            numbers = listOf("7.2 km", "2 h", "130 m", "0"),
            stops = listOf("Last bus stop", "Headland", "Lighthouse"),
        ),
    )

private const val SAVED = 1

private val places = trailPlaces.map { DSNavigationRailItem(it.glyph, it.label, it.badge, it.accessibilityLabel) }
private val collections = listOf("Weekend walks", "With the dog", "Rainy days").map { DSNavigationRailItem(DSGlyph.folder, it) }

/** A list and its page: side by side with a rail, or one at a time over the Tab Bar. */
@Composable
internal fun SavedScreen(place: SampleScreenPlace) {
    val notices = rememberTapNotices()
    var menu by sample("menu") { place.overlay == "menu" }
    var open by sample<Overlay?>("open") { null }
    var chosen by sample("route") { 0 }
    val panes = rememberDSSplitPaneState()
    val close = { open = null }
    SampleScaffold(
        bottomBar = { TrailTabs(SAVED) },
        side = {
            DSNavigationRail(
                items = places,
                selected = SAVED,
                onSelect = tabNotices(places.map { it.label }, SAVED),
                accessibilityLabel = "Main",
                header = { PlainIcon(DSGlyph.menu, "Open menu") { menu = true } },
                footer = { PlainIcon(DSGlyph.settings, "Settings", tapNotice("Settings")) },
            )
        },
        placement = DSScreenScaffoldPlacement.fill,
        notices = notices,
    ) {
        DSSplitPane(
            label = "Width of the list",
            closedLabel = "Closed",
            state = panes,
            primary = { beside ->
                RouteList(chosen.takeIf { beside }, { menu = true }) {
                    chosen = it
                    panes.show(DSSplitPaneSide.secondary)
                }
            },
        ) {
            key(chosen) {
                RoutePage(
                    route = routes[chosen],
                    open = open,
                    onOpen = { open = it },
                    onBack = { panes.show(DSSplitPaneSide.primary) },
                )
            }
        }
    }
    Covers(if (menu) "menu" else open)
    ScreenPanels(place) {
        PlacesDrawer(menu, { menu = false }, notices::demo)
        ShareSheet(open == Overlay.BottomSheet, close) { close() }
        DeleteDialog(open == Overlay.Dialog, close) { label ->
            close()
            if (label == "Delete") notices.show("Route deleted", action = "Undo")
        }
    }
}

@Composable
private fun PlainIcon(
    glyph: DSGlyph,
    label: String,
    onClick: () -> Unit,
) = DSIconButton(glyph, label, onClick, emphasis = DSIconButtonEmphasis.tertiary)

/** The saved routes, where the one at [chosen] is marked. */
@Composable
private fun RouteList(
    chosen: Int?,
    onMenu: () -> Unit,
    onChoose: (Int) -> Unit,
) {
    val scroll = rememberScrollState()
    var query by sample("query") { "" }
    DSScreenScaffold(
        topBar = {
            DSTopBar(
                title = "Saved",
                leading = DSTopBarLeading.menu,
                onLeading = onMenu,
                leadingLabel = "Menu",
                actions = listOf(DSBarAction(DSGlyph.filter, "Filter", onClick = tapNotice("Filter"))),
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
    ) {
        ScreenColumn {
            DSSearchField(query, { query = it }, "Clear", placeholder = "Search saved routes")
            DSListGroup {
                routes.forEachIndexed { index, route ->
                    row(route.title) {
                        DSListItem(
                            title = route.title,
                            subtitle = route.detail,
                            lines = DSListItemLines.two,
                            leading = DSListItemLeading.icon,
                            leadingIcon = DSGlyph.pin,
                            selected = index == chosen,
                            onClick = { onChoose(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoutePage(
    route: SavedRoute,
    open: Overlay?,
    onOpen: (Overlay?) -> Unit,
    onBack: () -> Unit,
) {
    val scroll = rememberScrollState()
    DSScreenScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                actions =
                    listOf(
                        DSBarAction(DSGlyph.share, "Share") { onOpen(Overlay.BottomSheet) },
                        DSBarAction(
                            glyph = DSGlyph.more,
                            label = "More",
                            anchor = { button ->
                                RouteMenu(
                                    open = open == Overlay.Menu,
                                    onDismiss = { if (open == Overlay.Menu) onOpen(null) },
                                    onDelete = { onOpen(Overlay.Dialog) },
                                    stays = false,
                                    button = button,
                                )
                            },
                        ) { onOpen(Overlay.Menu) },
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
    ) {
        DSReadableColumn(width = DSReadableColumnWidth.narrow) { ScreenColumn { RouteFacts(route) } }
    }
}

@Composable
private fun RouteFacts(route: SavedRoute) {
    DSImage(DSSamplePicture.all[route.picture - 1], route.title, ratio = DSImageRatio.wide)
    DSPageHeader(route.title, subtitle = route.detail)
    Tags(*route.tags.toTypedArray())
    DSText(route.text)
    DSFlowLayout {
        DSButton("Start walk", tapNotice("Start walk"), leadingIcon = DSGlyph.play)
        DSButton("Edit", tapNotice("Edit"), emphasis = DSButtonEmphasis.secondary)
    }
    DSGrid {
        listOf("Distance", "Walking time", "Climb", "Times walked").zip(route.numbers).forEach { (label, value) ->
            DSStatTile(value, label)
        }
    }
    Part("Stops") {
        DSListGroup {
            route.stops.forEach { stop ->
                row(stop) {
                    DSListItem(stop, leading = DSListItemLeading.icon, leadingIcon = DSGlyph.target, onClick = tapNotice(stop))
                }
            }
        }
    }
}

@Composable
private fun PlacesDrawer(
    open: Boolean,
    onClose: () -> Unit,
    onTap: (String) -> Unit,
) {
    val sections = listOf(DSNavigationDrawerSection(places), DSNavigationDrawerSection(collections, "Collections"))
    DSNavigationDrawer(
        open = open,
        onDismiss = onClose,
        sections = sections,
        selected = SAVED,
        onSelect = { onTap(sections.flatMap { section -> section.items }[it].label) },
        accessibilityLabel = "Menu",
        header = {
            DSListItem(
                title = "Sam Rivera",
                subtitle = "sam@example.com",
                lines = DSListItemLines.two,
                leading = DSListItemLeading.avatar,
                leadingContent = { DSAvatar("SR", size = DSAvatarSize.large, accessibilityLabel = "") },
            )
        },
        footer = {
            DSButton(
                "Settings",
                {
                    onClose()
                    onTap("Settings")
                },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
                leadingIcon = DSGlyph.settings,
            )
        },
    )
}
