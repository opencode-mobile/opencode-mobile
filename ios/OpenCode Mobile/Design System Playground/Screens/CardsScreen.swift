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
                    DSText("Plastic card", role: .bodyStrong)
                    DSText("•••• 2718", role: .bodyStrong)
                }
                .frame(maxWidth: .infinity)
                ScreenInset(share: 0.9) {
                    DSGrid(columns: .three) {
                        action(.grid, "See code")
                        action(.card, "Card number")
                        action(.lock, "Put on hold")
                    }
                }
                ScreenGroup {
                    DSSectionHeader("Look after it")
                    DSListGroup {
                        DSListItem("Where it may be used", leading: .icon, trailing: .chevron, action: {
                            notices.tap("Where it may be used")
                        }, leadingContent: { DSIcon(.settings) })
                    }
                }
            }
        } topBar: {
            DSTopBar("Wallet", size: .large, actionsContent: { DSFloatingActionButton("Add a card", size: .small) { notices.tap("Add a card") } })
        } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Today", glyph: .home, label: "Today"),
                DSTabBarItem(id: "Wallet", glyph: .card, label: "Wallet"),
                DSTabBarItem(id: "People", glyph: .user, label: "People"),
                DSTabBarItem(id: "In & out", glyph: .send, label: "In & out"),
            ], selection: notices.staying(on: "Today"))
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    /// In a bank card's proportions.
    private var card: some View {
        DSSurface(level: .inverse, corner: .md) {
            ZStack {
                VStack(alignment: .leading, spacing: 0) {
                    DSSplitRow {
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
        DSIconButton(glyph, accessibilityLabel: label, emphasis: .primary, label: .below) { notices.tap(label) }
    }
}
