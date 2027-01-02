import SwiftUI
#if canImport(UIKit)
    import UIKit
#else
    import AppKit
#endif

public extension View {
    /// Draws the text inside in a typography role: font, line height, tracking and upper case, scaled
    /// as the theme host says. Upper-casing uses the environment's locale; pass normal text.
    func dsTextStyle(_ style: DSTextStyle) -> some View { modifier(DSTextStyleModifier(style: style)) }
}

extension View {
    /// The colour of a title in `style`, where that is stronger than the text's. Goes on the words themselves, inside any other colour.
    func dsTitleInk(_ style: DSTextStyle) -> some View { modifier(DSTitleInk(isTitle: style.isTitle)) }
}

private struct DSTitleInk: ViewModifier {
    let isTitle: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    func body(content: Content) -> some View {
        if isTitle, let ink = theme.titleInk(on: contentColor) { content.foregroundStyle(ink) } else { content }
    }
}

private struct DSTextStyleModifier: ViewModifier {
    private let style: DSTextStyle
    @DSScaledMetric private var scaled: CGFloat
    @Environment(\.dsTextFit) private var fit
    @Environment(\.dsLargestText) private var largest
    @Environment(\.dsCutLine) private var cut

    init(style: DSTextStyle) {
        self.style = style
        _scaled = DSScaledMetric(wrappedValue: style.size, relativeTo: style.reference)
    }

    func body(content: Content) -> some View {
        let size = min(largest, scaled * fit)
        content
            .font(style.font(size: size))
            .tracking(style.tracking * size)
            .textCase(style.case == .upper ? .uppercase : nil)
            .preference(key: DSHoldsWords.self, value: true)
            .modifier(DSLineHeight(
                height: style.lineHeight * size / style.size,
                fontSize: size,
                metrics: style.family.metrics
            ))
            .modifier(DSCutText(cut: cut, line: style.lineHeight * size / style.size))
    }
}

extension EnvironmentValues {
    /// Of the size text has: how much of it there is room for.
    @Entry var dsTextFit: CGFloat = 1
    /// The largest size text may have, for a shape that does not grow with it.
    @Entry var dsLargestText = CGFloat.infinity
}

extension DSTextStyle {
    /// The system's style this one grows with. Large text grows less than body text.
    var reference: Font.TextStyle {
        switch size {
        case 28...: .largeTitle
        case 20...: .title2
        case ..<13: .caption
        default: .body
        }
    }
}

/// Half of a line's extra height goes above the letters and half below, as in CSS, so text lines up with
/// the icons and boxes beside it.
private struct DSLineHeight: ViewModifier {
    let height: CGFloat
    let fontSize: CGFloat
    let metrics: DSFontMetrics
    @Environment(\.dsWordBox) private var wordBox

    func body(content: Content) -> some View {
        let rest = height - fontSize * (metrics.ascent + metrics.descent)
        // A role with the font's own height comes to 0, give or take a rounding, which could still move a text that lies between two pixels.
        let extra = abs(rest) < 0.001 ? 0 : rest
        if extra >= 0 {
            // The system's exact line height puts all the extra room under the letters.
            boxed(content).dsNaturalLines().lineSpacing(extra).padding(.vertical, extra / 2)
        } else if #available(iOS 26, macOS 26, *) {
            // The system puts the baseline one font size below the top of an exact line; in the middle it is higher.
            let baseline = height / 2 + fontSize * (metrics.ascent - metrics.descent) / 2
            content.lineSpacing(0).lineHeight(.exact(points: height))
                .textRenderer(DSTightText(rise: fontSize - baseline, overshoot: fontSize / 2, box: wordBox))
        } else {
            content.lineSpacing(0).padding(.vertical, extra / 2)
        }
    }

    /// A text renderer costs something, so only text that has words in a box gets one.
    @ViewBuilder private func boxed(_ content: Content) -> some View {
        if let wordBox, #available(iOS 18, macOS 15, *) {
            content.textRenderer(DSTightText(rise: 0, overshoot: fontSize / 2, box: wordBox))
        } else {
            content
        }
    }
}

/// A box round some words of a text, such as a piece of code.
struct DSWordBox: Equatable {
    let fill, border: Color?
    let borderWidth, radius: CGFloat
    /// How far it reaches above and below the letters.
    let reach: CGFloat
}

extension EnvironmentValues {
    /// The box for the words that `dsInWordBox()` marks. Before iOS 18 they have none.
    @Entry var dsWordBox: DSWordBox?
}

extension Text {
    func dsInWordBox() -> Text {
        if #available(iOS 18, macOS 15, *) { customAttribute(DSInWordBox()) } else { self }
    }
}

@available(iOS 18, macOS 15, *)
private struct DSInWordBox: TextAttribute {}

private extension View {
    /// Drops an exact line height set further out.
    @ViewBuilder func dsNaturalLines() -> some View {
        if #available(iOS 26, macOS 26, *) { lineHeight(nil) } else { self }
    }
}

/// Draws text `rise` points higher, with room above and below for ink outside a tight line height. Without
/// that room descenders are cut off at the edge of the last line.
@available(iOS 18, macOS 15, *)
private struct DSTightText: TextRenderer {
    let rise: CGFloat
    let overshoot: CGFloat
    let box: DSWordBox?

    /// Top and bottom only: padding at the sides moves centred text.
    var displayPadding: EdgeInsets {
        EdgeInsets(top: overshoot, leading: 0, bottom: overshoot, trailing: 0)
    }

    func draw(layout: Text.Layout, in context: inout GraphicsContext) {
        context.translateBy(x: 0, y: -rise)
        for line in layout {
            if let box { for place in Self.boxes(line, reach: box.reach) { draw(box, at: place, in: &context) } }
            context.draw(line)
        }
    }

    private func draw(_ box: DSWordBox, at place: CGRect, in context: inout GraphicsContext) {
        let shape = dsShape(box.radius)
        if let fill = box.fill { context.fill(shape.path(in: place), with: .color(fill)) }
        if let border = box.border { context.stroke(shape.inset(by: box.borderWidth / 2).path(in: place), with: .color(border), lineWidth: box.borderWidth) }
    }

    /// Where the marked words of a line are. Runs that follow each other share a box.
    private static func boxes(_ line: Text.Layout.Line, reach: CGFloat) -> [CGRect] {
        var found: [CGRect] = [], isOpen = false
        for run in line {
            defer { isOpen = run[DSInWordBox.self] != nil }
            guard run[DSInWordBox.self] != nil else { continue }
            let place = run.typographicBounds.rect.insetBy(dx: 0, dy: -reach)
            if isOpen, let last = found.last { found[found.count - 1] = last.union(place) } else { found.append(place) }
        }
        return found
    }
}

#if canImport(UIKit)
    typealias DSPlatformFont = UIFont
#else
    typealias DSPlatformFont = NSFont
#endif

extension DSTextStyle {
    /// The font of this style at the size of 100% text, to measure with.
    var platformFont: DSPlatformFont { platformFont(size: size) }

    private func platformFont(size: CGFloat) -> DSPlatformFont {
        let base = DSPlatformFont.systemFont(ofSize: size, weight: platformWeight)
        #if canImport(UIKit)
            return base.fontDescriptor.withDesign(family.systemDesign).map { UIFont(descriptor: $0, size: size) } ?? base
        #else
            return base.fontDescriptor.withDesign(family.systemDesign).flatMap { NSFont(descriptor: $0, size: size) } ?? base
        #endif
    }

    #if canImport(UIKit)
        /// For a UIKit text field, scaled as `dsTextStyle` scales.
        func uiFont(for textSize: UIContentSizeCategory, given scale: CGFloat? = nil) -> UIFont {
            if let scale { return platformFont(size: size * scale) }
            let reference: UIFont.TextStyle = switch size {
            case 28...: .largeTitle
            case 20...: .title2
            case ..<13: .caption1
            default: .body
            }
            return platformFont(size: UIFontMetrics(forTextStyle: reference).scaledValue(for: size, compatibleWith: UITraitCollection(preferredContentSizeCategory: textSize)))
        }
    #endif

    private var platformWeight: DSPlatformFont.Weight {
        switch fontWeight {
        case .ultraLight: .ultraLight
        case .thin: .thin
        case .light: .light
        case .medium: .medium
        case .semibold: .semibold
        case .bold: .bold
        case .heavy: .heavy
        case .black: .black
        default: .regular
        }
    }
}

/// How far a font reaches above and below its baseline, per point of size.
struct DSFontMetrics {
    let ascent: CGFloat
    let descent: CGFloat
}

extension DSTextStyle.Family {
    var metrics: DSFontMetrics { Self.allMetrics[self] ?? DSFontMetrics(ascent: 0.95, descent: 0.25) }

    private static let allMetrics: [Self: DSFontMetrics] = {
        let size: CGFloat = 100
        return Dictionary(uniqueKeysWithValues: allCases.map { family in
            #if canImport(UIKit)
                let base = UIFont.systemFont(ofSize: size)
                let font = base.fontDescriptor.withDesign(family.systemDesign).map { UIFont(descriptor: $0, size: size) } ?? base
            #else
                let base = NSFont.systemFont(ofSize: size)
                let font = base.fontDescriptor.withDesign(family.systemDesign).flatMap { NSFont(descriptor: $0, size: size) } ?? base
            #endif
            return (family, DSFontMetrics(ascent: font.ascender / size, descent: -font.descender / size))
        })
    }()

    #if canImport(UIKit)
        var systemDesign: UIFontDescriptor.SystemDesign {
            switch self {
            case .sans: .default
            case .serif: .serif
            case .mono: .monospaced
            case .rounded: .rounded
            }
        }
    #else
        var systemDesign: NSFontDescriptor.SystemDesign {
            switch self {
            case .sans: .default
            case .serif: .serif
            case .mono: .monospaced
            case .rounded: .rounded
            }
        }
    #endif
}
