package dev.opencode.designsystem.playground.screens

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.components.lists.DSFeatureItem
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

/** The tabs of the two money screens. */
@Composable
internal fun MoneyPlaces(selected: Int) {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Today"),
            DSTabBarItem(DSGlyph.card, "Wallet"),
            DSTabBarItem(DSGlyph.users, "People"),
            DSTabBarItem(DSGlyph.transfer, "In & out"),
        )
    DSTabBar(items, selected, tabNotices(items.map { it.label }, selected))
}

/** A list of things to know, each a glyph with a title and maybe some words. */
@Composable
internal fun Features(vararg features: Triple<DSGlyph, String, String>) =
    Apart(DSTheme.space.xl) { features.forEach { (glyph, title, words) -> DSFeatureItem(glyph, title, words) } }
