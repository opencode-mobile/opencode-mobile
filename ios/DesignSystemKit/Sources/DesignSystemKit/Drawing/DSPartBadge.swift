import SwiftUI

/// What may stand on the corner of a part, over it: a Badge, or on a Media Tile a Tag.
public protocol DSPartBadge: View {
    /// What VoiceOver says after the part, such as "3 new". A badge without it is skipped.
    var spokenBadge: String? { get }
}

extension DSBadge: DSPartBadge {
    public var spokenBadge: String? { label }
}

extension DSTag: DSPartBadge {
    public var spokenBadge: String? { label }
}

/// The corner at the end side that a badge stands on.
public enum DSBadgePlace: String, CaseIterable, Sendable { case top, bottom }

/// How large one line of text is with the user's text size.
@propertyWrapper
struct DSTextScale: DynamicProperty {
    @DSScaledMetric(relativeTo: .body) private var body: CGFloat = 1
    @DSScaledMetric(relativeTo: .caption) private var caption: CGFloat = 1
    @DSScaledMetric(relativeTo: .title2) private var title: CGFloat = 1
    @DSScaledMetric(relativeTo: .largeTitle) private var large: CGFloat = 1
    @Environment(\.dsTextFit) private var fit

    var wrappedValue: (DSTextStyle) -> CGFloat {
        let scales = [Font.TextStyle.body: body, .caption: caption, .title2: title, .largeTitle: large], fit = fit
        return { $0.lineHeight * (scales[$0.reference] ?? 1) * fit }
    }
}

/// Where the middle of a badge goes on the frame of its part.
struct DSBadgeSpot: Equatable {
    enum Kind: Equatable {
        /// On the outline at 45 degrees, for a shape with this radius.
        case edge(radius: CGFloat)
        /// On the corner of the glyph in the middle, which is this large.
        case glyph(CGFloat)
        /// Wholly inside, this far from both edges.
        case inside(CGFloat)
    }

    let kind: Kind
    var place = DSBadgePlace.top
    /// At the start side in place of the end.
    var isAtStart = false
    /// How far past the end side, and past the top and the bottom, a badge on a glyph may come.
    var reach = CGSize.dsUnlimited

    /// The middle of a badge of that size, from the start and the top.
    func middle(of badge: CGSize, on part: CGSize) -> CGPoint {
        let x, top: CGFloat
        switch kind {
        case let .edge(radius):
            let inset = min(radius, part.width / 2, part.height / 2) * (1 - 0.5.squareRoot())
            (x, top) = (part.width - inset, inset)
        case let .glyph(side):
            x = min((part.width + side) / 2, part.width + reach.width - badge.width / 2)
            top = max((part.height - side) / 2, badge.height / 2 - reach.height)
        case let .inside(gap):
            (x, top) = (part.width - gap - badge.width / 2, gap + badge.height / 2)
        }
        return CGPoint(x: isAtStart ? part.width - x : x, y: place == .top ? top : part.height - top)
    }
}

/// A badge with its place on a part.
struct DSCornerMark {
    let badge: any DSPartBadge
    let spot: DSBadgeSpot
}

extension View {
    func dsBadge(_ mark: DSCornerMark?) -> some View { dsBadge(mark?.badge, mark?.spot ?? DSBadgeSpot(kind: .inside(0))) }

    /// Draws a badge over a corner of this view, which keeps its size. The part itself says what the badge means.
    @ViewBuilder func dsBadge(_ badge: (any DSPartBadge)?, _ spot: DSBadgeSpot) -> some View {
        if let badge { overlay { DSPlacedBadge(badge: AnyView(badge), isTag: badge is DSTag, spot: spot) } } else { self }
    }
}

private struct DSPlacedBadge: View {
    let badge: AnyView
    let isTag: Bool
    let spot: DSBadgeSpot
    @Environment(\.dsTheme) private var theme

    var body: some View {
        GeometryReader { part in
            DSBadgeLayout(spot: spot) { badge.fixedSize() }
                .environment(\.dsLargestText, Self.largestText(on: part.size.height, theme.component(isTag ? "tag" : "badge").text("text"), pad: theme.space.xxs))
        }
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    /// It grows with the text while it is no taller than half of its part, and is never smaller than at the usual text size.
    static func largestText(on height: CGFloat, _ text: DSTextStyle, pad: CGFloat) -> CGFloat {
        text.size * max(1, (height / 2 - pad * 2) / text.lineHeight)
    }
}

private struct DSBadgeLayout: Layout {
    let spot: DSBadgeSpot

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for badge in subviews {
            let middle = spot.middle(of: badge.sizeThatFits(.unspecified), on: bounds.size)
            badge.place(at: CGPoint(x: bounds.minX + middle.x, y: bounds.minY + middle.y), anchor: .center, proposal: .unspecified)
        }
    }
}
