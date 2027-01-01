import SwiftUI

/// A label and its value. Inside a List Group it has the padding of a List Item.
public struct DSKeyValueRow: View {
    public enum Layout: String, CaseIterable, Sendable { case inline, stacked }

    private let key: String
    private let value: String
    private let layout: Layout
    private let keyMaxLines, valueMaxLines: Int?
    private let minScale: CGFloat
    private let ownPadding, framesWords: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.dsFillsCell) private var fillsCell
    @DSDrawnTextSize private var dynamicTypeSize

    /// - Parameters:
    ///   - keyMaxLines, valueMaxLines: After so many lines the words are cut with an ellipsis. Without them they wrap.
    ///   - minScale: How small the words that `maxLines` holds may get before they are cut, as a share of their size.
    ///   - ownPadding: For a row in a List Group that its caller has put into padding already.
    ///   - framesWords: A screen reader frames the words and not the whole row, for a row that may have no value.
    public init(
        _ key: String, value: String, layout: Layout = .inline, keyMaxLines: Int? = nil, valueMaxLines: Int? = nil, minScale: CGFloat = 1, ownPadding: Bool = false,
        framesWords: Bool = false
    ) {
        self.keyMaxLines = keyMaxLines
        self.valueMaxLines = valueMaxLines
        self.minScale = minScale
        self.ownPadding = ownPadding
        self.framesWords = framesWords
        self.key = key
        self.value = value
        self.layout = layout
    }

    public var body: some View {
        let style = theme.component("keyValueRow")
        let item = theme.component("listItem")
        let isGroupRow = groupCorner != nil && !ownPadding
        let insets = DSRowInsets(theme, hasEdges: groupHasEdges)
        content(style)
            // Inside what would widen its frame.
            .modifier(SpokenByItsWords(isOn: framesWords))
            .padding(.horizontal, isGroupRow ? insets.content - insets.outset : 0)
            .padding(.vertical, isGroupRow ? item.space("padY") : 0)
            // Two texts beside each other: nothing shows through, and a layer would move them by a part of a pixel.
            .dsDimsWhenDisabled(isOneDrawing: true)
            // Or VoiceOver frames the lines of a text as they are before they wrap, which can be thousands of units wide.
            .modifier(Spoken(key: key, value: value, isOn: !framesWords))
    }

    private enum Overflow: String, CaseIterable { case stack, wrap, squeeze, halves }

    @ViewBuilder private func content(_ style: DSComponentStyle) -> some View {
        let isStacked = layout == .stacked, overflow = style.option("inlineOverflow", as: Overflow.self), wraps = overflow != .stack, gap = style.space("gap")
        let valueText = style.text(isStacked && style.option("stackedText") != "auto" ? "stackedText" : "valueText")
        let keyLabel = DSWords(key, style.text("keyText")).lineLimit(keyMaxLines).minimumScaleFactor(keyMaxLines == nil ? 1 : minScale)
            .foregroundStyle(style.color("keyColor"))
        let valueLabel = DSWords(value, valueText).lineLimit(valueMaxLines).minimumScaleFactor(valueMaxLines == nil ? 1 : minScale)
            .accessibilityHidden(framesWords && value.isEmpty)
        // Side by side, the accessibility text sizes would leave a few letters per line.
        let stacked = VStack(alignment: .leading, spacing: style.between("stackedGap") ?? theme.space.xxs) {
            keyLabel
            valueLabel
        }
        .multilineTextAlignment(.leading)
        if isStacked, groupCorner == nil, !fillsCell {
            // As wide as its longer text.
            stacked
        } else if isStacked || !wraps && dynamicTypeSize.isAccessibilitySize {
            stacked.frame(maxWidth: .infinity, alignment: .leading)
        } else if overflow == .halves {
            // The system's own sharing: the one that asks for less goes first and gets up to half of the room, the other what is left.
            HStack(alignment: .firstTextBaseline, spacing: 0) {
                keyLabel.multilineTextAlignment(.leading)
                Spacer(minLength: gap)
                valueLabel.multilineTextAlignment(.trailing)
            }
        } else if overflow == .squeeze {
            HStack(alignment: .firstTextBaseline, spacing: 0) {
                keyLabel.multilineTextAlignment(.leading).layoutPriority(1)
                Spacer(minLength: gap)
                valueLabel.multilineTextAlignment(.trailing)
            }
        } else {
            let words = Group {
                DSLongestWord(key, style.text("keyText"))
                DSLongestWord(value, valueText)
            }
            let beside = DSKeyBesideValue(gap: gap, wraps: wraps) {
                keyLabel.multilineTextAlignment(.leading)
                valueLabel.multilineTextAlignment(.trailing)
                words
            }
            DSKeyValueSize(gap: gap, wraps: wraps) {
                ViewThatFits(in: .horizontal) {
                    beside
                    // Before a word breaks or a number gets smaller.
                    if !wraps { stacked.frame(maxWidth: .infinity, alignment: .leading) }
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

    /// The same where the value never goes under the key: all that the key's words ask for on one line, and never the room of the value's
    /// longest word.
    static func wrapping(row: CGFloat, gap: CGFloat, key: CGFloat, keyWord: CGFloat, valueWord: CGFloat) -> CGFloat {
        let room = max(0, row - gap)
        return min(key, max(room - valueWord, min(keyWord, room / 2)))
    }
}

/// The key, the value at the end of the same line, and the longest word of each. Without a width it needs just those two words, which is
/// what `ViewThatFits` asks.
private struct DSKeyBesideValue: Layout {
    let gap: CGFloat
    /// The value never goes under the key.
    let wraps: Bool

    private func sizes(_ row: CGFloat, _ subviews: Subviews) -> (key: LayoutSubview, value: LayoutSubview, keyRoom: ProposedViewSize, valueRoom: ProposedViewSize) {
        let words = subviews.suffix(2).map { $0.sizeThatFits(.unspecified).width }
        let most = wraps
            ? DSKeyValueShare.wrapping(row: row, gap: gap, key: subviews[0].sizeThatFits(.unspecified).width, keyWord: words[0], valueWord: words[1])
            : DSKeyValueShare.key(row: row, gap: gap, keyWord: words[0], valueWord: words[1]) ?? max(0, row - gap) / 2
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
        // In brackets, so that equal baselines come to 0 and not to a rounding, which moves a text that lies between two pixels.
        it.key.place(at: CGPoint(x: bounds.minX, y: bounds.minY + (baseline - key[.firstTextBaseline])), proposal: it.keyRoom)
        it.value.place(at: CGPoint(x: bounds.maxX - value.width, y: bounds.minY + (baseline - value[.firstTextBaseline])), proposal: it.valueRoom)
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
    /// The two always stand beside each other.
    let wraps: Bool

    private func width(_ proposal: ProposedViewSize, _ subviews: Subviews) -> CGFloat {
        func widths(_ range: Range<Int>) -> [CGFloat] { range.map { subviews[$0].sizeThatFits(.unspecified).width } }
        guard let width = proposal.width else { return widths(1 ..< 3).reduce(gap, +) }
        return proposal.asksForLeast ? (wraps ? widths(3 ..< 5).reduce(gap, +) : widths(3 ..< 5).max() ?? 0) : width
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

/// One element with the key and the value, framed as its words are.
private struct SpokenByItsWords: ViewModifier {
    let isOn: Bool

    func body(content: Content) -> some View { if isOn { content.accessibilityElement(children: .combine) } else { content } }
}

/// The same, framed as the whole row.
private struct Spoken: ViewModifier {
    let key, value: String
    let isOn: Bool

    func body(content: Content) -> some View {
        if !isOn {
            content
        } else {
            content
                .contentShape(.accessibility, Rectangle())
                .accessibilityElement(children: .ignore)
                .accessibilityAddTraits(.isStaticText)
                .accessibilityLabel(key)
                .accessibilityValue(value)
        }
    }
}
