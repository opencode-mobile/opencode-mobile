import SwiftUI
#if canImport(UIKit)
    import UIKit
#else
    import AppKit
#endif

public extension View {
    /// Draws the text inside in a typography role: font, line height, tracking and upper case, scaled
    /// with Dynamic Type. Upper-casing uses the environment's locale; pass normal text.
    func dsTextStyle(_ style: DSTextStyle) -> some View { modifier(DSTextStyleModifier(style: style)) }
}

private struct DSTextStyleModifier: ViewModifier {
    private let style: DSTextStyle
    @ScaledMetric private var size: CGFloat

    init(style: DSTextStyle) {
        self.style = style
        // Large text grows less than body text, as the system's own styles do.
        let reference: Font.TextStyle = switch style.size {
        case 28...: .largeTitle
        case 20...: .title2
        case ..<13: .caption
        default: .body
        }
        _size = ScaledMetric(wrappedValue: style.size, relativeTo: reference)
    }

    func body(content: Content) -> some View {
        content
            .font(style.font(size: size))
            .tracking(style.tracking * size)
            .textCase(style.case == .upper ? .uppercase : nil)
            .modifier(DSLineHeight(
                height: style.lineHeight * size / style.size,
                fontSize: size,
                metrics: style.family.metrics
            ))
    }
}

/// Half of a line's extra height goes above the letters and half below, as in CSS, so text lines up with
/// the icons and boxes beside it.
private struct DSLineHeight: ViewModifier {
    let height: CGFloat
    let fontSize: CGFloat
    let metrics: DSFontMetrics

    func body(content: Content) -> some View {
        let extra = height - fontSize * (metrics.ascent + metrics.descent)
        if extra >= 0 {
            // The system's exact line height puts all the extra room under the letters.
            content.dsNaturalLines().lineSpacing(extra).padding(.vertical, extra / 2)
        } else if #available(iOS 26, macOS 26, *) {
            // The system puts the baseline one font size below the top of an exact line; in the middle it is higher.
            let baseline = height / 2 + fontSize * (metrics.ascent - metrics.descent) / 2
            content.lineSpacing(0).lineHeight(.exact(points: height))
                .textRenderer(DSTightText(rise: fontSize - baseline, overshoot: fontSize / 2))
        } else {
            content.lineSpacing(0).padding(.vertical, extra / 2)
        }
    }
}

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

    /// Top and bottom only: padding at the sides moves centred text.
    var displayPadding: EdgeInsets {
        EdgeInsets(top: overshoot, leading: 0, bottom: overshoot, trailing: 0)
    }

    func draw(layout: Text.Layout, in context: inout GraphicsContext) {
        context.translateBy(x: 0, y: -rise)
        for line in layout { context.draw(line) }
    }
}

#if canImport(UIKit)
    extension DSTextStyle {
        /// For a UIKit text field, scaled as `dsTextStyle` scales.
        func uiFont(for textSize: UIContentSizeCategory) -> UIFont {
            let reference: UIFont.TextStyle = switch size {
            case 28...: .largeTitle
            case 20...: .title2
            case ..<13: .caption1
            default: .body
            }
            let scaled = UIFontMetrics(forTextStyle: reference).scaledValue(for: size, compatibleWith: UITraitCollection(preferredContentSizeCategory: textSize))
            let base = UIFont.systemFont(ofSize: scaled, weight: UIFont.Weight(rawValue: uiWeight))
            return base.fontDescriptor.withDesign(family.systemDesign).map { UIFont(descriptor: $0, size: scaled) } ?? base
        }

        private var uiWeight: CGFloat {
            let weight: UIFont.Weight = switch fontWeight {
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
            return weight.rawValue
        }
    }
#endif

/// How far a font reaches above and below its baseline, per point of size.
private struct DSFontMetrics {
    let ascent: CGFloat
    let descent: CGFloat
}

extension DSTextStyle.Family {
    fileprivate var metrics: DSFontMetrics { Self.allMetrics[self] ?? DSFontMetrics(ascent: 0.95, descent: 0.25) }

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
