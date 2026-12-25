import SwiftUI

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
            .modifier(DSLineHeight(height: style.lineHeight * size / style.size, fontSize: size))
    }
}

private struct DSLineHeight: ViewModifier {
    let height: CGFloat
    let fontSize: CGFloat

    /// The system fonts' natural line height per point of size.
    private static let naturalRatio: CGFloat = 1.193
    /// Below this, SwiftUI cuts descenders off at the edge of the last line.
    private static let tightRatio: CGFloat = 1.3

    func body(content: Content) -> some View {
        if #available(iOS 26, macOS 26, *) {
            if height < fontSize * Self.tightRatio {
                content.lineHeight(.exact(points: height)).textRenderer(DSUnclippedText(overshoot: fontSize / 2))
            } else {
                content.lineHeight(.exact(points: height))
            }
        } else {
            let extra = height - fontSize * Self.naturalRatio
            content.lineSpacing(max(0, extra)).padding(.vertical, extra / 2)
        }
    }
}

/// Draws text as usual, with room above and below for ink outside a tight line height.
@available(iOS 18, macOS 15, *)
private struct DSUnclippedText: TextRenderer {
    let overshoot: CGFloat

    /// Top and bottom only: padding at the sides moves centred text.
    var displayPadding: EdgeInsets {
        EdgeInsets(top: overshoot, leading: 0, bottom: overshoot, trailing: 0)
    }

    func draw(layout: Text.Layout, in context: inout GraphicsContext) {
        for line in layout { context.draw(line) }
    }
}
