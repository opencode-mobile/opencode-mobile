import SwiftUI

/// `default` is the colour of the line that the piece stands in.
public enum DSListItemRunTone: String, CaseIterable, Sendable { case `default`, subtle, faint, success, danger }
/// `stale` is a state that no longer moves, such as one kept from before the connection was lost.
public enum DSListItemStatusTone: String, CaseIterable, Sendable { case accent, success, warning, danger, neutral, stale }

/// One piece of a line that has several, with a small glyph before it.
public struct DSListItemRun {
    let text: String
    let tone: DSListItemRunTone
    let glyph: DSGlyph?
    let isStruck: Bool
    let color: Color?

    /// `isStruck` is for what is gone. `color` is one that the caller owns.
    public init(_ text: String, tone: DSListItemRunTone = .default, glyph: DSGlyph? = nil, isStruck: Bool = false, color: Color? = nil) {
        self.text = text
        self.tone = tone
        self.glyph = glyph
        self.isStruck = isStruck
        self.color = color
    }
}

/// A small glyph before the caption of a row. VoiceOver reads its label and then the caption.
public struct DSListItemCaptionMark {
    let glyph: DSGlyph
    let accessibilityLabel: String

    public init(_ glyph: DSGlyph, accessibilityLabel: String) {
        self.glyph = glyph
        self.accessibilityLabel = accessibilityLabel
    }
}

/// A word or two on how it stands with the thing of a row. The colour repeats what the words say.
public struct DSListItemStatus {
    let label: String
    let tone: DSListItemStatusTone

    public init(_ label: String, tone: DSListItemStatusTone = .neutral) {
        self.label = label
        self.tone = tone
    }
}

/// What a row says of itself apart from its name.
struct DSRowSide {
    let caption: String?
    let mark: DSListItemCaptionMark?
    let status: DSListItemStatus?
    /// One colour for all of it: that of a tonal row, or of a disabled one that is faint.
    let ink: Color?
    let isFaint: Bool

    var hasCaption: Bool { caption?.isEmpty == false || mark != nil }
    var isEmpty: Bool { !hasCaption && status == nil }
}

extension EnvironmentValues {
    /// How much larger text is with the scale a host gives. That of the system does not count here.
    var dsGivenGrowth: CGFloat { dsGivenTextScale ?? 1 }
}

extension DSComponentStyle {
    /// `measures: text`: the least height of a row, the room in it and its small glyphs grow with text of the size a host gives.
    func measureGrowth(_ given: CGFloat) -> CGFloat { option("measures") == "text" ? given : 1 }

    func rowTitle(isEmphasized: Bool) -> DSTextStyle { isEmphasized ? text("titleText").weighing(600) : text("titleText", weight: "titleWeight") }

    /// The words of the subtitle and the detail.
    var rowWords: DSTextStyle {
        let words = betweenText("subtitleWords")?.style ?? text("subtitleText")
        return option("subtitleWeight") == "medium" ? words.weighing(500) : words
    }
}

/// The caption with its mark, which are one thing for VoiceOver.
struct DSRowCaption: View {
    let side: DSRowSide
    let style: DSComponentStyle
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGivenGrowth) private var growth

    var body: some View {
        if let mark = side.mark {
            HStack(spacing: theme.space.xs) {
                DSGlyphView(glyph: mark.glyph, size: (style.between("captionMark") ?? theme.size.iconSm) * style.measureGrowth(growth))
                    .foregroundStyle(side.ink ?? (style.option("captionMarkColor") == "auto" ? color : style.color("captionMarkColor")))
                words
            }
            .accessibilityElement(children: .ignore)
            .accessibilityLabel([mark.accessibilityLabel, caption].compactMap(\.self).joined(separator: ", "))
        } else {
            words
        }
    }

    private var caption: String? { side.caption.flatMap { $0.isEmpty ? nil : $0 } }
    private var color: Color { side.ink ?? style.color("captionColor") }

    @ViewBuilder private var words: some View {
        if let caption {
            let text = style.option("subtitleWeight") == "medium" ? style.text("captionText").weighing(500) : style.text("captionText")
            DSWords(caption, text).monospacedDigit(style.option("captionDigits") == "tabular").foregroundStyle(color).lineLimit(1)
        }
    }
}

struct DSRowStatus: View {
    let status: DSListItemStatus
    let side: DSRowSide
    let style: DSComponentStyle
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGivenGrowth) private var growth

    var body: some View {
        let growth = style.measureGrowth(growth)
        if style.option("status") == "text" {
            DSWords(status.label, (style.betweenText("subtitleWords")?.style ?? style.text("statusText")).weighing(600)).foregroundStyle(ink).lineLimit(1)
        } else {
            DSWords(status.label, style.text("statusText").weighing(600)).foregroundStyle(ink).lineLimit(1)
                .padding(.horizontal, (style.between("statusX") ?? theme.space.sm) * growth)
                .padding(.vertical, (style.between("statusY") ?? theme.space.xxs) * growth)
                .background(ground, in: DSBoxShape(radius: theme.shape.full).like(theme))
        }
    }

    private var tone: DSTone? { DSTone(rawValue: status.tone.rawValue) }

    private var ink: Color {
        if let ink = side.ink { return ink }
        switch status.tone {
        case .neutral: return theme.content(.textMuted, .word)
        case .stale: return theme.isOnGlass ? theme.colors.text : style.color("staleColor")
        default: return theme.content((tone ?? .neutral).textRole, .word)
        }
    }

    private var ground: Color {
        if side.isFaint { return theme.colors.surface }
        switch status.tone {
        case .neutral: return theme.colors.text.opacity(style.between("quietWash") ?? 0.1)
        case .stale: return theme.colors.text.opacity(style.between("staleWash") ?? 0.08)
        default: return theme.solid(tone ?? .neutral).opacity(0.12)
        }
    }
}

/// A line of short pieces, cut at its end.
struct DSRowRuns: View {
    let runs: [DSListItemRun]
    let words: DSTextStyle
    let color: Color
    /// One colour for all of them.
    let ink: Color?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGlyphHook) private var hook
    @DSScaledMetric private var glyph: CGFloat = 12

    var body: some View {
        runs.reduce(Text(verbatim: "")) { line, run in
            let color = color(of: run)
            var line = line
            if let glyph = run.glyph {
                let image = hook?.inText?(glyph, self.glyph) ?? theme.glyphImage(glyph, side: self.glyph, color: color)
                line = line + Text(image).foregroundColor(color).baselineOffset(-1) + Text(verbatim: "\u{2009}")
            }
            return line + Text(verbatim: run.text).foregroundColor(color).strikethrough(run.isStruck)
        }
        .dsTextStyle(words)
        .lineLimit(1)
        .accessibilityLabel(runs.map(\.text).joined())
    }

    private func color(of run: DSListItemRun) -> Color {
        if let ink { return ink }
        if let own = run.color { return own }
        switch run.tone {
        case .default: return color
        case .subtle: return theme.content(.textSubtle, .word)
        case .faint: return theme.content(.textFaint, .word)
        case .success: return theme.content(.success, .word)
        case .danger: return theme.content(.dangerText, .word)
        }
    }
}

/// The title with the part a search found.
enum DSFoundTitle {
    /// Nil when `range` is empty or does not fall on the characters of the title.
    static func words(_ title: String, range: Range<String.Index>, ground: Color) -> AttributedString? {
        guard !range.isEmpty, range.lowerBound >= title.startIndex, range.upperBound <= title.endIndex else { return nil }
        var words = AttributedString(title)
        guard let lower = AttributedString.Index(range.lowerBound, within: words), let upper = AttributedString.Index(range.upperBound, within: words), lower < upper else { return nil }
        words[lower ..< upper].backgroundColor = ground
        return words
    }
}
