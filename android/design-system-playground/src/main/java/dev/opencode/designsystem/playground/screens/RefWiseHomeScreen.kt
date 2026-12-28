package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonGroup
import dev.opencode.designsystem.components.actions.DSButtonGroupItem
import dev.opencode.designsystem.components.actions.DSButtonGroupLayout
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCarouselWidth
import dev.opencode.designsystem.components.data.DSPageIndicator
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.layout.DSSplitRow
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private const val HIDDEN = "••••"
private const val CARD_SHARE = 0.88f
private val accounts = listOf("Main account" to "€128.40", "Savings" to "€0.00")

/** The home of a money app, made for Wise in dark. */
@Composable
internal fun RefWiseHomeScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leadingContent = {
                    DSAvatar("RO", size = DSAvatarSize.medium, accessibilityLabel = "Robin Oakes", badge = { DSBadge() })
                },
                actions =
                    listOf(
                        DSBarButton("Invite friends", DSButtonEmphasis.primary, onClick = tapNotice("Invite friends")),
                        DSBarButton("Do more", trailingIcon = DSGlyph.plus, onClick = tapNotice("Do more")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { MoneyPlaces(selected = 0) },
        scroll = scroll,
    ) {
        ScreenColumn {
            DSInlineNotice(
                title = "Your Trail account is paused.",
                body = "One detail about you is still open.",
                tone = DSInlineNoticeTone.danger,
                emphasis = DSInlineNoticeEmphasis.solid,
                action = DSInlineNoticeAction.button,
                actionLabel = "Finish setting up",
                onAction = tapNotice("Finish setting up"),
            )
            var hidden by sample("hidden") { false }
            Balance(hidden) { hidden = !hidden }
            MoneyActions()
            Accounts(hidden)
            CardOffer()
        }
    }
}

@Composable
private fun Balance(
    hidden: Boolean,
    onHide: () -> Unit,
) = Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
    DSText("Total balance", tone = DSTextTone.muted)
    Line {
        DSText(if (hidden) HIDDEN else "128.40 EUR", role = DSTextRole.heading)
        RoundButton(if (hidden) DSGlyph.eye else DSGlyph.eyeOff, if (hidden) "Show balance" else "Hide balance", onHide)
        RoundButton(DSGlyph.chart, "Insights", tapNotice("Insights"))
    }
}

@Composable
private fun MoneyActions() =
    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
        DSButtonGroup(
            buttons =
                listOf(
                    DSButtonGroupItem("Send", tapNotice("Send")),
                    DSButtonGroupItem("Add money", tapNotice("Add money"), DSButtonEmphasis.secondary),
                    DSButtonGroupItem("Request", tapNotice("Request"), DSButtonEmphasis.secondary),
                    DSButtonGroupItem("Upload", tapNotice("Upload"), DSButtonEmphasis.secondary, leadingIcon = DSGlyph.focus),
                ),
            layout = DSButtonGroupLayout.scroll,
            accessibilityLabel = "Money",
        )
    }

@Composable
private fun RoundButton(
    glyph: DSGlyph,
    label: String,
    onClick: () -> Unit,
) = DSIconButton(glyph, label, onClick, emphasis = DSIconButtonEmphasis.secondary, size = DSIconButtonSize.compact)

@Composable
private fun ColumnScope.Accounts(hidden: Boolean) {
    var first by sample("account") { 0 }
    PageCarousel(
        label = "Accounts",
        width = DSCarouselWidth.Share(CARD_SHARE),
        onFirstChange = { first = it },
        pages = accounts.map { (name, amount) -> { Account(name, if (hidden) HIDDEN else amount) } },
    )
    DSPageIndicator(
        count = accounts.size,
        current = first + 1,
        modifier = Modifier.align(Alignment.CenterHorizontally),
        accessibilityLabel = "Page ${first + 1} of ${accounts.size}",
    )
}

@Composable
private fun Account(
    name: String,
    amount: String,
) = DSCard {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = DSTheme.space.xxl),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
    ) {
        DSSplitRow(
            start = { DSText(name, role = DSTextRole.heading) },
            end = { DSIcon(DSGlyph.chevronRight, size = DSIconSize.small, tone = DSIconTone.muted) },
        )
        DSListGroup {
            row {
                DSListItem(
                    title = amount,
                    leading = DSListItemLeading.icon,
                    leadingContent = { DSIcon(DSGlyph.globe, size = DSIconSize.small) },
                    trailing = DSListItemTrailing.chevron,
                    onClick = tapNotice(amount),
                )
            }
        }
        SmallButton("Account details", leadingIcon = DSGlyph.bank)
    }
}

@Composable
private fun CardOffer() {
    var offered by sample("offered") { true }
    if (!offered) return
    DSInlineNotice(
        title = "Order a Trail card",
        body = "Pay with the money you keep here.",
        glyph = DSGlyph.card,
        dismissible = true,
        dismissLabel = "Dismiss",
        onDismiss = { offered = false },
    )
}
