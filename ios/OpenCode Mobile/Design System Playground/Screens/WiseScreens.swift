import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `wise` is modelled on.
    static let wise = [
        DrawnScreen("refWisePayments", "Made for Wise, dark. A large title, three chips and a card for each thing to set up.") { ChipInScreen() },
        DrawnScreen("refWiseConsent", "Made for Wise, dark. A question, what each answer means, and two answers.") { StepCountScreen() },
        DrawnScreen("refWiseIntro", "Made for Wise, dark. A drawing, a loud title, four steps and one button that stays in place.") { LanternScreen() },
        DrawnScreen(
            "refWiseGuide", "Made for Wise, dark. A picture with a title on it, and the page rising over its foot with an amount, three actions and advice."
        ) { IslandScreen() },
        DrawnScreen("refWiseAccount", "Made for Wise, dark. A card tucked behind the page, one large amount, cards under it and a dock of four actions.") {
            BoatFundScreen()
        },
    ]
}

private extension DSTopBarLeadingAction {
    static let accent = DSTopBarLeadingAction(emphasis: .secondary, look: .accent)
}

/// Things that explain a feature, one under the other.
private struct Features: View {
    let items: [(glyph: DSGlyph, title: String, words: String)]
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(alignment: .leading, spacing: theme.space.xl) {
            ForEach(items, id: \.title) { DSFeatureItem($0.glyph, title: $0.title, body: $0.words) }
        }
    }
}

/// A picture on nothing, which an Image would put on a ground.
private struct Drawing: View {
    let name: String
    let ratio: CGFloat

    var body: some View { Color.clear.aspectRatio(ratio, contentMode: .fit).overlay { Image(name).resizable().scaledToFit() } }
}

// MARK: Chip in

/// Follows the layout of a tab in the Wise app.
private struct ChipInScreen: View {
    @State private var often: String? = "Weekly"
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    private static let pots: [(glyph: DSGlyph, title: String, words: String)] = [
        (.users, "Picnic pot", "Everyone who walked puts in the same for bread and cheese."),
        (.coins, "Saturday coins", "A little something for the children, every week."),
        (.music, "Choir box", "Five euros aside after each rehearsal."),
        (.banknote, "Mooring", "Settle with the harbour when the boat is in."),
        (.sun, "Lantern club", "Stay a member from one autumn to the next."),
        (.gift, "Surprises", "Hidden from the others until the day."),
    ]

    var body: some View {
        MoneyScaffold(place: "In & out", notices: notices) {
            ScreenColumn {
                DSChips(
                    ["Weekly", "Now and then", "Once"].map { DSInputOption($0) }, selection: $often, layout: .wrap, look: .own("wise.ways"), accessibilityLabel: "How often"
                )
                // Close under the title.
                .padding(.top, -theme.space.md)
                ForEach(Self.pots, id: \.title) { pot in
                    DSCard(look: .quiet, content: {
                        DSListItem(
                            pot.title, subtitle: pot.words, lines: .three, leading: .avatar, trailing: .chevron, look: .own("wise.offer"),
                            action: { notices.tap(pot.title) }, leadingContent: {
                                DSAvatar(
                                    "", size: .large, content: .icon, glyph: pot.glyph,
                                    badge: DSBadge(kind: .glyph, tone: .accent, glyph: .plus, accessibilityLabel: "Not joined"), badgePlace: .bottom
                                )
                                .environment(\.dsTheme, theme.overriding("avatar", ["fill": "outline"]))
                            }
                        )
                    })
                }
            }
        } topBar: {
            // A little lower than the scaffold puts it.
            DSTopBar("Chip in", size: .large).padding(.top, theme.space.sm)
        }
    }
}

// MARK: Ask before counting

/// Follows the layout of a consent question in the Wise app.
private struct StepCountScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            VStack(alignment: .leading, spacing: theme.space.xl) {
                ScreenColumn {
                    DSPageHeader(
                        "May we count your steps on the coast path from now on, day and night?",
                        subtitle: "Steps tell us which stretch wears out first. We add them up once a week and never look at who walked, or at what hour they did."
                    )
                    VStack(alignment: .leading, spacing: theme.space.xl) {
                        answer("With your steps", .map, "Holes are filled sooner", "The crew goes where most feet have been, often before the rain does. You can stop counting on any day.")
                        answer("Without them", .calendar, "We look twice a year", "Someone walks the whole path in spring and in autumn, with a notebook, and may miss a hole or two.")
                    }
                }
                DSLink("path notes", placement: .inline, before: "The long answer is in the ", after: ".") { notices.tap("path notes") }
                    .multilineTextAlignment(.center)
                    .frame(maxWidth: .infinity)
                    .padding(.bottom, theme.space.sm)
                ScreenColumn {
                    DSButton("Count mine", width: .fill) { notices.tap("Count mine") }
                    DSButton("Rather not", emphasis: .tertiary, width: .fill, look: .accent) { notices.tap("Rather not") }
                }
            }
        } topBar: {
            DSTopBar()
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func answer(_ title: String, _ glyph: DSGlyph, _ what: String, _ words: String) -> some View {
        VStack(alignment: .leading, spacing: theme.space.xl) {
            DSSectionHeader(title)
            Features(items: [(glyph, what, words)])
        }
    }
}

// MARK: Before the first lantern

/// Follows the layout of a page in the Wise app that introduces something new.
private struct LanternScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            VStack(alignment: .leading, spacing: theme.space.xl) {
                Drawing(name: "wiseLanterns", ratio: 16 / 9)
                    .frame(maxWidth: theme.size.touch * 6)
                    .frame(maxWidth: .infinity)
                    .accessibilityElement()
                    .accessibilityLabel("Three paper lanterns over the water")
                    .accessibilityAddTraits(.isImage)
                VStack(alignment: .leading, spacing: theme.space.xxl) {
                    DSText("Light up the old quay tonight", role: .display).multilineTextAlignment(.center).frame(maxWidth: .infinity)
                    Features(items: [
                        (.palette, "Pick a colour that your whole street can agree on", ""),
                        (.edit, "Write a wish inside with a soft pencil, in any language, as long as it fits on two short lines", ""),
                        (.pin, "Hang it by the water before eight", ""), (.camera, "Find it again the next day in the pictures of the morning", ""),
                    ])
                }
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", leadingAction: .accent, onLeading: { model.open(page: nil) })
        } bottomBar: {
            DSToolbar(accessibilityLabel: "Begin") {
                DSButtonGroup([DSButtonGroupItem("Fold one") { notices.tap("Fold one") }], distribution: .fill, accessibilityLabel: "Begin")
            }
            .environment(\.dsTheme, theme.overriding("toolbar", ["fill": "surface"]))
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }
}

// MARK: Three days away

/// Follows the layout of a travel page in the Wise app.
private struct IslandScreen: View {
    @State private var purse: String? = "Walking money"
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            VStack(spacing: theme.space.xxl) {
                VStack(spacing: 0) {
                    DSMediaHeader(
                        "Heron Isle", subtitle: "Three days on", avatar: DSAvatar("", size: .xl, content: .image, source: .sample(.five)), leading: .back, leadingLabel: "Back",
                        onLeading: { model.open(page: nil) }
                    ) { DSImage(.sample(.two), ratio: .free, accessibilityLabel: "The island at dusk") }
                    amount
                }
                VStack(spacing: theme.space.xl) {
                    DSGrid(columns: .three) {
                        action(.pin, "Huts near by")
                        action(.plus, "Put some in", emphasis: .primary)
                        action(.users, "Share a bill")
                    }
                    DSDivider(look: .strong)
                }
                VStack(alignment: .leading, spacing: theme.space.xl) {
                    Features(items: [(.moon, "Pack a torch", "The north path has no lamps, and it is dark by six.")])
                    ScreenGroup {
                        Features(items: [(
                            .clock, "The last boat leaves at nine, from the pier by the old lighthouse",
                            "It does not wait. Whoever misses it gets soup and a bunk from the harbour master."
                        )])
                        DSLink("See every sailing") { notices.tap("See every sailing") }
                    }
                }
            }
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var amount: some View {
        VStack(spacing: theme.space.sm) {
            DSSelect(["Walking money", "Boat fund"].map { DSInputOption($0) }, selection: $purse, placeholder: "Pay from", shape: .chip, accessibilityLabel: "Pay from") {
                DSAvatar("", content: .image, source: .sample(.four))
            }
            VStack(spacing: theme.space.xs) {
                WrapLayout(spacing: 0, lines: 0, isCentered: true) {
                    DSText("Left for the trip", tone: .muted)
                    DSIconButton(.help, accessibilityLabel: "About this amount", emphasis: .tertiary, size: .compact) { notices.tap("About this amount") }
                }
                .fixedSize()
                DSText("64 EUR", role: .figure)
            }
        }
        .frame(maxWidth: .infinity)
    }

    private func action(_ glyph: DSGlyph, _ label: String, emphasis: DSIconButton.Emphasis = .secondary) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: emphasis, label: .below, look: emphasis == .secondary ? .own("wise.soft") : nil) { notices.tap(label) }
    }
}

// MARK: Boat fund

/// Follows the layout of a page about one pot of money in the Wise app.
private struct BoatFundScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(wash: theme.colors.surfaceRaised) {
            DSEdgeToEdge {
                VStack(spacing: 0) {
                    behind
                    rising
                }
            }
        } topBar: {
            DSTopBar(leading: .back, leadingLabel: "Back", leadingAction: .accent, onLeading: { model.open(page: nil) }, actionsContent: {
                DSButton("Pocket", size: .compact, trailingIcon: .plus) { notices.tap("Pocket") }
            })
        } floating: {
            DSSnackbarHost(notices.host)
        } floatingCenter: {
            DSFloatingDock([
                DSBarAction(.plus, label: "Put in") { notices.tap("Put in") }, DSBarAction(.lock, label: "Lock up") { notices.tap("Lock up") },
                DSBarAction(.users, label: "Split it") { notices.tap("Split it") }, DSBarAction(.chart, label: "Look back") { notices.tap("Look back") },
            ], accessibilityLabel: "Boat fund")
        }
    }

    private var margin: CGFloat { theme.component("screenScaffold").space("padX") }

    /// A card of which the page covers the lower part. In light a raised one would be as white as the page.
    private var behind: some View {
        let pad = theme.component("surface").space("pad")
        return DSSurface(level: theme.isDark ? .raised : .sunken, action: { notices.tap("Share the key") }) {
            HStack(spacing: theme.space.sm) { DSText("Share the key", role: .overline); DSIcon(.plusCircle, size: .small) }
                .frame(maxWidth: .infinity)
                .padding(.top, theme.space.xl - pad)
                .padding(.bottom, theme.space.xl * 2 - pad)
        }
        .padding(.top, theme.space.xs)
        .padding(.horizontal, margin + theme.space.xs)
    }

    /// The page itself as a panel with round corners. Bottom Sheet always covers a whole screen.
    private var rising: some View {
        ScreenColumn {
            VStack(spacing: theme.space.lg) {
                VStack(spacing: theme.space.sm) {
                    HStack(spacing: theme.space.xs) { DSAvatar("B", size: .tiny); DSText("Boat fund", role: .overline) }
                    DSText("312.50 EUR", role: .displayLarge).multilineTextAlignment(.center)
                }
                DSButton("Three savers", emphasis: .secondary, size: .compact, leadingIcon: .users, look: .own("wise.fine")) { notices.tap("Three savers") }
            }
            .frame(maxWidth: .infinity)
            ScreenGroup {
                DSCard(look: .own("wise.tip"), content: {
                    DSListItem(
                        "A sail from small change", subtitle: "Round up every coffee and keep the rest here.", lines: .three, leading: .avatar, look: .own("wise.offer"),
                        leadingContent: { Drawing(name: "wiseSail", ratio: 1).frame(width: theme.size.controlLg) }
                    )
                })
                DSText("Nothing is rounded up on Sundays, or while the boat is out. Stop whenever you like.", role: .micro, tone: .muted)
            }
            box("This month", gap: theme.space.xl, look: .quiet) {
                HStack(spacing: theme.space.lg) { disc(.clock); DSText("The boat is still ashore", role: .bodyStrong) }
            }
            box("Habits", gap: theme.space.lg) {
                VStack(spacing: 0) {
                    habit(.calendarClock, "Friday five", "Five euros come here at the end of every week.")
                    habit(.moon, "Winter rest", "No saving while the boat is out of the water.")
                    habit(.target, "New mast", "Tells you when half of it is paid.")
                }
            }
        }
        .padding(.top, theme.space.xl)
        .padding(.horizontal, margin)
        .background(theme.colors.bg, in: UnevenRoundedRectangle(topLeadingRadius: theme.shape.xl, topTrailingRadius: theme.shape.xl, style: .continuous))
        .padding(.top, -theme.space.xl)
    }

    private func box(_ title: String, gap: CGFloat, look: DSCardLook? = nil, @ViewBuilder content: () -> some View) -> some View {
        let content = content()
        return DSCard(look: look, content: {
            VStack(alignment: .leading, spacing: gap) {
                DSText(title, role: .overline, tone: .muted)
                content
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        })
    }

    private func disc(_ glyph: DSGlyph) -> DSAvatar { DSAvatar("", size: .small, content: .icon, glyph: glyph) }

    private func habit(_ glyph: DSGlyph, _ title: String, _ words: String) -> some View {
        DSListItem(title, subtitle: words, lines: .three, leading: .avatar, trailing: .chevron, look: .own("wise.habit"), action: { notices.tap(title) }, leadingContent: { disc(glyph) })
    }
}
