import SwiftUI

public enum DSCardEmphasis: String, CaseIterable, Sendable { case plain, raised, tonal }
public enum DSCardMedia: String, CaseIterable, Sendable { case none, top }
private enum DSCardLine: String, CaseIterable { case solid, dashed }

/// A block of related content. With an action the whole card is one button, and buttons in `actions`
/// stay buttons of their own; everything else in such a card is for display only.
public struct DSCard<Media: View, Content: View, Actions: View>: View {
    public typealias Emphasis = DSCardEmphasis

    private let title: String?
    private let text: String?
    private let emphasis: DSCardEmphasis
    private let media: DSCardMedia
    private let look: DSCardLook?
    private let action: (() -> Void)?
    private let mediaContent: Media
    private let content: Content
    private let actions: Actions
    @State private var isPressed = false
    @State private var isFocused = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsCarouselItem) private var carouselItem

    /// `mediaContent` shows when `media` is `top`; without it a placeholder does. `content` sits between
    /// the body and the actions. The actions share a row, or stack where the row does not fit.
    public init(
        _ title: String? = nil,
        body: String? = nil,
        emphasis: DSCardEmphasis = .plain,
        media: DSCardMedia = .none,
        look: DSCardLook? = nil,
        action: (() -> Void)? = nil,
        @ViewBuilder mediaContent: () -> Media = { EmptyView() },
        @ViewBuilder content: () -> Content = { EmptyView() },
        @ViewBuilder actions: () -> Actions = { EmptyView() }
    ) {
        self.title = title
        text = body
        self.emphasis = emphasis
        self.media = media
        self.look = look
        self.action = action
        self.mediaContent = mediaContent()
        self.content = content()
        self.actions = actions()
    }

    public var body: some View {
        let style = theme.component("card", look: look)
        let box = box(style)
        VStack(alignment: .leading, spacing: 0) {
            if media == .top { mediaArea(line: style.stroke("stroke")).allowsHitTesting(action == nil) }
            VStack(alignment: .leading, spacing: style.between("slotGap") ?? theme.space.sm) {
                if title != nil || text != nil {
                    VStack(alignment: .leading, spacing: theme.space.xs) {
                        if let title { DSText(title, role: .heading) }
                        if let text { DSText(text, tone: .muted) }
                    }
                    // A picture in the card takes what is left, and not a line of the words.
                    .fixedSize(horizontal: false, vertical: true)
                    .accessibilityHidden(action != nil)
                    .allowsHitTesting(action == nil)
                }
                if Content.self != EmptyView.self { content.allowsHitTesting(action == nil) }
                if Actions.self != EmptyView.self { actionRow.padding(.top, theme.space.xs) }
            }
            .padding(.horizontal, style.between("padX") ?? style.space("pad"))
            .padding(.vertical, style.between("padY") ?? style.space("pad"))
        }
        .environment(\.dsCarouselItem, carouselItem.map { _ in .own })
        // Its lines keep their height: rounded sizes could take one of them away.
        .fixedSize(horizontal: false, vertical: carouselItem == .equal)
        .frame(maxWidth: .infinity, maxHeight: carouselItem == .equal ? .infinity : nil, alignment: .topLeading)
        .background { if let action { hitArea(action) } }
        .environment(\.dsCardGround, box.fill.background)
        .modifier(DSBoxModifier(box: box, isPressed: isPressed || previewState == .pressed, hovers: action != nil))
        .dsFocusRing(radius: box.radius, isFocused: isFocused)
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .contain)
        .modifier(DSOutset(distance: style.space("outset")))
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        let fill: DSFill = switch emphasis {
        case .plain: style.fill("fill")
        case .raised: .raised
        case .tonal: .tonal
        }
        let isOnEdge = style.option("strokePlace") == "edge" && media == .none
        var box = DSBox(
            theme.grounds.fill(fill, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: emphasis == .raised ? style.elevation("elevation") : .none,
            clipsContent: !isOnEdge
        ).filledExactly
        box.hasLineOnEdge = isOnEdge
        box.isDashed = style.option("line", as: DSCardLine.self) == .dashed
        return box
    }

    /// Behind the content, so a button in `actions` is touched first.
    private func hitArea(_ action: @escaping () -> Void) -> some View {
        Button(action: action) { Color.clear }
            .buttonStyle(CardHitStyle(isPressed: $isPressed, isFocused: $isFocused))
            .accessibilityLabel([title, text].compactMap(\.self).joined(separator: ", "))
            .accessibilitySortPriority(1)
    }

    private var actionRow: some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: theme.space.sm) { actions }.dsTouchGap(horizontal: theme.space.sm)
            VStack(alignment: .leading, spacing: theme.space.sm) { actions }.dsTouchGap(vertical: theme.space.sm)
        }
    }

    private func mediaArea(line: CGFloat) -> some View {
        VStack(spacing: 0) {
            if Media.self == EmptyView.self { CardMediaPlaceholder() } else { mediaContent.environment(\.dsIsCardMedia, true).frame(maxWidth: .infinity).clipped() }
            if line > 0 { Rectangle().fill(theme.colors.border).frame(height: line).accessibilityHidden(true) }
        }
    }
}

private struct CardMediaPlaceholder: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Color.clear
            .aspectRatio(5 / 2, contentMode: .fit)
            .overlay { DSIcon(.image, size: .large) }
            .dsBox(DSBox(theme.fill(.tonal, tone: .accent), radius: theme.shape.none))
    }
}

/// Draws nothing and tells the card about press and focus, so the whole card reacts.
private struct CardHitStyle: ButtonStyle {
    @Binding var isPressed: Bool
    @Binding var isFocused: Bool

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) {
            CardHitBody(isPressed: $isPressed, isFocused: $isFocused, label: configuration.label, pressedNow: $0)
        }
    }
}

private struct CardHitBody<Label: View>: View {
    @Binding var isPressed: Bool
    @Binding var isFocused: Bool
    let label: Label
    let pressedNow: Bool
    @Environment(\.isFocused) private var focusedNow

    var body: some View {
        label
            .contentShape(Rectangle())
            .focusEffectDisabled()
            .onChange(of: pressedNow) { isPressed = pressedNow }
            .onChange(of: focusedNow) { isFocused = focusedNow }
    }
}
