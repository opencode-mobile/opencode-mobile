package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.spec.DSGlyph

/** The tabs of the two money screens. */
@Composable
internal fun MoneyPlaces(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Home"),
            DSTabBarItem(DSGlyph.card, "Cards"),
            DSTabBarItem(DSGlyph.users, "Recipients"),
            DSTabBarItem(DSGlyph.transfer, "Payments"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected))
}
