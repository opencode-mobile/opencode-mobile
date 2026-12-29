import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension DrawnScreen {
    /// The screens after pictures of the app that `bolt` is modelled on.
    static let bolt: [DrawnScreen] = [
        DrawnScreen("refBoltHome", "Made for Bolt, light. News, four ways to travel, a place to type a pier, and the last places.") { TravelScreen() },
        DrawnScreen("refBoltActivity", "Made for Bolt, light. The last trip in a card with its map, and the earlier ones in rows with a picture and a price.") {
            TripsScreen()
        },
        DrawnScreen("refBoltAccount", "Made for Bolt, light. A name with a rating, rows with a line between them, and a second block of rows after a band.") {
            TravellerScreen()
        },
        DrawnScreen("refBoltRoute", "Made for Bolt, light. Two fields for the ends of a trip, the second one in use, and places with how far they are.") {
            CrossingScreen()
        },
    ]
}

// MARK: Parts

/// The bar at the bottom of the main pages.
private struct TravelTabs: View {
    let place: String
    let notices: ScreenNotices

    var body: some View {
        DSTabBar([
            DSTabBarItem(id: "Start", glyph: .home, label: "Start"), DSTabBarItem(id: "Trips", glyph: .receipt, label: "Trips"),
            DSTabBarItem(id: "Me", glyph: .user, label: "Me"),
        ], selection: notices.staying(on: place))
    }
}

/// Streets, a park and a route, drawn in the colours of the style. The library has no map.
private struct Streets: View {
    let label: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Canvas { context, size in
            let colors = theme.colors
            // As wide as the place, from its top edge.
            context.scaleBy(x: size.width / 400, y: size.width / 400)
            context.fill(Self.line((205, 100), (267, 104), (263, 140), (203, 142)), with: .color(colors.accentSoft))
            for (start, end) in Self.streets { context.stroke(Self.line(start, end), with: .color(colors.bg), lineWidth: 6) }
            context.stroke(Self.line((119, 146), (116, 85), (270, 94)), with: .color(colors.text), style: StrokeStyle(lineWidth: 3, lineJoin: .round))
            let start = Path(ellipseIn: CGRect(x: 114, y: 141, width: 10, height: 10)), end = Path(roundedRect: CGRect(x: 265, y: 89, width: 10, height: 10), cornerRadius: 2)
            context.fill(start, with: .color(colors.accent))
            context.fill(end, with: .color(colors.text))
            for mark in [start, end] { context.stroke(mark, with: .color(colors.bg), lineWidth: 2) }
        }
        .background(theme.colors.surfaceSunken)
        .aspectRatio(5 / 2, contentMode: .fit)
        .accessibilityLabel(label)
        .accessibilityAddTraits(.isImage)
    }

    private typealias Spot = (x: CGFloat, y: CGFloat)
    private static let streets: [(Spot, Spot)] = [
        ((-10, 78), (410, 102)), ((112, -10), (128, 320)), ((200, -10), (190, 320)), ((276, -10), (256, 320)), ((-10, 150), (410, 136)), ((-10, 30), (410, 6)),
    ]

    private static func line(_ spots: Spot...) -> Path { Path { $0.addLines(spots.map { CGPoint(x: $0.x, y: $0.y) }) } }
}

// MARK: Home

/// Follows the home page of the Bolt app.
private struct TravelScreen: View {
    private static let news: [(DSGlyph, String, String)] = [
        (.bell, "The north quay is open again", "Boats leave from both sides"), (.gift, "A lantern for every tenth trip", "Fetch it at any pier"),
    ]
    private static let ways = [
        ("Cars", "With a driver", "carNear"), ("Boats", "Row it yourself", "rowboatNear"), ("Sledges", "In the snow", "sledgeNear"),
        ("Balloons", "On calm mornings", "balloonNear"),
    ]

    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                ScreenCarousel("News", width: .units(347), count: Self.news.count) { index in
                    let (glyph, title, words) = Self.news[index]
                    DSInlineNotice(title: title, body: words, glyph: glyph, action: .dismiss, dismissLabel: "Dismiss", onDismiss: { notices.tap("Dismiss") })
                }
                DSText("Out before the rain?", role: .title)
                DSGrid(columns: .two) { ForEach(Self.ways, id: \.0) { way($0.0, $0.1, $0.2) } }
                DSSurface(level: .sunken, corner: .sm, look: .own("bolt.field")) {
                    DSSplitRow {
                        DSButton("Which pier?", emphasis: .tertiary, size: .medium, leadingIcon: .search, look: .own("bolt.search")) { notices.tap("Which pier?") }
                    } end: {
                        DSButton("At dusk", emphasis: .secondary, size: .compact, leadingIcon: .calendarClock, look: .own("bolt.later")) { notices.tap("At dusk") }
                    }
                }
                DSListGroup {
                    place("Lantern Museum", "4 Cooper Lane", .bookmark)
                    place("Harbour bandstand", "Pier 9, east side", .music)
                    place("Aunt Vera", "Mill Hill 27", .gift)
                }
            }
        } bottomBar: {
            TravelTabs(place: "Start", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func way(_ title: String, _ words: String, _ picture: String) -> some View {
        // The look has the least padding of the style, and the tile stands `sm` from the edge.
        DSSurface(level: .sunken, corner: .sm, look: .own("bolt.field")) {
            DSMediaTile(
                .drawing(picture), title: title, caption: words, shape: .wide, align: .center, badge: title == "Balloons" ? DSTag("New", tone: .accent) : nil,
                badgePlace: .topStart
            ) { notices.tap(title) }
                .padding(theme.space.sm - theme.space.xs)
                .frame(maxHeight: .infinity, alignment: .top)
        }
    }

    private func place(_ title: String, _ address: String, _ glyph: DSGlyph) -> some View {
        DSListItem(title, subtitle: address, lines: .two, leading: .icon, look: .disc, action: { notices.tap(title) }, leadingContent: { DSIcon(glyph) })
    }
}

// MARK: Trips

/// Follows the list of past trips in the Bolt app.
private struct TripsScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(look: .roomy) {
            ScreenColumn {
                DSCard(media: .top, look: .tight, mediaContent: { Streets(label: "Map of the trip from Mill Hill to the museum") }, content: { last })
                DSListGroup(look: .ruled) {
                    trip("rowboatRoomy", "Rowing boat, 25 min", "Sunday, 16:40", "€ 4.20")
                    trip("sledgeRoomy", "Sledge, two hills", "Saturday, 11:05", "€ 3.00")
                    trip("carGreyRoomy", "Heron, 18 min", "3 November, 20:30", "€ 9.10")
                    trip("vanPaleRoomy", "Goose, 31 min", "28 October, 8:00", "€ 14.75")
                }
            }
        } topBar: {
            DSTopBar("Trips", size: .large, actions: [DSBarAction(.sliders, label: "Choose what to show") { notices.tap("Choose what to show") }])
        } bottomBar: {
            TravelTabs(place: "Trips", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    /// The last trip: its button stands under the words, beside the picture.
    private var last: some View {
        HStack(alignment: .top, spacing: theme.space.md) {
            DSImage(.drawing("rowboatRoomy"), fit: .contain).frame(width: 64).accessibilityHidden(true)
            DSSplitRow(align: .top) {
                VStack(alignment: .leading, spacing: theme.space.md) {
                    VStack(alignment: .leading, spacing: theme.space.xxs) {
                        DSText("Rowing boat, 40 min")
                        DSText("This morning, 9:15", role: .caption, tone: .muted)
                    }
                    DSButton("Row again", emphasis: .secondary, size: .compact, look: .own("bolt.small")) { notices.tap("Row again") }
                }
            } end: {
                DSText("€ 6.50", tone: .muted)
            }
        }
    }

    private func trip(_ picture: String, _ title: String, _ time: String, _ price: String) -> some View {
        DSListItem(title, subtitle: time, lines: .two, leading: .avatar, trailing: .badge, leadingSize: .large, look: .own("bolt.past"), leadingContent: {
            DSImage(.drawing(picture), fit: .contain).accessibilityHidden(true)
        }, trailingContent: { DSText(price, tone: .muted) })
    }
}

// MARK: Me

/// Follows the page about the person in the Bolt app.
private struct TravellerScreen: View {
    @State private var notices = ScreenNotices()
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(look: .roomy) {
            ScreenColumn {
                DSSplitRow {
                    VStack(alignment: .leading, spacing: theme.space.xs) {
                        DSText("Odile Marsh", role: .heading)
                        HStack(spacing: theme.space.xs) {
                            DSIcon(.star, size: .small, tone: .accent, fill: .solid)
                            DSText("4.8 of 5", role: .label)
                            DSIcon(.info, size: .small, tone: .muted)
                        }
                    }
                } end: {
                    DSAvatar("", size: .large, content: .icon, glyph: .camera, accessibilityLabel: "Show your face")
                }
                DSListGroup(look: .ruled) {
                    more("Crew and guests", .user)
                    more("The blue card", .card)
                    more("Logbook", .note)
                    more("Life jackets", .shield)
                    more("Moorings", .pin)
                    more("Oars and lamps", .settings)
                }
                DSEdgeToEdge { Band() }
                DSListGroup(look: .ruled) {
                    offer("Friends of the harbour", "Quieter boats, softer seats", .heart)
                    offer("Found on board", "One glove and an umbrella", .bag, count: 2)
                    offer("Lantern night", "First Friday, bring a jar", .ticket)
                }
            }
        } topBar: {
            DSTopBar("Me", size: .large)
        } bottomBar: {
            TravelTabs(place: "Me", notices: notices)
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private func more(_ title: String, _ glyph: DSGlyph) -> some View {
        DSListItem(title, leading: .icon, trailing: .chevron, look: .plain, action: { notices.tap(title) }, leadingContent: { DSIcon(glyph) })
    }

    @ViewBuilder private func offer(_ title: String, _ words: String, _ glyph: DSGlyph, count: Int? = nil) -> some View {
        if let count {
            DSListItem(title, subtitle: words, lines: .two, leading: .icon, trailing: .badge, look: .own("bolt.place"), action: { notices.tap(title) }, leadingContent: { DSIcon(glyph) }, trailingContent: {
                DSBadge(kind: .count, tone: .accent, count: count)
                DSIcon(.chevronRight, size: .large, tone: .faint)
            })
        } else {
            DSListItem(title, subtitle: words, lines: .two, leading: .icon, trailing: .chevron, look: .own("bolt.place"), action: { notices.tap(title) }, leadingContent: { DSIcon(glyph) })
        }
    }
}

/// The band between two parts, with the round corners of the part before it and of the part after it.
private struct Band: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let radius = theme.shape.lg, color = theme.colors.surfaceSunken
        color.frame(height: theme.space.sm)
            .overlay(alignment: .top) { Corners(radius: radius, isUpper: true).fill(color, style: FillStyle(eoFill: true)).frame(height: radius).clipped().offset(y: -radius) }
            .overlay(alignment: .bottom) { Corners(radius: radius, isUpper: false).fill(color, style: FillStyle(eoFill: true)).frame(height: radius).clipped().offset(y: radius) }
            .accessibilityHidden(true)
    }

    /// What a round corner leaves of its square, at both ends of a line.
    private nonisolated struct Corners: Shape {
        let radius: CGFloat
        let isUpper: Bool

        func path(in rect: CGRect) -> Path {
            // The part reaches out of the frame, which cuts it.
            let part = CGRect(x: rect.minX, y: isUpper ? rect.minY - radius : rect.minY, width: rect.width, height: rect.height + radius)
            var path = Path(rect)
            path.addPath(Path(roundedRect: part, cornerRadius: radius))
            return path
        }
    }
}

// MARK: Where to

/// Follows the route entry of the Bolt app.
private struct CrossingScreen: View {
    @State private var first = "Mill Hill 27"
    @State private var last = ""
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSScreenScaffold(look: .roomy) {
            ScreenGroup {
                ends
                DSListGroup(look: .ruled) {
                    place("Lantern Museum", "4 Cooper Lane", "1.2 km", .bookmark)
                    place("Harbour bandstand", "Pier 9, east side", "3.5 km", .music)
                    place("Aunt Vera", "Mill Hill 31", "80 m", .gift)
                    place("Upper lock", "By the towpath", "5.1 km", .pin)
                    place("Balloon field", "Behind the orchard", "11 km", .plane)
                    place("Choir hall", "Tanner Street 6", "2.7 km", .music)
                    place("Night ferry", "Gate C, after ten", "8.4 km", .pin)
                }
            }
        } topBar: {
            DSTopBar("Crossing", leading: .close, leadingLabel: "Close", leadingAction: DSTopBarLeadingAction(look: .own("bolt.bare")), onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
    }

    private var ends: some View {
        HStack(spacing: theme.space.md) {
            DSFieldGroup(fields: [
                DSGroupField { DSTextInput(text: $first, accessibilityLabel: "First pier") },
                DSGroupField {
                    DSTextInput(text: $last, placeholder: "Then?", accessibilityLabel: "Last pier") {
                        DSIconButton(.map, accessibilityLabel: "Point at it on the map", size: .compact) { notices.tap("Point at it on the map") }
                    }
                    // The screen starts with this one in use, without a keyboard over the places.
                    .dsPreviewState(last.isEmpty ? .focused : nil)
                },
            ], rail: .marks, accessibilityLabel: "The trip")
            VStack(spacing: 0) {
                beside(.plus, "Add a stop") { notices.tap("Add a stop") }
                beside(.swap, "Turn the trip around") { (first, last) = (last, first) }
            }
            .padding(.trailing, -theme.space.md)
        }
        .fixedSize(horizontal: false, vertical: true)
        .padding(.top, -theme.space.md)
    }

    /// Level with its row.
    private func beside(_ glyph: DSGlyph, _ label: String, action: @escaping () -> Void) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: .tertiary, action: action).frame(maxHeight: .infinity)
    }

    private func place(_ title: String, _ address: String, _ far: String, _ glyph: DSGlyph) -> some View {
        DSListItem(title, subtitle: address, lines: .two, leading: .icon, trailing: .value, look: .own("bolt.place"), action: { notices.tap(title) }, leadingContent: {
            DSIcon(glyph)
        }, trailingContent: { DSRowValue(far) })
    }
}
