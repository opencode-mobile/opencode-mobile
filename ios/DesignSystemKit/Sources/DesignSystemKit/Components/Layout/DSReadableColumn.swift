import SwiftUI

public enum DSReadableColumnWidth: String, CaseIterable, Sendable { case narrow, regular, wide }

/// Keeps content at a readable width, centred on wide screens. The width is in characters of body text,
/// so it follows the text size.
public struct DSReadableColumn<Content: View>: View {
    public typealias Width = DSReadableColumnWidth

    private let width: Width
    private let maxWidth: CGFloat?
    private let content: Content
    @Environment(\.dsTheme) private var theme

    /// As CSS `ch`: the width of a zero. Ten of them, since a measured width is rounded.
    private static var ruler: String { "0000000000" }

    /// `maxWidth`, in units, takes the place of `width`, for an app that has one width for all its pages.
    public init(width: Width = .regular, maxWidth: CGFloat? = nil, @ViewBuilder content: () -> Content) {
        self.width = width
        self.maxWidth = maxWidth
        self.content = content()
    }

    public var body: some View {
        if let maxWidth {
            // A stack would round where the page starts, which a style that draws as the system does not.
            Group { if theme.drawsAsSystem { content } else { VStack(alignment: .leading, spacing: 0) { content } } }
                .frame(maxWidth: maxWidth, alignment: .leading)
                .frame(maxWidth: .infinity)
        } else {
            DSReadableLayout(tens: tens) {
                Text(verbatim: Self.ruler).dsTextStyle(theme.type.body).lineLimit(1).hidden().accessibilityHidden(true)
                VStack(alignment: .leading, spacing: 0) { content }.frame(maxWidth: .infinity, alignment: .leading)
            }
        }
    }

    private var tens: CGFloat {
        switch width {
        case .narrow: 4.5
        case .regular: 6.5
        case .wide: 9
        }
    }
}

/// The first subview is the ruler, the second the content.
private struct DSReadableLayout: Layout {
    let tens: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        if proposal.asksForLeast { return subviews[1].sizeThatFits(proposal) }
        let column = column(proposal.width, subviews)
        let content = subviews[1].sizeThatFits(ProposedViewSize(width: column, height: proposal.height))
        let room = proposal.width.flatMap { $0.isFinite ? $0 : nil }
        return CGSize(width: room ?? column, height: content.height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        // Not the height of the bounds: text that is given a height no larger than it needs may cut a line.
        let size = ProposedViewSize(width: column(bounds.width, subviews), height: proposal.height)
        subviews[0].place(at: bounds.origin, proposal: .unspecified)
        subviews[1].place(at: CGPoint(x: bounds.midX, y: bounds.minY), anchor: .top, proposal: size)
    }

    private func column(_ width: CGFloat?, _ subviews: Subviews) -> CGFloat {
        min(width ?? .infinity, subviews[0].sizeThatFits(.unspecified).width * tens)
    }
}
