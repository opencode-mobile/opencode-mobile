package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeFlush
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemToneOf
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTabsWidth
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook

private val kinds =
    listOf(
        "Coats",
        "Jumpers",
        "Rainwear",
        "Walking trousers",
        "Boots",
        "Thick socks",
        "Hats and scarves",
        "Gloves",
        "Rucksacks",
        LAST_PAIRS,
        "Second layers",
        "Nightwear",
        "Mending kits",
    )

private const val LAST_PAIRS = "Last pairs, half price"

/** Where to look in a shop, made for Zalando in light. */
@Composable
internal fun RefZalandoFindScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            var words by sample("words") { "" }
            DSTopBar(
                title = null,
                scrolled = scroll.isScrolled(),
                search = {
                    DSSearchField(
                        value = words,
                        onValueChange = { words = it },
                        clearLabel = "Clear",
                        placeholder = "Find a coat",
                        trailing = {
                            DSIconButton(
                                glyph = DSGlyph.sparkles,
                                accessibilityLabel = "Ask for advice",
                                onClick = tapNotice("Ask for advice"),
                                size = DSIconButtonSize.match,
                                look = DSIconButtonLook.quiet,
                            )
                        },
                    )
                },
                below = {
                    var place by sample("place") { 1 }
                    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                        DSTabs(
                            items = listOf("Town", "Hills", "Sea").map { DSTabsItem(it) },
                            selected = place,
                            onSelect = { place = it },
                            width = DSTabsWidth.fill,
                            accessibilityLabel = "Where you will wear it",
                        )
                    }
                },
            )
        },
        bottomBar = { ShopTabs(selected = 1) },
        scroll = scroll,
        look = DSScreenScaffoldLook.tight,
    ) {
        DSEdgeToEdge(flush = DSEdgeToEdgeFlush.top) {
            DSListGroup(Modifier.padding(horizontal = pagePadding(DSScreenScaffoldLook.tight))) {
                kinds.forEach { kind ->
                    row {
                        DSListItem(
                            title = kind,
                            trailing = DSListItemTrailing.chevron,
                            tone = if (kind == LAST_PAIRS) DSListItemTone.danger else DSListItemTone.default,
                            toneOf = DSListItemToneOf.row,
                            look = DSListItemLook.own("zalando.way"),
                            onClick = tapNotice(kind),
                        )
                    }
                }
            }
        }
    }
}
