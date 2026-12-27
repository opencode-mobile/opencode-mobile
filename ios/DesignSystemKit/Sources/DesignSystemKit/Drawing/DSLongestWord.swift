import SwiftUI

/// As wide as the longest word of some texts, and without height. It only measures: a layout asks it how narrow the texts
/// can get before a word has to break.
struct DSLongestWord: View {
    private let words: [(text: String, style: DSTextStyle)]

    init(_ texts: [(String, DSTextStyle)]) {
        words = texts.flatMap { text, style in text.dsUnbrokenParts.map { ($0, style) } }
    }

    init(_ text: String, _ style: DSTextStyle) { self.init([(text, style)]) }

    var body: some View {
        DSWidest {
            ForEach(words.indices, id: \.self) { Text(words[$0].text).dsTextStyle(words[$0].style).lineLimit(1).fixedSize() }
        }
        .hidden().accessibilityHidden(true)
    }
}

extension View {
    /// Never narrower than the longest word of `texts` with `padding` on both sides, also where there is less room. A Grid
    /// sees that and gives its items wider columns.
    func dsHoldsWords(_ texts: [(String, DSTextStyle)], padding: CGFloat = 0) -> some View {
        DSWordRoom {
            self
            DSLongestWord(texts).padding(.horizontal, padding)
        }
    }
}

private struct DSWordRoom: Layout {
    private func proposal(_ proposal: ProposedViewSize, _ subviews: Subviews) -> ProposedViewSize {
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
        let text = self as CFString, all = CFRange(location: 0, length: CFStringGetLength(text))
        guard let parts = CFStringTokenizerCreate(nil, text, all, kCFStringTokenizerUnitLineBreak, nil) else { return [self] }
        var found: [String] = []
        while !CFStringTokenizerAdvanceToNextToken(parts).isEmpty {
            let range = CFStringTokenizerGetCurrentTokenRange(parts)
            let part = (self as NSString).substring(with: NSRange(location: range.location, length: range.length)).trimmingCharacters(in: .whitespacesAndNewlines)
            if !part.isEmpty { found.append(part) }
        }
        return found
    }
}
