import DesignSystemKit
import SwiftUI

/// Something centred that takes a share of the content width.
struct ScreenInset<Content: View>: View {
    let share: CGFloat
    @ViewBuilder let content: Content

    var body: some View {
        ShareLayout(share: share) { content }
    }
}

private struct ShareLayout: Layout {
    let share: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions().width
        return CGSize(width: width, height: subviews[0].sizeThatFits(ProposedViewSize(width: width * share, height: nil)).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(
            at: CGPoint(x: bounds.midX, y: bounds.minY),
            anchor: .top,
            proposal: ProposedViewSize(width: bounds.width * share, height: bounds.height)
        )
    }
}

/// Any parts in one line that scrolls to the screen's edges as a whole.
struct ScreenLine<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScrollView(.horizontal, showsIndicators: false) {
            HStack(spacing: theme.space.sm) { content }.dsScreenInset()
        }
        .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
        .scrollClipDisabled()
        .dsScreenBleed()
    }
}

/// Parts of a page that each start with a header.
struct ScreenBlocks<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View { VStack(alignment: .leading, spacing: theme.space.xl) { content } }
}

/// One line with something at each end.
struct ScreenSplit<Start: View, End: View>: View {
    @ViewBuilder let start: Start
    @ViewBuilder let end: End
    @Environment(\.dsTheme) private var theme

    var body: some View {
        HStack(spacing: 0) {
            start
            Spacer(minLength: theme.space.md)
            end
        }
    }
}
