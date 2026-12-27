import SwiftUI

/// A picture over its title, pressed as one. It takes its parent's width, such as a Carousel item or a Grid cell.
public struct DSMediaTile: View {
    public enum Shape: String, CaseIterable, Sendable { case square, wide, circle }
    public enum Align: String, CaseIterable, Sendable { case start, center }
    private enum TitleLines: String, CaseIterable { case one, two }

    private let source: DSImageSource
    private let title: String?
    private let caption: String?
    private let shape: Shape
    private let align: Align
    private let label: String?
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var textSize

    /// VoiceOver reads the title and the caption, or `accessibilityLabel` in their place. A tile without words needs one.
    public init(
        _ source: DSImageSource,
        title: String? = nil,
        caption: String? = nil,
        shape: Shape = .square,
        align: Align = .start,
        accessibilityLabel: String? = nil,
        action: @escaping () -> Void
    ) {
        self.source = source
        self.title = title
        self.caption = caption
        self.shape = shape
        self.align = align
        label = accessibilityLabel
        self.action = action
    }

    public var body: some View {
        let style = theme.component("mediaTile")
        Button(action: action) {
            if title != nil || caption != nil { words(style) }
        }
        .buttonStyle(DSMediaTileStyle(
            picture: picture(style), corner: corner(style), gap: title == nil && caption == nil ? nil : style.space("gap")
        ))
        .accessibilityLabel(label ?? [title, caption].compactMap(\.self).joined(separator: ", "))
    }

    /// `full` would make a circle of any tile, so it counts as `lg`.
    private func corner(_ style: DSComponentStyle) -> CGFloat {
        if shape == .circle { return theme.shape.full }
        return style.option("pictureRadius") == "full" ? theme.shape.lg : style.radius("pictureRadius")
    }

    private func picture(_ style: DSComponentStyle) -> DSImage {
        var picture = DSImage(source, ratio: shape == .wide ? .wide : .square)
        picture.corners = corner(style)
        return picture
    }

    private func words(_ style: DSComponentStyle) -> some View {
        let isCut = !textSize.dsShowsAllWords
        let titleLines = style.option("titleLines", as: TitleLines.self) == .one ? 1 : 2
        return VStack(alignment: align == .center ? .center : .leading, spacing: 0) {
            if let title { Text(title).dsTextStyle(style.text("titleText")).foregroundStyle(theme.colors.text).lineLimit(isCut ? titleLines : nil) }
            if let caption {
                Text(caption).dsTextStyle(style.text("captionText")).foregroundStyle(theme.colors.textMuted).lineLimit(isCut ? 2 : nil)
            }
        }
        .multilineTextAlignment(align == .center ? .center : .leading)
        .dsAsksForWords([title.map { ($0, style.text("titleText")) }, caption.map { ($0, style.text("captionText")) }].compactMap(\.self))
        .frame(maxWidth: .infinity, alignment: align == .center ? .center : .leading)
    }
}

/// The press tint lies on the picture only, and the focus ring goes round the whole tile.
private struct DSMediaTileStyle: ButtonStyle {
    let picture: DSImage
    let corner: CGFloat
    /// Nil without words.
    let gap: CGFloat?

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) {
            DSMediaTileBody(picture: picture, corner: corner, gap: gap, words: configuration.label, isPressed: $0)
        }
    }
}

private struct DSMediaTileBody<Words: View>: View {
    let picture: DSImage
    let corner: CGFloat
    let gap: CGFloat?
    let words: Words
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        VStack(spacing: gap ?? 0) {
            picture.overlay {
                dsShape(corner).fill(theme.colors.text).opacity(isPressed ? theme.flatPressOverlay : 0).allowsHitTesting(false)
            }
            words
        }
        // As tall as it needs, also in a Grid row that offers another height.
        .fixedSize(horizontal: false, vertical: true)
        // A rounder ring would cut through the words at the bottom.
        .dsFocusRing(radius: gap == nil ? corner : min(corner, theme.shape.sm), isFocused: isFocused)
        .scaleEffect(isPressed ? theme.pressScale : 1)
        .dsDimsWhenDisabled()
        .dsTouchTarget()
        .focusEffectDisabled()
        .animation(theme.motion.animation(.quick), value: isPressed)
    }
}
