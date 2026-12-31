import SwiftUI

/// As wide as the longest word of some texts, and without height. It only measures: a layout asks it how narrow the texts
/// can get before a word has to break.
struct DSLongestWord: View {
    private let words: [(text: String, style: DSTextStyle)]

    init(_ texts: [(String, DSTextStyle)]) {
        words = texts.flatMap { text, style in text.dsWholeParts.map { ($0, style) } }
    }

    init(_ text: String, _ style: DSTextStyle) { self.init([(text, style)]) }

    var body: some View {
        DSWidest {
            ForEach(words.indices, id: \.self) { Text(words[$0].text).dsTextStyle(words[$0].style).lineLimit(1).fixedSize() }
        }
        .hidden().accessibilityHidden(true)
    }
}

/// As wide as every one of some labels needs to stand on two lines, broken between words only, and without height. It only measures.
struct DSTwoLineRoom: View {
    let labels: [String]
    let style: DSTextStyle

    var body: some View {
        DSWidest {
            ForEach(labels.indices, id: \.self) { label in
                let ways = labels[label].dsKeepingNumbers().dsWaysOnTwoLines
                DSNarrowest {
                    ForEach(ways.indices, id: \.self) { way in
                        DSWidest { ForEach(ways[way].indices, id: \.self) { Text(ways[way][$0]).dsTextStyle(style).lineLimit(1).fixedSize() } }
                    }
                }
            }
        }
        .hidden().accessibilityHidden(true)
    }
}

extension View {
    /// Never narrower than the longest word of `texts` with `padding` on both sides, also where there is less room. A Grid
    /// sees that and gives its items wider columns.
    /// `tabular` is for numbers whose digits all have one width.
    func dsHoldsWords(_ texts: [(String, DSTextStyle)], padding: CGFloat = 0, tabular: Bool = false) -> some View {
        DSWordRoom(isFirm: true) {
            self
            DSLongestWord(texts).monospacedDigit(tabular).padding(.horizontal, padding)
        }
    }

    /// Tells a Grid how wide the longest word of `texts` is, so that it gives its items wider columns. Where the item is as
    /// wide as it can get, a longer word still breaks.
    func dsAsksForWords(_ texts: [(String, DSTextStyle)]) -> some View {
        DSWordRoom(isFirm: false) {
            self
            DSLongestWord(texts)
        }
    }
}

private extension View {
    @ViewBuilder func monospacedDigit(_ isOn: Bool) -> some View { if isOn { monospacedDigit() } else { self } }
}

private struct DSWordRoom: Layout {
    /// Whether it keeps the room for the word in any case, and not only names it when asked for the least.
    let isFirm: Bool

    private func proposal(_ proposal: ProposedViewSize, _ subviews: Subviews) -> ProposedViewSize {
        guard isFirm || proposal.width == 0 else { return proposal }
        let least = subviews[1].sizeThatFits(.unspecified).width
        return ProposedViewSize(width: proposal.width.map { max($0, least) }, height: proposal.height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        subviews[0].sizeThatFits(self.proposal(proposal, subviews))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: self.proposal(ProposedViewSize(width: bounds.width, height: proposal.height), subviews))
        subviews[1].place(at: bounds.origin, proposal: .unspecified)
    }
}

private struct DSNarrowest: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        CGSize(width: subviews.map { $0.sizeThatFits(.unspecified).width }.min() ?? 0, height: 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: .unspecified) }
    }
}

private struct DSWidest: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        CGSize(width: subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0, height: 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: .unspecified) }
    }
}

extension DynamicTypeSize {
    /// Over 130% of the usual text size, where a cut line would hide most of the words.
    var dsShowsAllWords: Bool { self > .xxLarge }
}

extension String {
    /// With places for a line to end in an address: after `@`, `.`, `/` and `_` before a letter. They do not show.
    var dsBreakingAddresses: String {
        replacingOccurrences(of: #"([@./_])(?=\p{L})"#, with: "$1\u{200B}", options: .regularExpression)
    }

    /// The parts between which a line may end, such as words, in any language.
    var dsUnbrokenParts: [String] {
        dsUnbrokenRanges.map { (self as NSString).substring(with: $0).trimmingCharacters(in: .whitespacesAndNewlines) }.filter { !$0.isEmpty }
    }

    /// The same, and a number with its unit is one of them.
    var dsWholeParts: [String] { dsKeepingNumbers().dsUnbrokenParts }

    /// The whole on one line, and every way to break it into two.
    var dsWaysOnTwoLines: [[String]] {
        let text = self as NSString
        return [[self]] + dsUnbrokenRanges.dropFirst().map { part in
            [text.substring(to: part.location), text.substring(from: part.location)].map { $0.trimmingCharacters(in: .whitespacesAndNewlines) }
        }
    }

    private var dsUnbrokenRanges: [NSRange] {
        let text = self as CFString, all = CFRange(location: 0, length: CFStringGetLength(text))
        guard let parts = CFStringTokenizerCreate(nil, text, all, kCFStringTokenizerUnitLineBreak, nil) else { return [NSRange(location: 0, length: all.length)] }
        var found: [NSRange] = []
        while !CFStringTokenizerAdvanceToNextToken(parts).isEmpty {
            let range = CFStringTokenizerGetCurrentTokenRange(parts)
            found.append(NSRange(location: range.location, length: range.length))
        }
        return found
    }
}
