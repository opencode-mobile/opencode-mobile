import SwiftUI

/// `dark` draws what stands on the picture in the theme's dark colours in light mode too.
public enum DSPictureOverlayMode: String, CaseIterable, Sendable { case dark, theme }
public enum DSPictureOverlayWordsPlace: String, CaseIterable, Sendable { case bottom, top }

/// A picture, usually a `DSImage`, with places on it. Each corner takes a Tag, a Badge, an Icon Button, a compact Button or an
/// Avatar, or a few of them. Buttons there get the look `onPicture` when they have none, and are never see-through.
///
/// `title` and `caption` stand on a shade. When they take too much of the picture, as with large text, they move under it.
/// With an `action` the picture and its words are one button, and what is in the corners is pressed by itself.
public struct DSPictureOverlay<Picture: View, TopStart: View, TopEnd: View, BottomStart: View, BottomEnd: View>: View {
    public typealias Mode = DSPictureOverlayMode
    public typealias WordsPlace = DSPictureOverlayWordsPlace
    private enum Shade: String, CaseIterable { case fade, block }

    private let mode: Mode
    private let wordsPlace: WordsPlace
    private let title: String?
    private let caption: String?
    private let indicator: DSPageIndicator?
    private let label: String?
    private let action: (() -> Void)?
    private let picture: Picture
    private let topStart: TopStart
    private let topEnd: TopEnd
    private let bottomStart: BottomStart
    private let bottomEnd: BottomEnd
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - picture: Sets the size and the corners. It keeps its own label for VoiceOver.
    ///   - indicator: Stands at the bottom, under the words there or on a pill.
    ///   - accessibilityLabel: What the picture shows, for the one button that an `action` makes of it.
    public init(
        mode: Mode = .dark,
        wordsPlace: WordsPlace = .bottom,
        title: String? = nil,
        caption: String? = nil,
        indicator: DSPageIndicator? = nil,
        accessibilityLabel: String? = nil,
        action: (() -> Void)? = nil,
        @ViewBuilder picture: () -> Picture,
        @ViewBuilder topStart: () -> TopStart = { EmptyView() },
        @ViewBuilder topEnd: () -> TopEnd = { EmptyView() },
        @ViewBuilder bottomStart: () -> BottomStart = { EmptyView() },
        @ViewBuilder bottomEnd: () -> BottomEnd = { EmptyView() }
    ) {
        self.mode = mode
        self.wordsPlace = wordsPlace
        self.title = title
        self.caption = caption
        self.indicator = indicator
        label = accessibilityLabel
        self.action = action
        self.picture = picture()
        self.topStart = topStart()
        self.topEnd = topEnd()
        self.bottomStart = bottomStart()
        self.bottomEnd = bottomEnd()
    }

    public var body: some View {
        let style = theme.component("pictureOverlay"), pad = style.space("pad")
        DSOverlaidPicture(
            isDark: mode == .dark, fades: style.option("shade", as: Shade.self) == .fade, wordsAtTop: wordsPlace == .top,
            padX: pad, padTop: pad, padBottom: pad, corners: [corner(topStart), corner(topEnd), corner(bottomStart), corner(bottomEnd)],
            hasWords: title != nil || caption != nil, indicator: indicator, name: [label, title, caption].compactMap(\.self).joined(separator: ", "), action: action
        ) {
            picture
        } words: { isOn in
            VStack(alignment: .leading, spacing: theme.space.xs) {
                if let title { Text(title).dsTextStyle(style.text("titleText")).modifier(DSPictureInk(isMuted: false)) }
                if let caption { Text(caption).dsTextStyle(style.text("captionText")).modifier(DSPictureInk(isMuted: !isOn)) }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
        }
    }

    private func corner(_ content: some View) -> AnyView? { content is EmptyView ? nil : AnyView(content) }
}

/// The colour of the words of a picture, in the theme of where they stand.
struct DSPictureInk: ViewModifier {
    let isMuted: Bool
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View { content.foregroundStyle(isMuted ? theme.colors.textMuted : theme.colors.text) }
}
