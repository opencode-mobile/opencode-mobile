import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Follows the layout of the Recipients tab in the Wise app.
struct RecipientsScreen: View {
    @State private var isNoticeShown = true
    @State private var notices = ScreenNotices()

    private static let people = [
        ("Mara Pryce", "Card ending in 4410", "MP"), ("Robin Oakes", "robin@example.com", "RO"), ("Tomas Faris", "Card ending in 2087", "TF"),
        ("Olive Marsh", "Harbour Bank · 5521", "OM"), ("Hugo Varga", "Northern Savings · 3306", "HV"),
    ]

    var body: some View {
        MoneyScaffold(place: "Recipients", placement: .spread, notices: notices) {
            ScreenColumn {
                MoneyButton("Search", icon: .search, notices: notices).frame(maxWidth: .infinity, alignment: .trailing)
                ScreenGroup {
                    DSSectionHeader("All accounts")
                    DSListGroup {
                        ForEach(Self.people, id: \.0) { name, account, initials in
                            DSListItem(name, subtitle: account, lines: .two, leading: .avatar, trailing: .chevron, action: { notices.tap(name) }, leadingContent: {
                                DSAvatar(initials, size: .large)
                            })
                        }
                    }
                }
            }
        } foot: {
            if isNoticeShown {
                DSInlineNotice(
                    body: "Find the friends who already walk with Trail.", tone: .neutral, media: .sample(.five), action: .link,
                    actionLabel: "Open your contacts", isDismissible: true, dismissLabel: "Dismiss"
                ) { notices.tap("Open your contacts") } onDismiss: { isNoticeShown = false }
            }
        } topBar: {
            DSTopBar("Recipients", size: .large, leadingContent: { MoneyButton("Invite", icon: .gift, notices: notices) }, actionsContent: {
                MoneyButton("Add", emphasis: .primary, icon: .plus, notices: notices)
                MoneyButton("Upload", icon: .focus, notices: notices)
            })
        }
    }
}

/// Follows the layout of the Home tab in the Wise app.
struct MoneyHomeScreen: View {
    @State private var mask = AmountMask()
    @State private var isOfferShown = true
    @State private var account = 0
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let accounts = [("Main account", "€128.40"), ("Savings", "€0.00")]

    var body: some View {
        MoneyScaffold(place: "Home", notices: notices) {
            ScreenColumn {
                DSInlineNotice(
                    title: "Your Trail account is paused.", body: "One detail about you is still open.", tone: .danger, emphasis: .solid, action: .button,
                    actionLabel: "Finish setting up"
                ) { notices.tap("Finish setting up") }
                balance
                DSEdgeToEdge(kind: .scroll) {
                    DSButtonGroup([
                        DSButtonGroupItem("Send") { notices.tap("Send") },
                        DSButtonGroupItem("Add money", emphasis: .secondary) { notices.tap("Add money") },
                        DSButtonGroupItem("Request", emphasis: .secondary) { notices.tap("Request") },
                        DSButtonGroupItem("Upload", emphasis: .secondary, leadingIcon: .focus) { notices.tap("Upload") },
                    ], layout: .scroll, size: .compact, accessibilityLabel: "Money")
                }
                DSEdgeToEdge(kind: .scroll) {
                    DSCarousel(kind: .peek, itemWidth: .share(0.88), count: Self.accounts.count, current: $account, accessibilityLabel: "Accounts") {
                        card(Self.accounts[$0].0, Self.accounts[$0].1)
                    }
                }
                DSPageIndicator(count: Self.accounts.count, current: account + 1, accessibilityLabel: "Account \(account + 1) of \(Self.accounts.count)")
                    .frame(maxWidth: .infinity)
                if isOfferShown {
                    DSInlineNotice(
                        title: "Order a Trail card", body: "Pay with the money you keep here.", glyph: .card, isDismissible: true,
                        dismissLabel: "Dismiss", onDismiss: { isOfferShown = false }
                    )
                }
            }
        } topBar: {
            DSTopBar(leadingContent: {
                DSAvatar("RO", size: .medium, accessibilityLabel: "Robin Oakes", badge: DSBadge())
            }, actionsContent: {
                MoneyButton("Invite friends", emphasis: .primary, notices: notices)
                DSButton("Do more", emphasis: .secondary, size: .compact, trailingIcon: .plus) { notices.tap("Do more") }
            })
        }
    }

    private var balance: some View {
        VStack(alignment: .leading, spacing: theme.space.xs) {
            DSText("Total balance", tone: .muted)
            HStack(spacing: theme.space.sm) {
                DSText(mask.shown("128.40 EUR"), role: .heading)
                    .accessibilityLabel(mask.isOn ? "Balance hidden" : "128.40 EUR")
                DSIconButton(
                    mask.isOn ? .eye : .eyeOff, accessibilityLabel: mask.isOn ? "Show balance" : "Hide balance", emphasis: .secondary,
                    size: .compact
                ) { mask.isOn.toggle() }
                DSIconButton(.chart, accessibilityLabel: "Insights", emphasis: .secondary, size: .compact) { notices.tap("Insights") }
            }
        }
    }

    private func card(_ name: String, _ amount: String) -> some View {
        let shown = mask.shown(amount)
        return DSCard(content: {
            ScreenGroup {
                DSSplitRow {
                    DSText(name, role: .heading)
                } end: {
                    DSIcon(.chevronRight, size: .small, tone: .muted)
                }
                DSListGroup {
                    // As content of its own, so it has no ring round it in this style.
                    DSListItem(
                        shown, leading: .avatar, trailing: .chevron,
                        action: { notices.tap(shown) }, leadingContent: { DSIcon(.globe, size: .small) }
                    )
                    .accessibilityLabel(mask.isOn ? "Balance hidden" : amount)
                }
                MoneyButton("Account details", icon: .bank, notices: notices)
            }
            .padding(.top, theme.space.xxl)
        })
    }
}

/// Follows the layout of the currency list in the Wise app.
struct CurrencyScreen: View {
    @State private var search = ""
    @State private var currency: String?
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                DSSearchField(text: $search, placeholder: "Search", clearLabel: "Clear")
                DSPicker(sections: [
                    DSPickerSection("Your currencies", options: [
                        option("€", "EUR"), option("£", "GBP"), option("$", "USD"), option("kr", "SEK"),
                    ]),
                    DSPickerSection("All currencies", options: [
                        option("Fr", "CHF"), option("Kč", "CZK"), option("¥", "JPY"), option("zł", "PLN"),
                    ]),
                ], selection: $currency, accessibilityLabel: "Currency")
            }
        } topBar: {
            DSTopBar("Choose a currency", size: .large, leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func option(_ sign: String, _ code: String) -> DSPickerOption<String> {
        DSPickerOption(code, label: code) { DSAvatar(sign, size: .large) }
    }
}

/// Follows the layout of a balance chart in the Wise app's store pictures.
struct InterestScreen: View {
    private enum Period: String, CaseIterable { case half = "6 months", year = "Year" }

    @State private var period = Period.half
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    private static let paid = [
        ("Jul", 0.9), ("Aug", 1.05), ("Sep", 1.2), ("Oct", 1.1), ("Nov", 1.46), ("Dec", 1.7), ("Jan", 2.1), ("Feb", 1.8), ("Mar", 2.64), ("Apr", 2.9),
        ("May", 3.12), ("Jun", 3.42),
    ]

    var body: some View {
        DSScreenScaffold(placement: .spread) {
            ScreenColumn {
                VStack(alignment: .leading, spacing: theme.space.xs) {
                    DSText("Interest in June", tone: .muted)
                    DSText("3.42 EUR", role: .display)
                    DSText("0.30 EUR more than in May", tone: .muted)
                }
                chart
                DSSegmentedControl(
                    Period.allCases.map { DSInputOption($0, label: $0.rawValue) }, selection: $period, width: .fill, accessibilityLabel: "Period"
                )
                DSListGroup {
                    DSKeyValueRow("Rate today", value: "2.14%")
                    DSKeyValueRow("Paid out", value: "Every month")
                }
            }
        } foot: {
            DSButton("Add money", width: .fill) { notices.tap("Add money") }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", actions: [
                DSBarAction(.info, label: "About interest") { notices.tap("About interest") },
            ]) { model.open(page: nil) }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var chart: DSCharts {
        let shown = Self.paid.suffix(period == .half ? 6 : 12)
        return DSCharts(
            .bar, points: shown.map { DSChartPoint($0.0, value: $0.1, text: Self.euros($0.1)) }, chosen: shown.count - 1, height: 160,
            accessibilityLabel: "Interest by month", summary: "\(Self.euros(shown.map(\.1).reduce(0, +))) in \(shown.count) months", emptyText: "No interest yet"
        )
    }

    private static func euros(_ amount: Double) -> String { "\(amount.formatted(.number.precision(.fractionLength(2)).locale(Locale(identifier: "en-GB")))) EUR" }
}

/// A small button that says what it is.
private struct MoneyButton: View {
    let label: String
    var emphasis = DSButton.Emphasis.secondary
    var icon: DSGlyph?
    let notices: ScreenNotices

    init(_ label: String, emphasis: DSButton.Emphasis = .secondary, icon: DSGlyph? = nil, notices: ScreenNotices) {
        self.label = label
        self.emphasis = emphasis
        self.icon = icon
        self.notices = notices
    }

    var body: some View { DSButton(label, emphasis: emphasis, size: .compact, leadingIcon: icon) { notices.tap(label) } }
}

private struct MoneyScaffold<Content: View, Foot: View, TopBar: View>: View {
    let place: String
    let placement: DSScreenScaffoldPlacement
    let notices: ScreenNotices
    let content: Content
    let foot: Foot
    let topBar: TopBar

    init(
        place: String, placement: DSScreenScaffoldPlacement = .top, notices: ScreenNotices, @ViewBuilder content: () -> Content,
        @ViewBuilder foot: () -> Foot = { EmptyView() }, @ViewBuilder topBar: () -> TopBar
    ) {
        self.place = place
        self.placement = placement
        self.notices = notices
        self.content = content()
        self.foot = foot()
        self.topBar = topBar()
    }

    var body: some View {
        DSScreenScaffold(placement: placement) { content } foot: { foot } topBar: { topBar } bottomBar: {
            DSTabBar([
                DSTabBarItem(id: "Home", glyph: .home, label: "Home"),
                DSTabBarItem(id: "Cards", glyph: .card, label: "Cards"),
                DSTabBarItem(id: "Recipients", glyph: .users, label: "Recipients"),
                DSTabBarItem(id: "Payments", glyph: .transfer, label: "Payments"),
            ], selection: notices.staying(on: place))
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}
