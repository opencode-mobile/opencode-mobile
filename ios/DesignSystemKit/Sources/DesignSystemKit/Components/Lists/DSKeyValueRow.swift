import SwiftUI

/// A label and its value. Inside a List Group it has the padding of a List Item.
public struct DSKeyValueRow: View {
    public enum Layout: String, CaseIterable, Sendable { case inline, stacked }

    private let key: String
    private let value: String
    private let layout: Layout
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize

    public init(_ key: String, value: String, layout: Layout = .inline) {
        self.key = key
        self.value = value
        self.layout = layout
    }

    public var body: some View {
        let style = theme.component("keyValueRow")
        let item = theme.component("listItem")
        let isGroupRow = groupCorner != nil
        let insets = DSRowInsets(theme, hasEdges: groupHasEdges)
        content(style)
            .padding(.horizontal, isGroupRow ? insets.content - insets.outset : 0)
            .padding(.vertical, isGroupRow ? item.space("padY") : 0)
            .dsDimsWhenDisabled()
            .accessibilityElement(children: .ignore)
            .accessibilityAddTraits(.isStaticText)
            .accessibilityLabel(key)
            .accessibilityValue(value)
    }

    @ViewBuilder private func content(_ style: DSComponentStyle) -> some View {
        let keyLabel = DSWords(key, style.text("keyText")).foregroundStyle(style.color("keyColor"))
        let valueLabel = DSWords(value, style.text("valueText"))
        // Side by side, the accessibility text sizes would leave a few letters per line.
        let stacked = VStack(alignment: .leading, spacing: theme.space.xxs) {
            keyLabel
            valueLabel
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        if layout == .stacked || dynamicTypeSize.isAccessibilitySize {
            stacked
        } else {
            let words = Group {
                DSLongestWord(key, style.text("keyText"))
                DSLongestWord(value, style.text("valueText"))
            }
            DSKeyValueSize(gap: theme.space.lg) {
                ViewThatFits(in: .horizontal) {
                    DSKeyBesideValue(gap: theme.space.lg) {
                        keyLabel.multilineTextAlignment(.leading)
                        valueLabel.multilineTextAlignment(.trailing)
                        words
                    }
                    // Before a word breaks or a number gets smaller.
                    stacked
                }
                Group {
                    keyLabel
                    valueLabel
                }
                .hidden().accessibilityHidden(true)
                words
            }
        }
    }
}

/// How a row is shared between its key and its value.
enum DSKeyValueShare {
    /// The most the key may take: half of the row, or its longest word when that is wider, and never the room of the value's longest
    /// word. Nil when the two words do not fit beside each other.
    static func key(row: CGFloat, gap: CGFloat, keyWord: CGFloat, valueWord: CGFloat) -> CGFloat? {
        guard keyWord + gap + valueWord <= row else { return nil }
        return min(max(row / 2, keyWord), row - gap - valueWord)
    }
}

/// The key, the value at the end of the same line, and the longest word of each. Without a width it needs just those two words, which is
/// what `ViewThatFits` asks.
private struct DSKeyBesideValue: Layout {
    let gap: CGFloat

    private func sizes(_ row: CGFloat, _ subviews: Subviews) -> (key: LayoutSubview, value: LayoutSubview, keyRoom: ProposedViewSize, valueRoom: ProposedViewSize) {
        let words = subviews.suffix(2).map { $0.sizeThatFits(.unspecified).width }
        let most = DSKeyValueShare.key(row: row, gap: gap, keyWord: words[0], valueWord: words[1]) ?? max(0, row - gap) / 2
        let keyRoom = ProposedViewSize(width: most, height: nil), key = subviews[0].sizeThatFits(keyRoom).width
        return (subviews[0], subviews[1], keyRoom, ProposedViewSize(width: max(0, row - gap - key), height: nil))
    }

    /// From the top to the shared first baseline, and the height.
    private func lines(_ row: CGFloat, _ subviews: Subviews) -> (baseline: CGFloat, height: CGFloat) {
        let it = sizes(row, subviews), key = it.key.dimensions(in: it.keyRoom), value = it.value.dimensions(in: it.valueRoom)
        let baseline = max(key[.firstTextBaseline], value[.firstTextBaseline])
        return (baseline, baseline + max(key.height - key[.firstTextBaseline], value.height - value[.firstTextBaseline]))
    }

    private func row(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGFloat {
        proposal.width ?? subviews.suffix(2).map { $0.sizeThatFits(.unspecified).width }.reduce(gap, +)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let row = row(proposal, subviews)
        return CGSize(width: row, height: lines(row, subviews).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let it = sizes(bounds.width, subviews), baseline = lines(bounds.width, subviews).baseline
        let key = it.key.dimensions(in: it.keyRoom), value = it.value.dimensions(in: it.valueRoom)
        it.key.place(at: CGPoint(x: bounds.minX, y: bounds.minY + baseline - key[.firstTextBaseline]), proposal: it.keyRoom)
        it.value.place(at: CGPoint(x: bounds.maxX - value.width, y: bounds.minY + baseline - value[.firstTextBaseline]), proposal: it.valueRoom)
        for word in subviews.suffix(2) { word.place(at: bounds.origin, proposal: .unspecified) }
    }

    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGFloat? {
        guide == .firstTextBaseline ? bounds.minY + lines(bounds.width, subviews).baseline : nil
    }
}

/// The row, then its key, its value and the longest word of each to measure. A Grid gives it the wider word at least, since the value
/// can go under the key. Without a width the row is as wide as all its words on one line.
private struct DSKeyValueSize: Layout {
    let gap: CGFloat

    private func width(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGFloat {
        func widths(_ range: Range<Int>) -> [CGFloat] { range.map { subviews[$0].sizeThatFits(.unspecified).width } }
        guard let width = proposal.width else { return widths(1 ..< 3).reduce(gap, +) }
        return proposal.asksForLeast ? widths(3 ..< 5).max() ?? 0 : width
    }

    private func room(_ proposal: ProposedViewSize, _ subviews: Subviews) -> ProposedViewSize { ProposedViewSize(width: width(proposal, subviews), height: nil) }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        CGSize(width: width(proposal, subviews), height: subviews[0].sizeThatFits(room(proposal, subviews)).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(width: bounds.width, height: nil))
        for measure in subviews.dropFirst() { measure.place(at: bounds.origin, proposal: .unspecified) }
    }

    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGFloat? {
        guard guide == .firstTextBaseline else { return nil }
        return bounds.minY + subviews[0].dimensions(in: ProposedViewSize(width: bounds.width, height: nil))[guide]
    }
}
