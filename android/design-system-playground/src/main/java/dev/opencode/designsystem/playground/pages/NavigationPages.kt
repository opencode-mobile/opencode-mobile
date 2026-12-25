package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSFloatingDock
import dev.opencode.designsystem.components.navigation.DSForcedItem
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTabBarLabels
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSToolbar
import dev.opencode.designsystem.components.navigation.DSToolbarPlacement
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.Section
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.playground.Specimen
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

val NavigationPages: PageMap =
    mapOf(
        "topBar" to { TopBarSpecimens() },
        "tabBar" to { TabBarSpecimens() },
        "tabs" to { TabsSpecimens() },
        "toolbar" to { ToolbarSpecimens() },
        "floatingDock" to { FloatingDockSpecimens() },
    )

private val barActions = listOf(DSBarAction(DSGlyph.search, "Search") {}, DSBarAction(DSGlyph.more, "More") {})

@Composable
private fun TopBarSpecimens() {
    Section("State") {
        Specimen("resting") { DSTopBar("Weekend trip", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = barActions) }
        Specimen("scrolled") {
            DSTopBar("Weekend trip", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = barActions, scrolled = true)
        }
    }
    Section("Large") {
        Specimen("resting") {
            DSTopBar(
                title = "Weekend trip",
                subtitle = "Three stops",
                size = DSTopBarSize.large,
                leading = DSTopBarLeading.menu,
                leadingLabel = "Menu",
                actions = barActions,
            )
        }
        Specimen("scrolled") {
            DSTopBar(
                "Weekend trip",
                size = DSTopBarSize.large,
                leading = DSTopBarLeading.menu,
                leadingLabel = "Menu",
                actions = barActions,
                scrolled = true,
            )
        }
    }
    Section("Leading") {
        DSTopBarLeading.entries.forEach { leading ->
            Specimen(leading.name) {
                DSTopBar("Trip", subtitle = "Three stops", leading = leading, leadingLabel = leading.name, actions = barActions.take(1))
            }
        }
        Specimen("a long title") {
            DSTopBar(
                "A very long title that cannot fit on one line",
                leading = DSTopBarLeading.close,
                leadingLabel = "Close",
                actions = barActions,
            )
        }
    }
    Section("Scroll it") {
        DSTopBarSize.entries.forEach { size ->
            val scroll = rememberScrollState()
            val scrolled by remember { derivedStateOf { scroll.value > 0 } }
            ChromeFrame(
                height = 300.dp,
                page = {},
            ) {
                Column {
                    DSTopBar("Places", size = size, leading = DSTopBarLeading.back, leadingLabel = "Back", scrolled = scrolled)
                    Column(Modifier.weight(1f).verticalScroll(scroll)) { repeat(3) { SampleRows() } }
                }
            }
        }
    }
    SettingSection("topBar", "actionFill") {
        DSTopBar(
            "Weekend trip",
            leading = DSTopBarLeading.back,
            leadingLabel = "Back",
            actions = barActions + DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {},
        )
    }
    val tonal = mapOf("actionFill" to "tonal")
    SettingSection(
        "topBar",
        "actionSize",
        hint = "With tonal actions.",
        values = listOf("controlSm", "controlMd", "touch", "controlLg"),
        with = tonal,
    ) { SampleTopBar() }
    listOf("ghost", "tonal").forEach { fill ->
        SettingSection("topBar", "actionGlyph", hint = "With $fill actions.", with = mapOf("actionFill" to fill)) { SampleTopBar() }
    }
    SettingSection(
        "topBar",
        "actionGroup",
        hint = "With tonal actions: a primary one too, one alone, then the first pressed, focused and disabled.",
        with = tonal,
    ) {
        Column {
            SampleTopBar(barActions + DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {})
            SampleTopBar(barActions.take(1))
            DSForcedItem(0, DSInteractionState.pressed) { SampleTopBar() }
            DSForcedItem(0, DSInteractionState.focused) { SampleTopBar() }
            SampleTopBar(listOf(DSBarAction(DSGlyph.search, "Search", enabled = false) {}) + barActions.drop(1))
        }
    }
    SettingSection("topBar", "backGlyph") { SampleTopBar() }
}

@Composable
private fun SampleTopBar(actions: List<DSBarAction> = barActions) {
    DSTopBar("Weekend trip", leading = DSTopBarLeading.back, leadingLabel = "Back", actions = actions)
}

private val places =
    listOf(
        DSTabBarItem(DSGlyph.home, "Home"),
        DSTabBarItem(DSGlyph.inbox, "Inbox", badge = 3, accessibilityLabel = "Inbox, 3 new"),
        DSTabBarItem(DSGlyph.calendar, "Plans"),
        DSTabBarItem(DSGlyph.user, "Profile"),
    )

@Composable
private fun SampleTabBar(
    labels: DSTabBarLabels = DSTabBarLabels.always,
    start: Int = 0,
) {
    var selected by remember { mutableIntStateOf(start) }
    DSTabBar(places, selected, { selected = it }, labels = labels)
}

@Composable
private fun TabBarSpecimens() {
    Section("Labels") {
        DSTabBarLabels.entries.forEachIndexed { index, labels -> Specimen(labels.name) { SampleTabBar(labels, index) } }
    }
    Section("State", "On the second item.") {
        DSInteractionState.entries.forEach { state -> Specimen(state.name) { DSForcedItem(1, state) { SampleTabBar() } } }
        Specimen("selected") { SampleTabBar(start = 1) }
    }
    SettingSection("tabBar", "fill") { SampleTabBar() }
}

private val views = listOf("Overview", "Route", "Packing", "Budget", "Photos", "Notes").map { DSTabsItem(it) }

@Composable
private fun SampleTabs(
    width: DSTabsWidth,
    items: List<DSTabsItem> = if (width == DSTabsWidth.fill) views.take(3) else views,
    start: Int = 0,
) {
    var selected by remember { mutableIntStateOf(start) }
    DSTabs(items, selected, { selected = it }, width = width, accessibilityLabel = "Trip")
}

@Composable
private fun TabsSpecimens() {
    Section("Width") {
        DSTabsWidth.entries.forEach { width -> Specimen(width.name) { SampleTabs(width, start = 1) } }
        Specimen("scroll, the last one selected") { SampleTabs(DSTabsWidth.scroll, start = views.lastIndex) }
    }
    Section("State", "On the second item.") {
        DSInteractionState.entries.forEach { state ->
            Specimen(state.name) { DSForcedItem(1, state) { SampleTabs(DSTabsWidth.fill) } }
        }
        Specimen("selected") { SampleTabs(DSTabsWidth.fill, start = 1) }
        Specimen("disabled") {
            SampleTabs(DSTabsWidth.fill, listOf(DSTabsItem("Overview"), DSTabsItem("Route", enabled = false), DSTabsItem("Packing")))
        }
    }
    Section("With content") {
        var selected by remember { mutableIntStateOf(0) }
        val texts = listOf("Harbour, lighthouse, mill.", "Tent, lamp, two flasks.", "Forty for food, twenty for the ferry.")
        DSTabs(
            items = listOf("Route", "Packing", "Budget").map { DSTabsItem(it) },
            selected = selected,
            onSelect = { selected = it },
            width = DSTabsWidth.fill,
        )
        DSText(texts[selected])
    }
}

private val edits =
    listOf(
        DSBarAction(DSGlyph.share, "Share") {},
        DSBarAction(DSGlyph.edit, "Edit") {},
        DSBarAction(DSGlyph.copy, "Copy") {},
        DSBarAction(DSGlyph.bookmark, "Save", enabled = false) {},
        DSBarAction(DSGlyph.trash, "Delete") {},
    )

@Composable
private fun ToolbarSpecimens() {
    Section("Placement") {
        Specimen("bottom") { DSToolbar(edits, accessibilityLabel = "Page actions") }
        Specimen("inline") { DSToolbar(edits.take(4), placement = DSToolbarPlacement.inline, accessibilityLabel = "Page actions") }
    }
    Section("On a screen") {
        ChromeFrame(height = 260.dp) { DSToolbar(edits, Modifier.align(Alignment.BottomCenter)) }
    }
}

private val dockActions =
    listOf(
        DSBarAction(DSGlyph.list, "List") {},
        DSBarAction(DSGlyph.search, "Search") {},
        DSBarAction(DSGlyph.plus, "Add", DSIconButtonEmphasis.primary) {},
        DSBarAction(DSGlyph.bell, "Alerts") {},
    )

@Composable
private fun FloatingDockSpecimens() {
    Section("Enabled") {
        Column(Modifier.fillMaxWidth().padding(DSTheme.space.md), Arrangement.Center) {
            DSFloatingDock(dockActions, accessibilityLabel = "Quick actions")
        }
    }
    Section("Over a screen") {
        ChromeFrame(height = 300.dp) {
            DSFloatingDock(dockActions, Modifier.align(Alignment.BottomCenter).padding(bottom = DSTheme.space.xl))
        }
    }
}
