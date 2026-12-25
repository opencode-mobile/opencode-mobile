import DesignSystemKit
import SwiftUI

/// Follows the layout of the Cards page in the Wise app.
struct CardsScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            VStack(alignment: .leading, spacing: theme.space.xxl) {
                ScreenInset(share: 0.85) { card }
                HStack(spacing: theme.space.lg) {
                    DSText("Physical card", role: .bodyStrong)
                    DSText("•••• 2718", role: .bodyStrong)
                }
                .frame(maxWidth: .infinity)
                ScreenInset(share: 0.9) {
                    DSGrid(columns: .three) {
                        action(.grid, "Show PIN")
                        action(.card, "Card details")
                        action(.lock, "Freeze card")
                    }
                }
                ScreenGroup {
                    DSSectionHeader("Manage card")
                    DSListGroup {
                        DSListItem("Manage payment methods", leading: .icon, trailing: .chevron, action: {
                            notices.tap("Manage payment methods")
                        }, leadingContent: { DSIcon(.settings) })
                    }
                }
            }
        } topBar: {
            DSTopBar("Cards", size: .large, actionsContent: { DSFloatingActionButton("Order a card", size: .small) { notices.tap("Order a card") } })
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Home", glyph: .home, label: "Home"),
                DSTabBarItem(id: "Card", glyph: .card, label: "Card"),
                DSTabBarItem(id: "Recipients", glyph: .user, label: "Recipients"),
                DSTabBarItem(id: "Payments", glyph: .send, label: "Payments"),
            ], selection: notices.staying(on: "Home"))
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    /// In a bank card's proportions.
    private var card: some View {
        DSSurface(level: .inverse, corner: .md) {
            ZStack {
                VStack(alignment: .leading, spacing: 0) {
                    ScreenSplit {
                        DSIcon(.card, size: .large, tone: .inverse)
                    } end: {
                        DSText("Trail", role: .heading, tone: .inverse)
                    }
                    Spacer(minLength: 0)
                    DSText("ROBIN OAKES", role: .label, tone: .inverse)
                }
                // The chip.
                DSSurface(level: .raised, corner: .xs) { Color.clear.frame(width: 40, height: 30) }
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(theme.space.lg)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .aspectRatio(1.586, contentMode: .fit)
    }

    private func action(_ glyph: DSGlyph, _ label: String) -> some View {
        VStack(spacing: theme.space.sm) {
            DSIconButton(glyph, accessibilityLabel: label, emphasis: .primary) { notices.tap(label) }
            // The button says the same words.
            DSText(label, role: .labelSmall, tone: .accent).multilineTextAlignment(.center).accessibilityHidden(true)
        }
        .frame(maxWidth: .infinity)
    }
}
