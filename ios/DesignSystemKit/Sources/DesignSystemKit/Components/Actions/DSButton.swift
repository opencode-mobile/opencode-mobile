import SwiftUI

/// Starts an action.
public struct DSButton: View {
    public enum Emphasis: String, CaseIterable, Sendable { case primary, secondary, tertiary, danger }
    public enum Size: String, CaseIterable, Sendable { case regular, compact }
    public enum Width: String, CaseIterable, Sendable { case hug, fill }

    private let label: String
    private let emphasis: Emphasis
    private let size: Size
    private let width: Width
    private let leadingIcon: DSGlyph?
    private let trailingIcon: DSGlyph?
    private let look: DSButtonLook?
    private let isLoading: Bool
    private let action: () -> Void
    /// Set by a Button Group: the corners that meet a neighbour, and whether to take the row's height.
    var squareEdges: Edge.Set = []
    var fillsHeight = false
    /// On a message with a colour of its own, where `soft` would clash: `tonal` takes its place.
    var isOnMessage = false
    @Environment(\.dsBarGlyph) private var barGlyph
    @Environment(\.dsBarButtonHeight) private var barHeight
    @Environment(\.dsTheme) private var theme

    public init(
        _ label: String,
        emphasis: Emphasis = .primary,
        size: Size = .regular,
        width: Width = .hug,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        look: DSButtonLook? = nil,
        isLoading: Bool = false,
        action: @escaping () -> Void
    ) {
        self.label = label
        self.emphasis = emphasis
        self.size = size
        self.width = width
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.look = look
        self.isLoading = isLoading
        self.action = action
    }

    public var body: some View {
        let style = theme.component("button", look: look)
        let iconSize: DSIcon.Size = size == .regular ? .medium : .small
        Button { if !isLoading { action() } } label: {
            let height = size == .compact ? barHeight ?? style.size("heightCompact") : style.size("height")
            let words = HStack(spacing: theme.space.sm) {
                if let leadingIcon { icon(leadingIcon, iconSize) }
                DSWholeWords {
                    Text(label).dsTextStyle(style.text("text")).multilineTextAlignment(.center)
                    ForEach(Array(label.split(whereSeparator: \.isWhitespace).enumerated()), id: \.offset) {
                        Text($1).dsTextStyle(style.text("text")).hidden().accessibilityHidden(true)
                    }
                }
                // First in line for room: otherwise the row offers the words only half of it, and they break.
                if let trailingIcon { icon(trailingIcon, iconSize).layoutPriority(1) }
            }
            .opacity(isLoading ? 0 : 1)
            .overlay { if isLoading { DSSpinner(size: size == .regular ? .medium : .small) } }
            .padding(.horizontal, style.space("padX"))
            .padding(.vertical, theme.space.xs)
            .frame(maxWidth: width == .fill ? .infinity : nil, minHeight: height, maxHeight: fillsHeight ? .infinity : nil)
            if let barGlyph, let glyph = leadingIcon ?? trailingIcon {
                DSDroppedLabel {
                    words
                    DSIcon(glyph, size: barGlyph).opacity(isLoading ? 0 : 1)
                        .overlay { if isLoading { DSSpinner(size: .small) } }
                        .dsIconFrame(height)
                }
                .clipped()
            } else {
                words
            }
        }
        .buttonStyle(.dsPressable(box(style)))
        .dsLoading(isLoading)
        .accessibilityLabel(label)
        .layoutValue(key: DSHasLabel.self, value: true)
        .layoutValue(key: DSLabelDrop.self, value: leadingIcon ?? trailingIcon == nil ? nil : emphasis == .primary ? .last : .first)
    }

    /// The glyph beside the label. On glass it stays red where the words of a destructive button without a fill are `text`.
    @ViewBuilder private func icon(_ glyph: DSGlyph, _ size: DSIcon.Size) -> some View {
        if emphasis == .danger, theme.isOnGlass, theme.component("button", look: look).fill("dangerFill") == .outline {
            DSIcon(glyph, size: size).environment(\.dsContentColor, theme.content(.dangerText, .glyphBesideItsWord))
        } else {
            DSIcon(glyph, size: size)
        }
    }

    private func secondaryFill(_ style: DSComponentStyle) -> DSFill {
        let fill = style.fill("secondaryFill")
        return isOnMessage && fill == .soft ? .tonal : fill
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let stroke = style.stroke("stroke")
        let fill = switch emphasis {
        case .primary: theme.fill(style.fill("primaryFill"), tone: style.tone("primaryColor"), stroke: stroke)
        case .secondary: theme.fill(secondaryFill(style), stroke: stroke)
        case .tertiary: theme.fill(style.fill("tertiaryFill"))
        case .danger: theme.fill(style.fill("dangerFill"), tone: .danger, stroke: stroke)
        }
        var box = DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"))
        box.squareEdges = squareEdges
        return box
    }
}

/// Which Buttons of a Top Bar give up their label for the others: the primary one last.
enum DSLabelDropOrder: Int { case first, last }

struct DSLabelDrop: LayoutValueKey {
    static let defaultValue: DSLabelDropOrder? = nil
}

/// Tells a row that this is a Button with a label, which other content makes room for.
struct DSHasLabel: LayoutValueKey {
    static let defaultValue = false
}

/// A text, then each of its words. Its least width is that of the longest word, so a container that asks for it with
/// a width of zero can keep the words whole.
private struct DSWholeWords: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard proposal.width == 0 else { return subviews[0].sizeThatFits(proposal) }
        let width = subviews.dropFirst().map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return subviews[0].sizeThatFits(ProposedViewSize(width: width, height: proposal.height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
        for word in subviews.dropFirst() { word.place(at: bounds.origin, proposal: .unspecified) }
    }
}

/// A Button's words, and the glyph that stands for them when it is offered less room than they need.
private struct DSDroppedLabel: Layout {
    /// Where the one that does not show goes. It is clipped there.
    private static let away: CGFloat = 10000

    private func showsWords(_ words: LayoutSubview, in width: CGFloat?) -> Bool {
        width.map { $0 >= words.sizeThatFits(.unspecified).width - 0.5 } ?? true
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        showsWords(subviews[0], in: proposal.width) ? subviews[0].sizeThatFits(proposal) : subviews[1].sizeThatFits(.unspecified)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let shown = showsWords(subviews[0], in: bounds.width) ? 0 : 1
        for index in subviews.indices {
            let x = bounds.midX + (index == shown ? 0 : Self.away)
            let room = index == 0 && shown == 0 ? ProposedViewSize(bounds.size) : .unspecified
            subviews[index].place(at: CGPoint(x: x, y: bounds.midY), anchor: .center, proposal: room)
        }
    }
}
