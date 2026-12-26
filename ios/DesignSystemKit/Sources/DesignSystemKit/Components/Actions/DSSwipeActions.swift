import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

public enum DSSwipeActionsEdge: String, CaseIterable, Sendable { case trailing, leading }
public enum DSSwipeActionsTone: String, CaseIterable, Sendable { case neutral, accent, success, warning, danger }

/// One action under a row. One that destroys something offers Undo or asks first: a long swipe is easy to do by mistake.
public struct DSSwipeAction {
    let glyph: DSGlyph
    let label: String
    let tone: DSSwipeActionsTone
    let action: () -> Void

    public init(_ glyph: DSGlyph, label: String, tone: DSSwipeActionsTone = .neutral, action: @escaping () -> Void) {
        self.glyph = glyph
        self.label = label
        self.tone = tone
        self.action = action
    }
}

/// Actions under a row, which slides off them when it is swiped sideways. In a List Group it is a row itself, with a List
/// Item in it.
///
/// VoiceOver finds every action as a custom action of the row. With a keyboard they follow the row, and focus on one opens
/// it. One row is open at a time; a press anywhere else, a scroll and a tap on the row close it.
public struct DSSwipeActions<Row: View>: View {
    public typealias Edge = DSSwipeActionsEdge
    public typealias Tone = DSSwipeActionsTone

    private let leading: [DSSwipeAction]
    private let trailing: [DSSwipeAction]
    private let fullSwipe: Bool
    private let external: Binding<Edge?>?
    private let row: Row
    @State private var ownRevealed: Edge?
    /// How far the row is from its place in the reading direction, while a finger moves it. Over 0 shows the leading actions.
    @State private var drag: CGFloat?
    /// The edge whose outermost action a long swipe has just done.
    @State private var committed: Edge?
    @State private var width: CGFloat = 0
    @State private var reach: CGFloat = 0
    /// The width of the actions of an edge, with their labels and without.
    @State private var natural: [Edge: CGFloat] = [:]
    @State private var bare: [Edge: CGFloat] = [:]
    /// The action the keyboard is on.
    @State private var focused: FocusedAction?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsScreenColor) private var screenColor
    @Environment(\.dsRowGround) private var rowGround
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.dsSwipeStaysOpen) private var staysOpen

    private struct FocusedAction: Equatable {
        let edge: Edge
        let index: Int
    }

    /// - Parameters:
    ///   - leading: From the row's outer edge inwards.
    ///   - trailing: From the row outwards, so the last one is at its edge.
    ///   - fullSwipe: Whether a long swipe does the outermost action.
    ///   - revealed: Which side is open, for a screen that opens one itself.
    public init(
        leading: [DSSwipeAction] = [], trailing: [DSSwipeAction] = [], fullSwipe: Bool = false, revealed: Binding<Edge?>? = nil,
        @ViewBuilder row: () -> Row
    ) {
        self.leading = leading
        self.trailing = trailing
        self.fullSwipe = fullSwipe
        external = revealed
        self.row = row()
    }

    public var body: some View {
        let style = theme.component("swipeActions")
        let x = position, shown: Edge? = x == 0 ? nil : x > 0 ? .leading : .trailing
        let radius = style.radius("radius")
        // The keyboard and VoiceOver go through them in this order. A sort priority would count for the whole page.
        DSSwipeStack(shift: x) {
            row
                .environment(\.dsSpokenActions, Set((leading + trailing).map(\.label)))
                .accessibilityActions { ForEach(Array((leading + trailing).enumerated()), id: \.offset) { Button($1.label, action: $1.action) } }
                .onPreferenceChange(DSRowReach.self) { reach in Task { @MainActor in self.reach = reach } }
                .overlay {
                    // A tap on an open row only closes it.
                    if revealed != nil { Color.clear.contentShape(Rectangle()).onTapGesture { reveal(nil) }.accessibilityHidden(true) }
                }
                .padding(.horizontal, reach)
                .background {
                    if let shown {
                        DSBoxShape(radius: radius, squareEdges: shown == .leading ? .trailing : .leading).fill(rowGround ?? screenColor ?? theme.colors.bg)
                    }
                }
                .zIndex(1)
            side(.leading, style, x: x, isShown: shown == .leading)
            side(.trailing, style, x: x, isShown: shown == .trailing)
        }
        .mask { DSSwipeClip(isOn: shown != nil) }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        .modifier(DSSwipeGesture(onMove: move, onEnd: release, onCancel: { settle(at: revealed) }))
        .modifier(DSSwipeCloser(isOpen: revealed != nil && previewState != .committed && !staysOpen, isFocused: focused != nil) { reveal(nil) })
        .dsKeys([DSKey(.escape) { reveal(nil) }], isOn: revealed != nil && focused != nil)
        .padding(.horizontal, -reach)
        .accessibilityElement(children: .contain)
        .preference(key: DSRowReach.self, value: reach)
    }

    // MARK: Actions

    private func actions(_ edge: Edge) -> [DSSwipeAction] { edge == .leading ? leading : trailing }

    @ViewBuilder private func side(_ edge: Edge, _ style: DSComponentStyle, x: CGFloat, isShown: Bool) -> some View {
        let list = actions(edge)
        if !list.isEmpty {
            let radius = style.radius("radius"), isCommitted = committed == edge || isPastFull(x) && isShown
            DSSwipeSide(
                edge: edge, out: isShown ? abs(x) : 0, tuck: radius, outermost: isCommitted ? edge == .leading ? 0 : list.count - 1 : nil
            ) {
                ForEach(list.indices, id: \.self) { index in
                    let isInner = isCommitted || index == (edge == .leading ? list.count - 1 : 0)
                    action(list[index], isBare: isBare(edge), tuck: isInner ? radius : 0, edge: edge, style)
                        .dsKeyboardFocus { focusChanged(to: $0, at: FocusedAction(edge: edge, index: index)) }
                }
            }
            .clipShape(DSBoxShape(radius: radius, squareEdges: edge == .leading ? .trailing : .leading))
            // Not drawn under a closed row, but there for the keyboard. VoiceOver has the row's own actions instead.
            .opacity(isShown ? 1 : 0.001)
            .allowsHitTesting(isShown)
            .accessibilityHidden(hasVoiceOver && !isShown)
            .background { measures(edge, list, style) }
        }
    }

    /// Focus on an action opens its side, and moving on closes it. Of two actions either can hear of a move first.
    private func focusChanged(to hasFocus: Bool, at place: FocusedAction) {
        if hasFocus {
            focused = place
            if revealed != place.edge { reveal(place.edge) }
        } else if focused == place {
            focused = nil
            reveal(nil)
        }
    }

    private func action(_ item: DSSwipeAction, isBare: Bool, tuck: CGFloat, edge: Edge, _ style: DSComponentStyle) -> some View {
        Button {
            item.action()
            reveal(nil)
        } label: {
            DSSwipeActionFace(action: item, isBare: isBare)
                .padding(edge == .leading ? .trailing : .leading, tuck)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
        }
        .buttonStyle(DSInsetPressableStyle(box: DSBox(fill(item.tone, style), radius: 0, clipsContent: true)))
        .dsPreviewState(nil)
        .accessibilityLabel(item.label)
    }

    private func fill(_ tone: Tone, _ style: DSComponentStyle) -> DSFillStyle {
        switch tone {
        case .neutral: theme.fill(.sunken)
        case .accent: theme.fill(style.fill("fill"), tone: .accent)
        case .success: theme.fill(style.fill("fill"), tone: .success)
        case .warning: theme.fill(style.fill("fill"), tone: .warning)
        case .danger: theme.fill(style.fill("fill"), tone: .danger)
        }
    }

    /// How wide the actions are at their own size. Nothing of this shows.
    private func measures(_ edge: Edge, _ list: [DSSwipeAction], _ style: DSComponentStyle) -> some View {
        ZStack {
            ForEach([false, true], id: \.self) { isBare in
                HStack(spacing: 0) { ForEach(list.indices, id: \.self) { DSSwipeActionFace(action: list[$0], isBare: isBare) } }
                    .fixedSize()
                    .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { if isBare { bare[edge] = $0 } else { natural[edge] = $0 } }
            }
        }
        .hidden()
        .accessibilityHidden(true)
    }

    private func isBare(_ edge: Edge) -> Bool { (natural[edge] ?? 0) > width * DSSwipe.largestShare }

    private func room(_ edge: Edge) -> CGFloat { min(isBare(edge) ? bare[edge] ?? 0 : natural[edge] ?? 0, width * DSSwipe.largestShare) }

    // MARK: Moving

    private var revealed: Edge? { external?.wrappedValue ?? ownRevealed }

    private var position: CGFloat {
        if let drag { return drag }
        if let edge = committed { return edge == .leading ? width : -width }
        if previewState == .committed { return leading.isEmpty ? -width : width }
        return rest(revealed)
    }

    /// Where the row rests with `edge` open.
    private func rest(_ edge: Edge?) -> CGFloat {
        guard let edge, !actions(edge).isEmpty else { return 0 }
        return edge == .leading ? room(edge) : -room(edge)
    }

    private func isPastFull(_ x: CGFloat) -> Bool { fullSwipe && drag != nil && abs(x) > width * DSSwipe.fullShare || previewState == .committed }

    private func reveal(_ edge: Edge?) {
        settle(at: edge)
    }

    private func settle(at edge: Edge?) {
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) {
            drag = nil
            committed = nil
            if let external { external.wrappedValue = edge } else { ownRevealed = edge }
        }
    }

    private func move(by distance: CGFloat) {
        let to = rest(revealed) + distance, edge: Edge = to > 0 ? .leading : .trailing
        guard !actions(edge).isEmpty else { return drag = 0 }
        drag = fullSwipe ? to : DSSwipe.resisted(to, past: room(edge))
    }

    private func release(after distance: CGFloat, speed: CGFloat) {
        let to = drag ?? 0, edge: Edge = to > 0 ? .leading : .trailing
        guard to != 0 else { return settle(at: nil) }
        switch DSSwipe.end(at: to, from: rest(revealed), room: room(edge), width: width, speed: speed, isFull: fullSwipe) {
        case .open: settle(at: edge)
        case .close: settle(at: nil)
        case .commit: commit(edge)
        }
    }

    private func commit(_ edge: Edge) {
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) {
            drag = nil
            committed = edge
        } completion: {
            let list = actions(edge)
            (edge == .leading ? list.first : list.last)?.action()
            // The row comes back, unless the action took it away.
            settle(at: nil)
        }
    }
}

/// What the end of a swipe does. Distances run in the reading direction.
enum DSSwipe {
    enum End { case open, close, commit }

    /// Of the row: more than this does the outermost action.
    static let fullShare: CGFloat = 0.6
    /// Of the row: wider actions lose their labels.
    static let largestShare: CGFloat = 0.7
    /// Units a second.
    static let quick: CGFloat = 500

    static func end(at x: CGFloat, from start: CGFloat, room: CGFloat, width: CGFloat, speed: CGFloat, isFull: Bool) -> End {
        if isFull, abs(x) > width * fullShare { return .commit }
        let isQuick = speed > quick
        // Further open, or back towards its place.
        if abs(x) > abs(start) || x * start < 0 { return abs(x) > room / 2 || isQuick ? .open : .close }
        return abs(x) > room / 2 && !isQuick ? .open : .close
    }

    static func resisted(_ x: CGFloat, past room: CGFloat) -> CGFloat {
        abs(x) <= room ? x : (x < 0 ? -1 : 1) * (room + (abs(x) - room) / 8)
    }
}

/// The glyph and the label of an action with the room round them.
private struct DSSwipeActionFace: View {
    private enum Label: String, CaseIterable { case below, beside, hidden }

    let action: DSSwipeAction
    let isBare: Bool
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let style = theme.component("swipeActions")
        let label = style.option("label", as: Label.self), text = style.text("text")
        let words = Text(action.label).dsTextStyle(text).lineLimit(1).fixedSize()
        Group {
            if isBare || label == .hidden {
                DSIcon(action.glyph)
            } else if label == .below {
                VStack(spacing: theme.space.xxs) {
                    DSIcon(action.glyph)
                    words
                }
            } else {
                HStack(spacing: theme.space.sm) {
                    DSIcon(action.glyph)
                    words
                }
            }
        }
        .padding(.horizontal, label == .beside ? theme.space.xl : theme.space.md)
        .padding(.vertical, theme.space.xs)
        .frame(minWidth: theme.size.touch * 1.5)
    }
}

/// The actions of one side at their own widths from the row's outer edge. They do not move with the row. When it goes
/// further than they are wide they share what is more, and `outermost` takes all of it.
private struct DSSwipeSide: Layout {
    let edge: DSSwipeActionsEdge
    /// How far the row has gone.
    var out: CGFloat
    /// How far the action next to the row reaches under its rounded corners.
    let tuck: CGFloat
    let outermost: Int?

    var animatableData: CGFloat {
        get { out }
        set { out = newValue }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var widths = subviews.map { $0.sizeThatFits(.unspecified).width }
        let more = out + tuck - widths.reduce(0, +)
        if let outermost {
            for index in widths.indices { widths[index] = index == outermost ? out + tuck : 0 }
        } else if more > 0 {
            for index in widths.indices { widths[index] += more / CGFloat(widths.count) }
        }
        var x = edge == .leading ? bounds.minX : bounds.maxX - widths.reduce(0, +)
        for (view, width) in zip(subviews, widths) {
            view.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: bounds.height))
            x += width
        }
    }
}

/// Cuts an open row at its own bounds, with the corners of a block it is the first or last row of.
private struct DSSwipeClip: View {
    let isOn: Bool

    var body: some View {
        if isOn {
            DSRowCornerReader(freeRadius: 0) { UnevenRoundedRectangle(cornerRadii: $0, style: .continuous) }
        } else {
            // Far enough out for a focus ring.
            Color.black.padding(-1000)
        }
    }
}

public extension View {
    /// Keeps the rows in this view open when something else is pressed and when the page scrolls. For a page that shows
    /// several open rows as samples; in an app a row closes.
    func dsSwipeStaysOpen() -> some View { environment(\.dsSwipeStaysOpen, true) }
}

extension EnvironmentValues {
    @Entry var dsSwipeStaysOpen = false
    /// The colour a row of a List Group stands on. Nil on the page itself.
    @Entry var dsRowGround: Color?
}

/// Lays the actions under the row, at its size, and moves the row off them.
private struct DSSwipeStack: Layout {
    /// In the reading direction.
    var shift: CGFloat

    var animatableData: CGFloat {
        get { shift }
        set { shift = newValue }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { subviews.first?.sizeThatFits(proposal) ?? .zero }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (index, view) in subviews.enumerated() {
            let isRow = index == 0
            view.place(at: CGPoint(x: bounds.minX + (isRow ? shift : 0), y: bounds.minY), proposal: isRow ? proposal : ProposedViewSize(bounds.size))
        }
    }
}

// MARK: Gesture

/// Follows a finger that moves sideways, in the reading direction. One that moves up or down is left to the page.
private struct DSSwipeGesture: ViewModifier {
    let onMove: (_ distance: CGFloat) -> Void
    /// Gets the distance and the average speed in units a second.
    let onEnd: (_ distance: CGFloat, _ speed: CGFloat) -> Void
    let onCancel: () -> Void
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.isEnabled) private var isEnabled

    func body(content: Content) -> some View {
        #if os(iOS)
            content.background {
                DSSwipeProbe(sign: layoutDirection == .rightToLeft ? -1 : 1, isOn: isEnabled, onMove: onMove, onEnd: onEnd, onCancel: onCancel)
                    .accessibilityHidden(true)
            }
        #else
            content
        #endif
    }
}

#if os(iOS)
    /// Puts a pan on the scroll view around, as the scroll view's own is. Beside a SwiftUI gesture the row's button takes
    /// the finger as often as not; one on the view around takes it from the button.
    private struct DSSwipeProbe: UIViewRepresentable {
        let sign: CGFloat
        let isOn: Bool
        let onMove: (CGFloat) -> Void
        let onEnd: (CGFloat, CGFloat) -> Void
        let onCancel: () -> Void

        func makeUIView(context _: Context) -> Probe { Probe() }

        func updateUIView(_ probe: Probe, context _: Context) {
            probe.parent = self
            probe.pan.isEnabled = isOn
        }

        final class Probe: UIView, UIGestureRecognizerDelegate {
            var parent: DSSwipeProbe?
            let pan = Pan()

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                pan.view?.removeGestureRecognizer(pan)
                guard window != nil else { return }
                pan.maximumNumberOfTouches = 1
                pan.delegate = self
                pan.removeTarget(self, action: nil)
                pan.addTarget(self, action: #selector(panned))
                let around = sequence(first: superview, next: { $0?.superview }).first { $0 is UIScrollView } as? UIView
                let page = sequence(first: self as UIResponder, next: \.next).first { $0 is UIViewController } as? UIViewController
                (around ?? page?.view)?.addGestureRecognizer(pan)
            }

            override func willMove(toWindow window: UIWindow?) {
                super.willMove(toWindow: window)
                if window == nil { pan.view?.removeGestureRecognizer(pan) }
            }

            @objc private func panned() {
                guard let parent else { return }
                let distance = pan.distance * parent.sign
                switch pan.state {
                case .began, .changed: parent.onMove(distance)
                case .ended: parent.onEnd(distance, pan.averageSpeed)
                default: parent.onCancel()
                }
            }

            func gestureRecognizer(_: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool { bounds.contains(touch.location(in: self)) }

            override func gestureRecognizerShouldBegin(_ recognizer: UIGestureRecognizer) -> Bool {
                guard recognizer === pan else { return super.gestureRecognizerShouldBegin(recognizer) }
                // Its own translation leaves out what the finger did before, and may still be nothing.
                return abs(pan.moved.width) > abs(pan.moved.height)
            }

            // The page scrolls as soon as the finger has gone up or down.
            func gestureRecognizer(_: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
                other === (pan.view as? UIScrollView)?.panGestureRecognizer
            }
        }

        /// Knows when and where the finger came down, which is before the pan begins.
        final class Pan: UIPanGestureRecognizer {
            private var start: (place: CGPoint, time: TimeInterval)?
            private var last: TimeInterval = 0

            var moved: CGSize {
                guard let start else { return .zero }
                let place = location(in: view?.window)
                return CGSize(width: place.x - start.place.x, height: place.y - start.place.y)
            }

            var distance: CGFloat { moved.width }
            var averageSpeed: CGFloat { start.map { abs(distance) / max(0.001, last - $0.time) } ?? 0 }

            override func touchesBegan(_ touches: Set<UITouch>, with event: UIEvent) {
                if start == nil, let touch = touches.first { start = (touch.location(in: view?.window), touch.timestamp) }
                super.touchesBegan(touches, with: event)
            }

            override func touchesMoved(_ touches: Set<UITouch>, with event: UIEvent) {
                last = event.timestamp
                super.touchesMoved(touches, with: event)
            }

            override func touchesEnded(_ touches: Set<UITouch>, with event: UIEvent) {
                last = event.timestamp
                super.touchesEnded(touches, with: event)
            }

            override func reset() {
                super.reset()
                start = nil
            }
        }
    }
#endif

// MARK: Closing

/// Closes an open row for a press anywhere else, which does nothing more, and when the page scrolls.
private struct DSSwipeCloser: ViewModifier {
    let isOpen: Bool
    /// The page scrolls to what has keyboard focus, and that keeps the row open.
    let isFocused: Bool
    let close: () -> Void
    @State private var y: CGFloat = 0
    /// Where the row was when it came to rest open.
    @State private var openY: CGFloat?

    func body(content: Content) -> some View {
        content
            .background {
                #if os(iOS)
                    if isOpen { DSOutsidePress(action: close).accessibilityHidden(true) }
                #endif
            }
            .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).minY } action: { y in
                self.y = y
                if let openY, abs(y - openY) > 10, !isFocused { close() }
            }
            .task(id: isOpen) {
                openY = nil
                guard isOpen else { return }
                do { try await Task.sleep(for: .milliseconds(400)) } catch { return } // Closed again.
                openY = y
            }
    }
}

#if os(iOS)
    private struct DSOutsidePress: UIViewRepresentable {
        let action: () -> Void

        func makeUIView(context _: Context) -> Watcher { Watcher() }
        func updateUIView(_ view: Watcher, context _: Context) { view.press.action = action }

        final class Watcher: UIView, UIGestureRecognizerDelegate {
            let press = Press()

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                press.view?.removeGestureRecognizer(press)
                press.row = self
                press.delegate = self
                window?.addGestureRecognizer(press)
            }

            override func willMove(toWindow window: UIWindow?) {
                super.willMove(toWindow: window)
                if window == nil { press.view?.removeGestureRecognizer(press) }
            }

            // Whatever else the press would do waits until this lets it go, which it does when the finger moves.
            func gestureRecognizer(_: UIGestureRecognizer, shouldBeRequiredToFailBy _: UIGestureRecognizer) -> Bool { true }
        }

        /// Recognizes a press outside the row, so it goes nowhere else.
        final class Press: UIGestureRecognizer {
            weak var row: UIView?
            var action: () -> Void = {}
            private var start = CGPoint.zero
            private static let slip: CGFloat = 8

            override func touchesBegan(_ touches: Set<UITouch>, with _: UIEvent) {
                guard state == .possible, let row, let touch = touches.first else { return }
                start = touch.location(in: nil)
                // What lies round a page in an overlay host is no part of it.
                let isElsewhere = !row.bounds.contains(touch.location(in: row)) && !DSFocusAreaController.isOnControls(start, above: row)
                if isElsewhere { action() } else { state = .failed }
            }

            override func touchesMoved(_ touches: Set<UITouch>, with _: UIEvent) {
                guard let place = touches.first?.location(in: nil) else { return }
                if hypot(place.x - start.x, place.y - start.y) > Self.slip { state = .failed }
            }

            override func touchesEnded(_: Set<UITouch>, with _: UIEvent) { if state == .possible { state = .recognized } }
            override func touchesCancelled(_: Set<UITouch>, with _: UIEvent) { state = .failed }
        }
    }
#endif
