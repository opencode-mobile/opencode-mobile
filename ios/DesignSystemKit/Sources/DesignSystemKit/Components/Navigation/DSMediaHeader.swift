import SwiftUI

/// `regular` is as tall as the page is wide, up to 400 units, `short` 56% and `tall` 125% of the width. None takes more than
/// 60% of the window, and in a wide one each is 320 tall.
public enum DSMediaHeaderHeight: String, CaseIterable, Sendable { case regular, short, tall }
public enum DSMediaHeaderTitlePlace: String, CaseIterable, Sendable { case over, under }

/// The first part of a page: a picture from side to side and up to the top of the screen, in place of a Top Bar. It is the
/// first thing in the content of a scrolling Screen Scaffold without a `topBar`.
///
/// The buttons stand on the picture. Once the page has moved it away, they stand in a Top Bar of the style with the title.
/// A title that takes too much of the picture, as with large text, moves under it.
public struct DSMediaHeader<Picture: View>: View {
    public typealias Height = DSMediaHeaderHeight
    public typealias TitlePlace = DSMediaHeaderTitlePlace
    private enum TitleAlign: String, CaseIterable { case start, center }
    private enum SubtitlePlace: String, CaseIterable { case below, above }
    private enum Foot: String, CaseIterable { case edge, page }
    private enum ActionGlyph: String, CaseIterable { case auto, iconMd, iconLg }

    private let title: String?
    private let subtitle: String?
    private let avatar: DSAvatar?
    private let height: Height
    private let titlePlace: TitlePlace
    private let leading: DSTopBar.Leading
    private let leadingLabel: String
    private let actions: [DSBarAction]
    private let look: DSMediaHeaderLook?
    private let tint: DSColorValue?
    private let isMarkedScrolled: Bool
    private let onLeading: () -> Void
    private let picture: Picture
    @State private var hasPassed = false
    @State private var barHeight: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin
    @Environment(\.dsPageMargin) private var pageMargin
    @Environment(\.dsPageRoom) private var room
    @Environment(\.dsHasSide) private var hasSide

    /// - Parameters:
    ///   - avatar: Before the title. With `under` it stands half over the picture's edge.
    ///   - leadingLabel: What VoiceOver reads for the button of `leading`.
    ///   - tint: A colour from the picture, for the mode the page is in. Where the style lets the picture run out into the page,
    ///     it runs out into this first, with as much of the page's own colour in it as the words need to be read.
    ///   - isScrolled: Shows the bar as it is once the picture has gone. In a Screen Scaffold it knows by itself.
    ///   - picture: Usually a `DSImage`. It fills the header, whatever its own ratio is, without corners or a line.
    public init(
        _ title: String? = nil,
        subtitle: String? = nil,
        avatar: DSAvatar? = nil,
        height: Height = .regular,
        titlePlace: TitlePlace = .over,
        leading: DSTopBar.Leading = .none,
        leadingLabel: String = "",
        actions: [DSBarAction] = [],
        tint: DSColorValue? = nil,
        look: DSMediaHeaderLook? = nil,
        isScrolled: Bool = false,
        onLeading: @escaping () -> Void = {},
        @ViewBuilder picture: () -> Picture
    ) {
        self.title = title
        self.subtitle = subtitle
        self.avatar = avatar
        self.height = height
        self.titlePlace = titlePlace
        self.leading = leading
        self.leadingLabel = leadingLabel
        self.actions = actions
        self.look = look
        self.tint = tint
        isMarkedScrolled = isScrolled
        self.onLeading = onLeading
        self.picture = picture()
    }

    public var body: some View {
        let style = theme.component("mediaHeader", look: look), radius = style.radius("pageRadius")
        let edge = margin ?? pageMargin ?? theme.component("screenScaffold").space("padX")
        let runsOut = radius == 0 && style.option("foot", as: Foot.self) == .page
        let ground = runsOut ? tint.map { theme.tinted($0, inks: [.init(role: .text), .init(role: .textMuted)], shaded: [.init(role: .text)]).color } : nil
        VStack(alignment: .leading, spacing: 0) {
            DSOverlaidPicture(
                padX: edge, padTop: (room?.top ?? 0) + theme.space.xs, padBottom: theme.space.lg + radius,
                topRow: leading == .none && actions.isEmpty ? 0 : theme.size.controlLg, outside: edge, pageRadius: radius,
                runsOut: runsOut, tint: ground,
                hasWords: titlePlace == .over && hasWords
            ) {
                DSMediaFrame(height: height, tallest: style.between("height") ?? DSMediaFrame.usualTallest, window: room?.window.height ?? 0, isWide: hasSide || (room?.window.width ?? 0) >= 600) {
                    Color.clear.overlay { picture.environment(\.dsIsCardMedia, true).environment(\.dsFillsFrame, true) }
                }
                .clipped()
                .onGeometryChange(for: Bool.self) { [barHeight] in $0.frame(in: .dsScreenScroll).maxY <= barHeight + 0.5 } action: { hasPassed = $0 }
            } words: { isOn in
                words(style, isOn: isOn).padding(.top, isOn ? 0 : theme.space.lg - theme.space.sm)
            }
            if titlePlace == .under, hasWords {
                words(style, isOn: false).padding(.top, avatar == nil ? theme.space.lg : 0).padding(.horizontal, edge)
            }
        }
        .modifier(DSBarOfMedia(isPinned: room != nil, bar: AnyView(bar)))
        .padding(.top, -((room?.top ?? 0) + (room?.padding ?? 0)))
        .padding(.horizontal, -(margin ?? 0))
        .accessibilityElement(children: .contain)
    }

    private var hasWords: Bool { title != nil || subtitle != nil || avatar != nil }
    private var isScrolled: Bool { isMarkedScrolled || room != nil && hasPassed }

    private func words(_ style: DSComponentStyle, isOn: Bool) -> some View {
        let isCentered = style.option("titleAlign", as: TitleAlign.self) == .center, isAbove = style.option("subtitlePlace", as: SubtitlePlace.self) == .above
        let small = subtitle.map { Text($0).dsTextStyle(style.text("subtitleText")).modifier(DSPictureInk(isMuted: !isOn)) }
        return VStack(alignment: isCentered ? .center : .leading, spacing: theme.space.sm) {
            if let avatar { DSHalfOver(isOn: titlePlace == .under) { avatar } }
            if isAbove { small }
            if let title { Text(title).dsTextStyle(style.text("titleText")).modifier(DSPictureInk(isMuted: false)).accessibilityAddTraits(.isHeader).accessibilitySortPriority(1) }
            if !isAbove { small }
        }
        .multilineTextAlignment(isCentered ? .center : .leading)
        .frame(maxWidth: .infinity, alignment: isCentered ? .center : .leading)
        .accessibilityElement(children: .contain)
    }

    private var bar: some View {
        var bar = DSTopBar(title, leading: leading, leadingLabel: leadingLabel, actions: actions, onLeading: onLeading)
        bar.media = isScrolled ? .scrolled : .onPicture
        bar.pictureGlyph = switch theme.component("mediaHeader", look: look).option("actionGlyph", as: ActionGlyph.self) {
        case .auto: .small
        case .iconMd: .medium
        case .iconLg: .large
        }
        return bar
            .modifier(DSOnPicture(isDark: true, isOn: !isScrolled))
            .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { barHeight = $0 }
            .dsAnimates(.quick, value: isScrolled)
    }
}

/// How tall a Media Header is on a page this wide.
struct DSMediaFrame: Layout {
    static let usualTallest: CGFloat = 400

    let height: DSMediaHeaderHeight
    /// Of `regular`.
    var tallest = usualTallest
    /// The height of the window, or 0 when it is not known.
    let window: CGFloat
    let isWide: Bool

    func length(_ width: CGFloat) -> CGFloat {
        let own: CGFloat = if isWide { 320 } else {
            switch height {
            case .regular: min(width, tallest)
            case .short: width * 0.56
            case .tall: width * 1.25
            }
        }
        return (window > 0 ? min(own, window * 0.6) : own).rounded()
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? 400
        return CGSize(width: width, height: length(width))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}

/// The bar goes to the Screen Scaffold around, which keeps it at the top. Without one it stands on the picture.
private struct DSBarOfMedia: ViewModifier {
    let isPinned: Bool
    let bar: AnyView

    func body(content: Content) -> some View {
        content
            .overlay(alignment: .top) { if !isPinned { bar.accessibilitySortPriority(1) } }
            .preference(key: DSPinnedBar.self, value: isPinned ? DSPinnedBar.Bar(view: bar) : nil)
    }
}

/// Stands half over what is above it.
private struct DSHalfOver: Layout {
    let isOn: Bool

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews.first?.sizeThatFits(.unspecified) ?? .zero
        return CGSize(width: size.width, height: isOn ? size.height / 2 : size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: CGPoint(x: bounds.minX, y: bounds.maxY), anchor: .bottomLeading, proposal: .unspecified)
    }
}
