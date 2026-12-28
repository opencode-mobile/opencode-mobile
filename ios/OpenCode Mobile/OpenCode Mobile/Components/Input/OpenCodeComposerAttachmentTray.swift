import SwiftUI

/// How much of the prompt's attachment list shows before it scrolls.
nonisolated enum ComposerAttachmentTrayRules {
    /// The half row shows that the list goes on.
    static let maxVisibleRows: CGFloat = 2.5

    /// Height of the list for `count` equal rows that are `contentHeight` tall together, with
    /// `spacing` between them. Taken from the measured rows, so it follows the text size.
    static func visibleHeight(contentHeight: CGFloat, count: Int, spacing: CGFloat) -> CGFloat {
        guard CGFloat(count) > maxVisibleRows else { return contentHeight }
        let rowHeight = (contentHeight - spacing * CGFloat(count - 1)) / CGFloat(count)
        return min(contentHeight, rowHeight * maxVisibleRows + spacing * maxVisibleRows.rounded(.down))
    }
}

/// The prompt's attachments: a list that scrolls past `ComposerAttachmentTrayRules.maxVisibleRows`
/// rows, and shrinks further when offered less, so the text field and Send always stay on screen.
struct OpenCodeComposerAttachmentTray: View {
    let attachments: [OpenCodeAttachmentPresentation]
    let onRemove: (String) -> Void

    private static let rowSpacing: CGFloat = 8

    var body: some View {
        AttachmentTrayLayout(count: attachments.count, spacing: Self.rowSpacing) {
            ScrollViewReader { proxy in
                ScrollView(.vertical) {
                    VStack(spacing: Self.rowSpacing) {
                        ForEach(attachments) { attachment in
                            OpenCodeAttachmentChip(attachment: attachment, onRemove: onRemove)
                        }
                    }
                }
                .scrollBounceBehavior(.basedOnSize)
                // Looking through the files keeps the keyboard up.
                .scrollDismissesKeyboard(.never)
                .onChange(of: attachments.count) { previous, count in
                    guard count > previous, let added = attachments.last else { return }
                    withAnimation { proxy.scrollTo(added.id, anchor: .bottom) }
                }
            }
        }
        .accessibilityIdentifier("sessionComposerAttachments")
    }
}

private struct AttachmentTrayLayout: Layout {
    let count: Int
    let spacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard let list = subviews.first else { return .zero }
        let content = list.sizeThatFits(ProposedViewSize(width: proposal.width, height: nil))
        let visible = ComposerAttachmentTrayRules.visibleHeight(
            contentHeight: content.height,
            count: count,
            spacing: spacing
        )
        // No minimum: the text field and the action rows come first when there is little room.
        return CGSize(width: proposal.width ?? content.width, height: min(visible, max(0, proposal.height ?? visible)))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(at: bounds.origin, anchor: .topLeading, proposal: ProposedViewSize(bounds.size))
    }
}
