package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.actions.DSFloatingActionButton
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonLabel
import dev.opencode.designsystem.components.actions.DSFloatingActionButtonSize
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.layout.DSGrid
import dev.opencode.designsystem.components.layout.DSGridColumns
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTabBar
import dev.opencode.designsystem.components.navigation.DSTabBarItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceCorner
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextAlign
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private const val CARD_SHARE = 0.85f
private const val ACTIONS_SHARE = 0.9f
private const val BANK_CARD = 1.586f

/** The chip on a bank card. */
private val CHIP = DpSize(40.dp, 30.dp)

/** The cards page, made for Wise in light. */
@Composable
internal fun RefWiseScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Cards",
                size = DSTopBarSize.large,
                actionsContent = { OrderButton() },
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { MoneyTabBar() },
        scroll = scroll,
    ) {
        Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(DSTheme.space.xxl), Alignment.CenterHorizontally) {
            Centered(CARD_SHARE) { BankCard() }
            Line(gap = DSTheme.space.lg) {
                DSText("Physical card", role = DSTextRole.bodyStrong)
                DSText("•••• 2718", role = DSTextRole.bodyStrong)
            }
            Centered(ACTIONS_SHARE) {
                DSGrid(columns = DSGridColumns.three) {
                    CardAction(DSGlyph.grid, "Show PIN")
                    CardAction(DSGlyph.card, "Card details")
                    CardAction(DSGlyph.lock, "Freeze card")
                }
            }
            Part("Manage card") {
                DSListGroup {
                    row {
                        DSListItem(
                            title = "Manage payment methods",
                            leading = DSListItemLeading.icon,
                            leadingIcon = DSGlyph.settings,
                            trailing = DSListItemTrailing.chevron,
                            onClick = tapNotice("Manage payment methods"),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun OrderButton() =
    DSFloatingActionButton(
        glyph = null,
        labelContent = "Order a card",
        onClick = tapNotice("Order a card"),
        size = DSFloatingActionButtonSize.small,
        label = DSFloatingActionButtonLabel.extended,
    )

@Composable
private fun BankCard() =
    DSSurface(Modifier.fillMaxWidth().aspectRatio(BANK_CARD), level = DSSurfaceLevel.inverse, corner = DSSurfaceCorner.md) {
        Box(Modifier.fillMaxSize().padding(DSTheme.space.lg)) {
            TwoEnds(
                start = { DSIcon(DSGlyph.card, size = DSIconSize.large, tone = DSIconTone.inverse) },
                end = { DSText("Trail", role = DSTextRole.heading, tone = DSTextTone.inverse) },
            )
            DSSurface(Modifier.align(Alignment.CenterStart).size(CHIP), DSSurfaceLevel.raised, DSSurfaceCorner.xs) {}
            DSText("ROBIN OAKES", Modifier.align(Alignment.BottomStart), role = DSTextRole.label, tone = DSTextTone.inverse)
        }
    }

@Composable
private fun CardAction(
    glyph: DSGlyph,
    label: String,
) = Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
    DSIconButton(glyph, label, tapNotice(label), emphasis = DSIconButtonEmphasis.primary)
    DSText(label, role = DSTextRole.labelSmall, tone = DSTextTone.accent, align = DSTextAlign.center)
}

@Composable
private fun MoneyTabBar() {
    val items =
        listOf(
            DSTabBarItem(DSGlyph.home, "Home"),
            DSTabBarItem(DSGlyph.card, "Card"),
            DSTabBarItem(DSGlyph.user, "Recipients"),
            DSTabBarItem(DSGlyph.send, "Payments"),
        )
    DSTabBar(items, selected = 0, onSelect = tabNotices(items.map { it.label }, selected = 0))
}
