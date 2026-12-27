import SwiftUI

/// One picture of an Image Viewer. VoiceOver reads its label, which is also its caption when it has none.
public struct DSViewerPicture {
    let source: DSImageSource
    let label: String
    let caption: String

    public init(_ source: DSImageSource, label: String, caption: String? = nil) {
        self.source = source
        self.label = label
        self.caption = caption ?? label
    }
}

/// The words of an Image Viewer that are read out.
public struct DSImageViewerLabels {
    let close, zoomIn, zoomOut, previous, next: String
    let position: (_ place: Int, _ count: Int) -> String

    /// `position` says a place in words, such as "2 of 6".
    public init(
        close: String, zoomIn: String, zoomOut: String, previous: String, next: String, position: @escaping (_ place: Int, _ count: Int) -> String
    ) {
        self.close = close
        self.zoomIn = zoomIn
        self.zoomOut = zoomOut
        self.previous = previous
        self.next = next
        self.position = position
    }
}

/// Pictures shown over the whole screen, one at a time, with zoom and paging. This is the open viewer; it fills the view it
/// is in, which has to clip it. Screens open one with `dsImageViewer(isPresented:)`.
///
/// A swipe turns the page, two fingers or a double tap zoom, a zoomed picture is dragged with one finger, a tap hides the
/// bars and dragging a whole picture down closes the viewer. The zoom button, the arrow keys, + - 0 and VoiceOver's
/// adjustable picture do the same without them.
public struct DSImageViewer: View {
    private enum Mode: String, CaseIterable { case dark, theme }
    private enum Position: String, CaseIterable { case count, indicator }

    private let title: String
    private let pictures: [DSViewerPicture]
    @Binding private var current: Int
    private let actions: [DSBarAction]
    private let labels: DSImageViewerLabels
    private let onDismiss: () -> Void
    @State private var zoom: DSViewerZoom
    /// The sizes of the whole pictures on the screen.
    @State private var sizes: [Int: CGSize] = [:]
    /// The zoom when two fingers came down.
    @State private var pinched: DSViewerZoom?
    /// What one finger is doing.
    @State private var drag: Drag?
    /// How far the row of pages is from its place, in the reading direction, and how far the picture is pulled down.
    @State private var slide: CGFloat = 0
    @State private var fall: CGFloat = 0
    @State private var areBarsHidden = false
    @State private var isHovered = false
    @State private var focusedBars: Set<Int> = []
    @State private var captionHeight: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsOverlayPhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver
    @Environment(\.accessibilitySwitchControlEnabled) private var hasSwitchControl
    @Environment(\.layoutDirection) private var layoutDirection

    private enum Drag { case turn, fall, move(from: CGSize), nothing }

    /// - Parameters:
    ///   - title: What VoiceOver calls the viewer. It does not show.
    ///   - current: The place of the picture that shows, from 0.
    ///   - actions: More icon buttons for the bar, after the zoom button.
    ///   - isZoomed: Whether it opens zoomed in.
    public init(
        _ title: String, pictures: [DSViewerPicture], current: Binding<Int>, actions: [DSBarAction] = [], labels: DSImageViewerLabels,
        isZoomed: Bool = false, onDismiss: @escaping () -> Void = {}
    ) {
        self.title = title
        self.pictures = pictures
        _current = current
        self.actions = actions
        self.labels = labels
        self.onDismiss = onDismiss
        _zoom = State(initialValue: DSViewerZoom(scale: isZoomed ? DSViewerZoom.twice : 1))
    }

    public var body: some View {
        let style = theme.component("imageViewer")
        let isDark = theme.isDark || style.option("mode", as: Mode.self) == .dark
        viewer(style)
            .dsTheme(style: theme.style, themeID: theme.colorTheme.id, dark: isDark)
            .transition(reducesMotion ? .identity : .opacity)
    }

    private func viewer(_ style: DSComponentStyle) -> some View {
        GeometryReader { area in
            let insets = area.safeAreaInsets
            let screen = CGSize(width: area.size.width + insets.leading + insets.trailing, height: area.size.height + insets.top + insets.bottom)
            if phase != .hidden {
                DSViewerGround {
                    // Up to the edges of the screen, while the bars keep to the safe area.
                    Color.clear.overlay { pages(screen).offset(x: 0, y: (insets.bottom - insets.top) / 2) }
                    sideButtons
                    VStack(spacing: 0) {
                        bar
                        Spacer(minLength: 0)
                        foot(style)
                    }
                    .opacity(showsBars ? 1 : 0.001)
                    .allowsHitTesting(showsBars)
                    .dsAnimates(.quick, value: showsBars)
                }
                // Two fingers far apart may come down on the bars.
                .simultaneousGesture(magnifying(screen, about: CGPoint(
                    x: area.size.width / 2, y: (area.size.height + insets.bottom - insets.top) / 2
                )))
                .onHover { isHovered = $0 }
                .dsKeys(keys(screen))
                .accessibilityElement(children: .contain)
                .accessibilityLabel(title)
                .accessibilityAction(.escape, onDismiss)
            }
        }
    }

    /// Focus on one of their buttons brings them back, and VoiceOver and Switch Control always find them.
    private var showsBars: Bool { !areBarsHidden || !focusedBars.isEmpty || hasVoiceOver || hasSwitchControl }

    // MARK: Bars

    private var bar: some View {
        DSTopBar(leading: .close, leadingLabel: labels.close, actions: [
            DSBarAction(zoom.isZoomed ? .zoomOut : .zoomIn, label: zoom.isZoomed ? labels.zoomOut : labels.zoomIn) {
                animate { zoom = DSViewerZoom(scale: zoom.isZoomed ? 1 : DSViewerZoom.twice) }
            },
        ] + actions, onLeading: onDismiss)
            .dsKeyboardFocus { watch(0, $0) }
            .modifier(DSViewerBar(edges: .top))
    }

    @ViewBuilder private func foot(_ style: DSComponentStyle) -> some View {
        let caption = pictures.indices.contains(current) ? pictures[current].caption : ""
        VStack(spacing: theme.space.sm) {
            if !caption.isEmpty {
                DSHug(maxHeight: captionHeight, fillsWidth: true) {
                    ScrollView {
                        DSText(caption, role: .caption).multilineTextAlignment(.center).frame(maxWidth: .infinity)
                    }
                    .scrollBounceBehavior(.basedOnSize)
                }
                .background {
                    Text(verbatim: "\n\n\n\n").dsTextStyle(theme.type.caption).fixedSize().hidden().accessibilityHidden(true)
                        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { captionHeight = $0 }
                }
                // The picture already says its label.
                .accessibilityHidden(caption == pictures[current].label)
            }
            if pictures.count > 1 {
                switch style.option("position", as: Position.self) {
                case .count:
                    DSText("\(current + 1) / \(pictures.count)", role: .labelSmall).monospacedDigit()
                        .environment(\.layoutDirection, .leftToRight).accessibilityHidden(true)
                case .indicator:
                    DSPageIndicator(count: pictures.count, current: current + 1, accessibilityLabel: "").accessibilityHidden(true)
                }
            }
        }
        .padding(.vertical, theme.space.md)
        .padding(.horizontal, theme.space.screen)
        .frame(maxWidth: .infinity)
        .modifier(DSViewerBar(edges: .bottom))
    }

    /// For a pointer. A finger swipes, and a keyboard has its arrows.
    @ViewBuilder private var sideButtons: some View {
        if isHovered, showsBars, !zoom.isZoomed, pictures.count > 1 {
            HStack {
                DSIconButton(.chevronLeft, accessibilityLabel: labels.previous) { turn(to: current - 1) }
                    .opacity(current == 0 ? 0 : 1).disabled(current == 0)
                Spacer(minLength: 0)
                DSIconButton(.chevronRight, accessibilityLabel: labels.next) { turn(to: current + 1) }
                    .opacity(current == pictures.count - 1 ? 0 : 1).disabled(current == pictures.count - 1)
            }
            .padding(.horizontal, theme.space.md)
            .frame(maxHeight: .infinity)
            // VoiceOver turns the page on the picture.
            .accessibilityHidden(true)
        }
    }

    private func watch(_ part: Int, _ hasFocus: Bool) {
        if hasFocus { focusedBars.insert(part) } else { focusedBars.remove(part) }
    }

    // MARK: Pictures

    private func pages(_ screen: CGSize) -> some View {
        ZStack {
            // Only the neighbours, which a swipe brings in.
            ForEach(pictures.indices.filter { abs($0 - current) <= 1 }, id: \.self) { index in
                let isCurrent = index == current
                let x = CGFloat(index - current) * screen.width + slide
                DSViewerPage(source: pictures[index].source, screen: screen) { sizes[index] = $0 }
                    .scaleEffect(isCurrent ? zoom.scale : 1)
                    .offset(isCurrent ? zoom.offset : .zero)
                    .offset(x: layoutDirection == .rightToLeft ? -x : x, y: isCurrent ? fall : 0)
                    .accessibilityHidden(true)
            }
        }
        .frame(width: screen.width, height: screen.height)
        .contentShape(Rectangle())
        .gesture(taps(screen))
        .simultaneousGesture(dragging(screen))
        .dsTakesSideDrags()
        .accessibilityElement(children: .ignore)
        .accessibilityLabel(pictures.indices.contains(current) ? pictures[current].label : "")
        .accessibilityValue(pictures.count > 1 ? labels.position(current + 1, pictures.count) : "")
        .accessibilityAddTraits(.isImage)
        .accessibilityAdjustableAction { direction in
            let step = direction == .increment ? 1 : -1
            // Full Keyboard Access makes this of the arrows, which move a zoomed picture.
            if zoom.isZoomed, !hasVoiceOver { shift(x: CGFloat(step), y: 0, screen) } else { turn(by: step) }
        }
        .accessibilityZoomAction { action in
            animate { zoom = zoom.zoomed(by: action.direction == .zoomIn ? 1.5 : 1 / 1.5, about: .zero, in: frame(screen)) }
        }
        .onChange(of: current) { zoom = DSViewerZoom() }
        // The finger, the places and the offsets all count from the left. Only the order of the pages is mirrored, above.
        .environment(\.layoutDirection, .leftToRight)
    }

    private func frame(_ screen: CGSize) -> DSViewerZoom.Frame { DSViewerZoom.Frame(screen: screen, picture: sizes[current] ?? screen) }

    private func animate(_ change: () -> Void) { withAnimation(reducesMotion ? nil : theme.motion.animation(.standard), change) }

    /// For a key and for VoiceOver.
    private func turn(by step: Int) { turn(to: current + step, isAtOnce: true) }

    private func turn(to index: Int, isAtOnce: Bool = false) {
        let turn = {
            slide = 0
            guard pictures.indices.contains(index) else { return }
            zoom = DSViewerZoom()
            current = index
        }
        if isAtOnce { turn() } else { animate(turn) }
    }

    // MARK: Gestures

    private func taps(_ screen: CGSize) -> some Gesture {
        SpatialTapGesture(count: 2)
            .onEnded { tap in
                let place = CGPoint(x: tap.location.x - screen.width / 2, y: tap.location.y - screen.height / 2)
                animate { zoom = zoom.isZoomed ? DSViewerZoom() : zoom.zoomed(by: DSViewerZoom.twice, about: place, in: frame(screen)) }
            }
            .exclusively(before: TapGesture().onEnded { if !hasVoiceOver { areBarsHidden.toggle() } })
    }

    private func magnifying(_ screen: CGSize, about middle: CGPoint) -> some Gesture {
        MagnifyGesture()
            .onChanged { pinch in
                let start = pinched ?? zoom
                if pinched == nil {
                    pinched = start
                    slide = 0
                    fall = 0
                }
                let place = CGPoint(x: pinch.startLocation.x - middle.x, y: pinch.startLocation.y - middle.y)
                zoom = start.zoomed(by: pinch.magnification, about: place, in: frame(screen))
            }
            .onEnded { _ in pinched = nil }
    }

    private func dragging(_ screen: CGSize) -> some Gesture {
        let flip: CGFloat = layoutDirection == .rightToLeft ? -1 : 1
        return DragGesture(minimumDistance: 10)
            .onChanged { value in
                // Two fingers zoom. What the first of them did before does not count.
                guard pinched == nil else { return drag = .nothing }
                let moved = value.translation
                if drag == nil {
                    drag = zoom.isZoomed ? .move(from: zoom.offset) : abs(moved.width) > abs(moved.height) ? .turn : moved.height > 0 ? .fall : .nothing
                }
                switch drag {
                case let .move(start): zoom = zoom.moved(to: CGSize(width: start.width + moved.width, height: start.height + moved.height), in: frame(screen))
                case .turn:
                    let x = moved.width * flip
                    // There is nothing past the first and the last.
                    slide = pictures.indices.contains(current + (x < 0 ? 1 : -1)) ? x : x / 4
                case .fall: fall = max(0, moved.height)
                case .nothing, nil: break
                }
            }
            .onEnded { value in
                defer { drag = nil }
                switch drag {
                case .turn:
                    let x = value.translation.width * flip, thrown = value.predictedEndTranslation.width * flip
                    let isFar = abs(x) > screen.width / 5 || abs(thrown) > screen.width / 2 && thrown * x > 0
                    turn(to: isFar ? current + (x < 0 ? 1 : -1) : current)
                case .fall:
                    if value.translation.height > screen.height / 4 { onDismiss() } else { animate { fall = 0 } }
                case .move, .nothing, nil: break
                }
            }
    }

    // MARK: Keyboard

    /// Shows more of a zoomed picture on that side.
    private func shift(x: CGFloat, y: CGFloat, _ screen: CGSize) {
        let to = CGSize(width: zoom.offset.width - x * screen.width / 4, height: zoom.offset.height - y * screen.height / 4)
        animate { zoom = zoom.moved(to: to, in: frame(screen)) }
    }

    private func keys(_ screen: CGSize) -> [DSKey] {
        guard phase != .still else { return [] }
        let ahead = layoutDirection == .rightToLeft ? -1 : 1
        func arrow(_ key: KeyEquivalent, x: CGFloat, y: CGFloat) -> DSKey {
            DSKey(key) {
                if zoom.isZoomed {
                    shift(x: x, y: y, screen)
                } else if x != 0 {
                    turn(by: Int(x) * ahead)
                }
            }
        }
        let larger = { animate { zoom = zoom.zoomed(by: zoom.isZoomed ? 1.5 : DSViewerZoom.twice, about: .zero, in: frame(screen)) } }
        let whole = { animate { zoom = DSViewerZoom() } }
        return [
            arrow(.leftArrow, x: -1, y: 0), arrow(.rightArrow, x: 1, y: 0), arrow(.upArrow, x: 0, y: -1), arrow(.downArrow, x: 0, y: 1),
            DSKey(.home) { turn(to: 0, isAtOnce: true) }, DSKey(.end) { turn(to: pictures.count - 1, isAtOnce: true) },
            DSKey("+", action: larger), DSKey("+", modifiers: .shift, action: larger), DSKey("=", action: larger),
            DSKey("-", action: whole), DSKey("0", action: whole), DSKey(.escape, action: onDismiss),
        ]
    }
}

public extension View {
    /// Opens an Image Viewer over the window. Its close button, Escape and dragging a picture down close it.
    func dsImageViewer(
        isPresented: Binding<Bool>, title: String, pictures: [DSViewerPicture], current: Binding<Int>, actions: [DSBarAction] = [],
        labels: DSImageViewerLabels
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .standard, isInstantWhenReduced: true) {
            DSImageViewer(title, pictures: pictures, current: current, actions: actions, labels: labels) { isPresented.wrappedValue = false }
        })
    }
}

/// How large a picture is drawn and how far it is from the middle of the screen.
struct DSViewerZoom: Equatable {
    struct Frame {
        let screen: CGSize
        /// The size of the whole picture on it.
        let picture: CGSize
    }

    static let most: CGFloat = 4
    /// What a double tap and the zoom button zoom to.
    static let twice: CGFloat = 2.5

    var scale: CGFloat = 1
    var offset = CGSize.zero

    var isZoomed: Bool { scale > 1.001 }

    /// Zooms on a point, measured from the middle of the screen, and keeps the picture under it.
    func zoomed(by factor: CGFloat, about place: CGPoint, in frame: Frame) -> DSViewerZoom {
        let to = min(Self.most, max(1, scale * factor)), by = to / scale
        return DSViewerZoom(scale: to, offset: offset)
            .moved(to: CGSize(width: place.x - (place.x - offset.width) * by, height: place.y - (place.y - offset.height) * by), in: frame)
    }

    /// No further than the picture's own edges: what is as small as the screen stays in its middle.
    func moved(to offset: CGSize, in frame: Frame) -> DSViewerZoom {
        let room = CGSize(
            width: max(0, (frame.picture.width * scale - frame.screen.width) / 2),
            height: max(0, (frame.picture.height * scale - frame.screen.height) / 2)
        )
        return DSViewerZoom(scale: scale, offset: CGSize(
            width: min(room.width, max(-room.width, offset.width)), height: min(room.height, max(-room.height, offset.height))
        ))
    }
}

private struct DSViewerPage: View {
    let source: DSImageSource
    let screen: CGSize
    /// Gets the size of the whole picture.
    let onSize: (CGSize) -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSImageLoader(source: source) { phase in
            switch phase {
            case let .loaded(image):
                image.resizable().scaledToFit()
                    .onGeometryChange(for: CGSize.self) { $0.size } action: { onSize($0) }
            case .loading: DSPulse { DSIcon(.image, size: .large, tone: .muted) }
            case .failed: DSIcon(.warning, size: .large, tone: .danger)
            }
        }
        .frame(width: screen.width, height: screen.height)
    }
}

/// The page colour under everything, up to the edges of the screen.
private struct DSViewerGround<Content: View>: View {
    @ViewBuilder let content: Content
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ZStack { content }
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background { theme.colors.bg.ignoresSafeArea() }
    }
}

/// A bar that lies over the picture.
private struct DSViewerBar: ViewModifier {
    let edges: Edge.Set
    @Environment(\.dsTheme) private var theme

    private static let strength = 0.72

    func body(content: Content) -> some View {
        content
            .environment(\.dsTheme, theme.overriding("topBar", ["fill": "transparent"]))
            .environment(\.dsScreenIsScrolled, false)
            .background { theme.colors.bg.opacity(Self.strength).ignoresSafeArea(edges: edges.union(.horizontal)) }
    }
}
