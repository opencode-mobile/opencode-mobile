import SwiftUI

/// How the composer's one row of attachment tiles is divided. Widths are in points.
nonisolated enum ComposerAttachmentTileRules {
    static let spacing: CGFloat = 8
    static let preferredTile: CGFloat = 64
    /// Narrow phones get smaller tiles rather than fewer.
    static let minColumns = 5

    static func columns(width: CGFloat) -> Int {
        max(minColumns, Int((width + spacing) / (preferredTile + spacing)))
    }

    /// Width of a tile that spans `span` of `columns`; the row always fills `width`.
    static func tileWidth(_ width: CGFloat, columns: Int, span: Int = 1) -> CGFloat {
        let column = (width - spacing * CGFloat(columns - 1)) / CGFloat(columns)
        return max(0, column * CGFloat(span) + spacing * CGFloat(span - 1))
    }

    /// A picture is one column; a file takes two, so its name can be read.
    static func span(_ variant: OpenCodeAttachmentVariant) -> Int {
        variant == .image ? 1 : 2
    }

    /// How many of the attachments with these `spans` show: all of them when they fit, else as
    /// many as fit beside the "Show all" tile, which takes the columns that are left.
    static func visibleCount(spans: [Int], columns: Int) -> Int {
        guard spans.reduce(0, +) > columns else { return spans.count }
        var used = 0
        return spans.prefix { span in
            used += span
            return used < columns
        }.count
    }
}

/// The prompt's attachments in one row of tiles, whatever their number: a few show in full, and
/// past that the last tile is "+N, Show all". Offered less height than a tile, the row gets
/// shorter, so the text field and Send always stay on screen.
struct OpenCodeComposerAttachmentTray: View {
    let attachments: [OpenCodeAttachmentPresentation]
    let onOpen: (String) -> Void
    let onShowAll: () -> Void
    let onRemove: (String) -> Void

    var body: some View {
        AttachmentTileRowLayout {
            GeometryReader { proxy in
                row(size: proxy.size)
            }
        }
        .accessibilityElement(children: .contain)
        .accessibilityIdentifier("sessionComposerAttachments")
    }

    private func row(size: CGSize) -> some View {
        let columns = ComposerAttachmentTileRules.columns(width: size.width)
        let spans = attachments.map { ComposerAttachmentTileRules.span($0.variant) }
        let visible = ComposerAttachmentTileRules.visibleCount(spans: spans, columns: columns)
        return HStack(spacing: ComposerAttachmentTileRules.spacing) {
            ForEach(attachments.prefix(visible)) { attachment in
                ComposerAttachmentTile(attachment: attachment, label: .name, onOpen: onOpen, onRemove: onRemove)
                    .frame(width: ComposerAttachmentTileRules.tileWidth(
                        size.width,
                        columns: columns,
                        span: ComposerAttachmentTileRules.span(attachment.variant)
                    ))
            }
            if visible < attachments.count {
                ComposerAttachmentOverflowTile(
                    next: attachments[visible],
                    hiddenCount: attachments.count - visible,
                    totalCount: attachments.count,
                    action: onShowAll
                )
                .frame(width: ComposerAttachmentTileRules.tileWidth(
                    size.width,
                    columns: columns,
                    span: columns - spans.prefix(visible).reduce(0, +)
                ))
            }
        }
        .frame(height: size.height)
    }
}

/// As tall as one tile at the offered width, or shorter when offered less.
private struct AttachmentTileRowLayout: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        let width = proposal.replacingUnspecifiedDimensions(by: CGSize(width: 340, height: 0)).width
        let tile = ComposerAttachmentTileRules.tileWidth(
            width,
            columns: ComposerAttachmentTileRules.columns(width: width)
        )
        // No minimum: the text field and the action rows come first when there is little room.
        return CGSize(width: width, height: min(tile, max(0, proposal.height ?? tile)))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(at: bounds.origin, anchor: .topLeading, proposal: ProposedViewSize(bounds.size))
    }
}
