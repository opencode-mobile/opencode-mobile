import CoreText
import SwiftUI

/// A number in a text, with its unit and alone.
struct DSNumber: Equatable {
    let whole, digits: NSRange
}

/// README, "A number never breaks in the middle": what counts as a number.
enum DSNumbers {
    /// The one in `samples/numbers.json`, which every platform is tested against. Group 1 is the number without a unit that a space parts from it.
    static let pattern =
        #"(?<![^\u0020\u00A0\u2009\u202F\t\n\r(\[\{"'“‘«„])(?:(?:[A-Z]{0,3}\p{Sc}|[A-Z]{3})[\u0020\u00A0])?([+\-−±~≈<>≤≥]?(?:(?:[A-Z]{0,3}\p{Sc}|[A-Z]{3})[\u00A0\u2009\u202F]?)?[+\-−±~≈<>≤≥]?(?:\p{Nd}{1,3}(?:[\u0020\u00A0\u2009\u202F]\p{Nd}{3})+(?!\p{Nd})|\p{Nd}+)(?:[.,'’:/\-–−·٫٬]\p{Nd}+)*(?:[\u00A0\u2009\u202F]?(?:\p{Sc}|[\p{L}°%‰′″²³/]{1,5}))?)(?:[\u0020\u00A0](?:\p{Sc}|%|‰|[A-Z]{3}|°[CF]?|(?:mm|cm|km|m)[²³]?|km/h|m/s|mph|ft|yd|mi|ml|cl|dl|l|L|mg|kg|g|oz|lb|ms|sec|min|hrs?|h|s|kB|KB|MB|GB|TB|Mbit/s|Mbps|kWh|Wh|kW|MW|W|mAh|kHz|MHz|GHz|Hz|kcal|cal|kJ|bpm)(?![\p{L}\p{N}])[)\]}"'”’».,;:!?…]*|[)\]}"'”’».,;:!?…]*)(?![^\u0020\u00A0\u2009\u202F\t\n\r])"#

    private static let expression: NSRegularExpression = {
        do { return try NSRegularExpression(pattern: pattern) } catch { preconditionFailure("Numbers: \(error)") }
    }()

    static func found(in text: String) -> [DSNumber] {
        guard text.unicodeScalars.contains(where: { $0.properties.generalCategory == .decimalNumber }) else { return [] }
        return expression.matches(in: text, range: NSRange(location: 0, length: (text as NSString).length)).map { DSNumber(whole: $0.range, digits: $0.range(at: 1)) }
    }
}

extension String {
    /// With every number tied together, with its unit.
    func dsKeepingNumbers() -> String { dsKeeping { _ in true } }

    /// With every number that fits in `room` at 100% text tied together: with its unit, or else alone. One that does not fit even so stays as it is.
    func dsKeepingNumbers(in room: CGFloat, _ style: DSTextStyle) -> String { dsKeeping { style.width(of: $0) <= room } }

    private func dsKeeping(where fits: (String) -> Bool) -> String {
        let text = self as NSString, kept = NSMutableString(string: self)
        for number in DSNumbers.found(in: self).reversed() {
            guard let range = [number.whole, number.digits].first(where: { fits(text.substring(with: $0)) }) else { continue }
            kept.replaceCharacters(in: range, with: text.substring(with: range).dsTied)
        }
        return kept as String
    }

    /// Without a place where a line may end.
    private var dsTied: String {
        replacingOccurrences(of: " ", with: "\u{A0}").replacingOccurrences(of: "\u{2009}", with: "\u{202F}")
            .replacingOccurrences(of: "[–/]", with: "$0\u{2060}", options: .regularExpression)
    }
}

extension DSTextStyle {
    /// On one line, at the size of 100% text.
    func width(of text: String) -> CGFloat {
        let words = NSAttributedString(string: self.case == .upper ? text.uppercased() : text, attributes: [
            NSAttributedString.Key(kCTFontAttributeName as String): platformFont, NSAttributedString.Key(kCTKernAttributeName as String): tracking * size,
        ])
        return CTLineGetTypographicBounds(CTLineCreateWithAttributedString(words), nil, nil, nil)
    }
}

/// A text of the library that wraps. It is drawn as `Text(words).dsTextStyle(style)`, and a number in it does not break in the middle.
struct DSWords: View {
    let words: String
    let style: DSTextStyle
    /// Nil is `words`.
    let spoken: String?

    init(_ words: String, _ style: DSTextStyle, spoken: String? = nil) {
        self.words = words
        self.style = style
        self.spoken = spoken
    }

    var body: some View {
        // Read as it was written.
        DSNumberFit([words], style) { keep in Text(verbatim: keep(words)).dsTextStyle(style).accessibilityLabel(Text(verbatim: spoken ?? words)) }
    }
}

/// Words that wrap together, in one style. When a number in them is wider than its line, all of them get smaller, just enough and never
/// smaller than at 100% text.
///
/// A text that is cut with an ellipsis has a reading of its own and is left alone.
struct DSNumberFit<Content: View>: View {
    typealias Run = (text: String, style: DSTextStyle)

    private let runs: [Run]
    private let style: DSTextStyle
    private let content: (_ keep: @escaping (String, DSTextStyle) -> String) -> Content
    @DSScaledMetric private var scaled: CGFloat
    @Environment(\.dsTextFit) private var fit
    @Environment(\.dsLargestText) private var largest
    @Environment(\.lineLimit) private var lineLimit
    @Environment(\.dsFillsCell) private var isInGrid

    /// `content` draws the words, each of `texts` as `keep` gives it back.
    init(_ texts: [String], _ style: DSTextStyle, @ViewBuilder content: @escaping (_ keep: @escaping (String) -> String) -> Content) {
        self.init(texts.map { ($0, style) }, in: style) { keep in content { keep($0, style) } }
    }

    /// Words of which some have a font of their own, such as bold ones.
    init(_ runs: [Run], in style: DSTextStyle, @ViewBuilder content: @escaping (_ keep: @escaping (String, DSTextStyle) -> String) -> Content) {
        self.runs = runs
        self.style = style
        self.content = content
        _scaled = DSScaledMetric(wrappedValue: style.size, relativeTo: style.reference)
    }

    /// Narrower than any place for words, so nobody has to ask whether such a number fits at 100% text.
    private static var always: CGFloat { 40 }

    /// Each room is one more copy of the words to lay out. A long text has many numbers, and few places are narrower than its widest ones.
    private static var mostRooms: Int { 4 }

    var body: some View {
        fitted.dsNamesLeast(isInGrid) { DSLongestWord(runs.map { ($0.text, $0.style) }) }
    }

    @ViewBuilder private var fitted: some View {
        let found = lineLimit == nil ? numbers : []
        // From the widest down: with less room than one of them, a number is kept without its unit, or breaks.
        let widths = Set(found.flatMap { [$0.whole.width, $0.digits.width] }.filter { $0 > Self.always }).sorted(by: >)
        let limits = Array(widths.prefix(Self.mostRooms)), rooms = widths.prefix(Self.mostRooms + 1) + (widths.count > Self.mostRooms ? [] : [Self.always])
        let size = min(largest, scaled * fit), grows = size > style.size + 0.01
        if found.isEmpty {
            content { text, _ in text }
        } else if limits.isEmpty, !grows {
            content { text, _ in text.dsKeepingNumbers() }
        } else {
            DSNumberLayout(limits: limits) {
                ForEach(rooms.indices, id: \.self) { way in
                    content { $0.dsKeepingNumbers(in: rooms[way], $1) }
                        .visualEffect { view, own in
                            let room = own.bounds(of: .named(DSNumberSpace.name))?.width ?? own.size.width
                            return view.scaleEffect(DSNumberSpace.share(room, of: own.size.width))
                        }
                }
                if grows {
                    ForEach(found.indices, id: \.self) { index in
                        measure(found[index].whole, size, .init(limit: found[index].whole.width, below: .infinity))
                        measure(found[index].digits, size, .init(limit: found[index].digits.width, below: found[index].whole.width))
                    }
                }
            }
            .coordinateSpace(.named(DSNumberSpace.name))
            .accessibilityRepresentation { content { text, _ in text } }
        }
    }

    private struct Part {
        let text: String
        let style: DSTextStyle
        let width: CGFloat
    }

    private var numbers: [(whole: Part, digits: Part)] {
        runs.flatMap { text, style in
            DSNumbers.found(in: text).map { number in
                let parts = [number.whole, number.digits].map { (text as NSString).substring(with: $0) }.map { Part(text: $0, style: style, width: style.width(of: $0)) }
                return (parts[0], parts[1])
            }
        }
    }

    /// How wide it is at the size the person reads.
    private func measure(_ part: Part, _ size: CGFloat, _ rooms: DSNumberRooms) -> some View {
        let size = size * part.style.size / style.size
        return Text(verbatim: part.text)
            .font(part.style.font(size: size)).tracking(part.style.tracking * size).textCase(part.style.case == .upper ? .uppercase : nil)
            .lineLimit(1).fixedSize().hidden().accessibilityHidden(true)
            .layoutValue(key: DSNumberRooms.Key.self, value: rooms)
    }
}

extension View {
    /// Tells a Grid that this needs as much width as `least` does, which is not drawn. `isInGrid` is false anywhere else, and nothing changes.
    @ViewBuilder func dsNamesLeast(_ isInGrid: Bool, @ViewBuilder _ least: () -> some View) -> some View {
        if isInGrid {
            DSWordsInGrid {
                self
                ZStack { least() }.hidden().accessibilityHidden(true)
            }
        } else {
            self
        }
    }
}

/// Words, then the longest of them. A Grid asks its items how narrow they can get, by offering them no width, and an answer narrower than
/// that word would break it. Anywhere else words of no width stay as they are, since a row shares its room by that answer.
private struct DSWordsInGrid: Layout {
    private func room(_ proposal: ProposedViewSize, _ subviews: Subviews) -> ProposedViewSize {
        guard let width = proposal.width, width <= 0, subviews.count > 1 else { return proposal }
        return ProposedViewSize(width: subviews[1].leastWidth, height: proposal.height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        var size = subviews[0].sizeThatFits(room(proposal, subviews))
        // A stack gives room first to what has the least between no width and all of it. One word has nothing there, and would get no more
        // than an equal share before the glyph beside it has taken its own.
        if proposal.width == .infinity, subviews.count > 1 { size.width += subviews[1].leastWidth }
        return size
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: room(proposal, subviews))
        for word in subviews.dropFirst() { word.place(at: bounds.origin, proposal: .unspecified) }
    }

    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGFloat? {
        guard guide == .firstTextBaseline || guide == .lastTextBaseline else { return nil }
        return bounds.minY + subviews[0].dimensions(in: room(proposal, subviews))[guide]
    }
}

private enum DSNumberSpace {
    static let name = "ds.numbers"

    /// How much smaller words are drawn that are laid out `own` wide in a place of `room`.
    nonisolated static func share(_ room: CGFloat, of own: CGFloat) -> CGFloat {
        guard own > 0, room > 0, room < own - 0.5 else { return 1 }
        return room / own
    }
}

/// In which rooms a number is kept on one line: from its width at 100% text, up to where it is kept with its unit.
struct DSNumberRooms: Equatable {
    let limit, below: CGFloat

    func contains(_ room: CGFloat) -> Bool { room >= limit && room < below }

    struct Key: LayoutValueKey {
        static let defaultValue: DSNumberRooms? = nil
    }
}

/// The words in every way that a room may ask for, of which one shows, and the numbers to measure. The words are laid out at the size the
/// person reads, in a place that is as much wider as they are then drawn smaller, so what is measured is what is drawn.
private struct DSNumberLayout: Layout {
    /// The rooms, from the widest down, below which the next way is the one to show.
    let limits: [CGFloat]
    /// Where the ways go that do not show.
    private static let away: CGFloat = 10000

    private func plan(_ room: CGFloat?, _ subviews: Subviews) -> (way: Int, share: CGFloat, width: CGFloat?) {
        guard let room, room.isFinite, room > 0 else { return (0, 1, room) }
        // A text is as wide as its longest line, rounded to a pixel.
        let way = limits.firstIndex { room + 0.5 >= $0 } ?? limits.count
        let widest = subviews.filter { $0[DSNumberRooms.Key.self]?.contains(room + 0.5) == true }.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        return widest > room + 0.5 ? (way, room / widest, widest) : (way, 1, room)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let plan = plan(proposal.width, subviews)
        let size = subviews[plan.way].sizeThatFits(ProposedViewSize(width: plan.width, height: proposal.height.map { $0 / plan.share }))
        return CGSize(width: size.width * plan.share, height: size.height * plan.share)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(proposal.width, subviews)
        for index in subviews.indices {
            let isShown = index == plan.way
            subviews[index].place(
                at: CGPoint(x: bounds.midX + (isShown ? 0 : Self.away), y: bounds.midY), anchor: .center,
                proposal: isShown ? ProposedViewSize(width: plan.width, height: proposal.height.map { $0 / plan.share }) : .unspecified
            )
        }
    }

    func explicitAlignment(of guide: VerticalAlignment, in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGFloat? {
        guard guide == .firstTextBaseline || guide == .lastTextBaseline else { return nil }
        let plan = plan(proposal.width, subviews)
        return bounds.minY + subviews[plan.way].dimensions(in: ProposedViewSize(width: plan.width, height: proposal.height.map { $0 / plan.share }))[guide] * plan.share
    }
}
