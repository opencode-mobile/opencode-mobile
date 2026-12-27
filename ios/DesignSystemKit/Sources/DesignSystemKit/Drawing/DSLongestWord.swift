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

private struct DSWidest: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        CGSize(width: subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0, height: 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: .unspecified) }
    }
}

extension String {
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
