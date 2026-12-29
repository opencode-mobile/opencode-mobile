import SwiftUI

/// A picture over its title, pressed as one. It takes its parent's width, such as a Carousel item or a Grid cell.
public struct DSMediaTile: View {
    public enum Shape: String, CaseIterable, Sendable { case square, wide, circle }
    /// The corner of the picture that the badge stands on. At `topStart` it stands out over both edges.
    public enum BadgePlace: String, CaseIterable, Sendable { case top, bottom, topStart }
    public enum Align: String, CaseIterable, Sendable { case start, center }
    private enum PictureHeight: String, CaseIterable { case auto, controlMd, controlLg }
    private enum TitleLines: String, CaseIterable { case one, two }

    private let source: DSImageSource
    private let title: String?
    private let caption: String?
    private let shape: Shape
    private let align: Align
    private let label: String?
    private let badge: (any DSPartBadge)?
    private let badgePlace: BadgePlace
    private let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsRowPicture) private var rowPicture
    @Environment(\.dynamicTypeSize) private var textSize

    /// VoiceOver reads the title and the caption, or `accessibilityLabel` in their place. A tile without words needs one.
    /// `badge` is a Badge or a Tag on the picture, and VoiceOver says its label last.
    public init(
        _ source: DSImageSource,
        title: String? = nil,
        caption: String? = nil,
        shape: Shape = .square,
        align: Align = .start,
        accessibilityLabel: String? = nil,
        badge: (any DSPartBadge)? = nil,
        badgePlace: BadgePlace = .top,
        action: @escaping () -> Void
    ) {
        self.source = source
        self.title = title
        self.caption = caption
        self.shape = shape
        self.align = align
        label = accessibilityLabel
        self.badge = badge
        self.badgePlace = badgePlace
        self.action = action
    }

    public var body: some View {
        let style = theme.component("mediaTile")
        Button(action: action) {
            if title != nil || caption != nil { words(style) }
        }
        .buttonStyle(DSMediaTileStyle(
            picture: picture(style), corner: corner(style), gap: title == nil && caption == nil ? nil : style.space("gap"),
            badge: badge, spot: DSBadgeSpot(
                kind: shape == .circle ? .edge(radius: corner(style)) : .inside(badgePlace == .topStart ? -theme.space.xs : theme.space.xs),
                place: badgePlace == .bottom ? .bottom : .top, isAtStart: badgePlace == .topStart
            )
        ))
        .accessibilityLabel(((label.map { [$0] } ?? [title, caption]) + [badge?.spokenBadge]).compactMap(\.self).joined(separator: ", "))
    }

    /// `full` would make a circle of any tile, so it counts as `lg`.
    private func corner(_ style: DSComponentStyle) -> CGFloat {
        if shape == .circle { return theme.shape.full }
        let corner = style.option("pictureRadius") == "full" ? theme.shape.lg : style.radius("pictureRadius")
        return rowPicture == nil ? corner : min(corner, theme.shape.sm)
    }

    private func picture(_ style: DSComponentStyle) -> DSImage {
        let height: CGFloat? = switch style.option("pictureHeight", as: PictureHeight.self) {
        case _ where shape != .wide: nil
        case .auto: nil
        case .controlMd: theme.size.controlMd
        case .controlLg: theme.size.controlLg
        }
        var picture = DSImage(source, fit: height == nil ? .cover : .contain, ratio: shape == .wide ? .wide : .square)
        picture.height = height
        picture.corners = corner(style)
        return picture
    }

    private func words(_ style: DSComponentStyle) -> some View {
        let isCut = !textSize.dsShowsAllWords
        let titleLines = style.option("titleLines", as: TitleLines.self) == .one ? 1 : 2
        return VStack(alignment: align == .center ? .center : .leading, spacing: 0) {
            if let title { DSWords(title, style.text("titleText")).dsTitleInk(style.text("titleText")).foregroundStyle(theme.colors.text).lineLimit(isCut ? titleLines : nil) }
            if let caption {
                DSWords(caption, style.text("captionText")).foregroundStyle(theme.colors.textMuted).lineLimit(isCut ? 2 : nil)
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
    let badge: (any DSPartBadge)?
    let spot: DSBadgeSpot

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) {
            DSMediaTileBody(picture: picture, corner: corner, gap: gap, badge: badge, spot: spot, words: configuration.label, isPressed: $0)
        }
    }
}

private struct DSMediaTileBody<Words: View>: View {
    let picture: DSImage
    let corner: CGFloat
    let gap: CGFloat?
    let badge: (any DSPartBadge)?
    let spot: DSBadgeSpot
    let words: Words
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        VStack(spacing: gap ?? 0) {
            picture.overlay {
                dsShape(corner).fill(theme.colors.text).modifier(DSTintStrength(strength: isPressed ? theme.flatPressOverlay : 0, limit: theme.flatPressOverlay)).dsAnimatesTint(isPressed).allowsHitTesting(false)
            }
            .dsHighlights(dsShape(corner), isOn: true)
            .dsBadge(badge, spot)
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
        .dsAnimates(.quick, value: isPressed)
    }
}
