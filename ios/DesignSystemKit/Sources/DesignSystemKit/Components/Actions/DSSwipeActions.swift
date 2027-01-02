import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

public enum DSSwipeActionsEdge: String, CaseIterable, Sendable { case trailing, leading }
public enum DSSwipeActionsTone: String, CaseIterable, Sendable { case neutral, accent, success, warning, danger }

/// One action under a row. One that destroys something offers Undo or asks first: a long swipe is easy to do by mistake.
public struct DSSwipeAction {
    let glyph: DSGlyph?
    let label: String
    let spoken: String
    let tone: DSSwipeActionsTone
    let action: () -> Void

    /// `accessibilityLabel` says more than there is room for: which row the action is about.
    public init(_ glyph: DSGlyph? = nil, label: String, accessibilityLabel: String? = nil, tone: DSSwipeActionsTone = .neutral, action: @escaping () -> Void) {
        self.glyph = glyph
        self.label = label
        spoken = accessibilityLabel ?? label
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
    private let staysOpen: Bool
    private let look: DSSwipeActionsLook?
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
    #if os(iOS)
        @State private var anchor = DSFocusAnchor.Box()
    #endif
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsScreenColor) private var screenColor
    @Environment(\.dsRowGround) private var rowGround
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver
    @Environment(\.accessibilitySwitchControlEnabled) private var hasSwitchControl
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.dsSwipeStaysOpen) private var isSample

    /// Set for a key: the row is there at once.
    @State private var isAtOnce = false

    private var style: DSComponentStyle { theme.component("swipeActions", look: look) }

    private struct FocusedAction: Equatable {
        let edge: Edge
        let index: Int
    }

    /// - Parameters:
    ///   - leading: From the row's outer edge inwards.
    ///   - trailing: From the row outwards, so the last one is at its edge.
    ///   - fullSwipe: Whether a long swipe does the outermost action.
    ///   - staysOpen: Whether the row stays open when an action has run, for a caller that closes it.
    ///   - open: Which side is open, for a screen that opens and closes the row itself.
    ///   - look: A look of the style's own.
    public init(
        leading: [DSSwipeAction] = [], trailing: [DSSwipeAction] = [], fullSwipe: Bool = false, staysOpen: Bool = false, open: Binding<Edge?>? = nil,
        look: DSSwipeActionsLook? = nil, @ViewBuilder row: () -> Row
    ) {
        self.leading = leading
        self.trailing = trailing
        self.fullSwipe = fullSwipe
        self.staysOpen = staysOpen
        self.look = look
        external = open
        self.row = row()
    }

    public var body: some View {
        let style = style
        let x = position, shown: Edge? = x == 0 ? nil : x > 0 ? .leading : .trailing
        let radius = style.radius("radius")
        // The keyboard and VoiceOver go through them in this order.
        DSSwipeStack(shift: x) {
            row
                .environment(\.dsSpokenActions, Set((leading + trailing).map(\.spoken)))
                .accessibilityActions { ForEach(Array((leading + trailing).enumerated()), id: \.offset) { Button($1.spoken, action: $1.action) } }
                .onPreferenceChange(DSRowReach.self) { reach in Task { @MainActor in self.reach = reach } }
                .overlay {
                    // A tap on an open row only closes it.
                    if revealed != nil { Color.clear.contentShape(Rectangle()).onTapGesture { reveal(nil) }.accessibilityHidden(true) }
                }
                .padding(.horizontal, reach)
                .background {
                    if let shown {
                        DSBoxShape(radius: radius, squareEdges: shown == .leading ? .trailing : .leading).fill(theme.isOnGlass ? theme.solidGround : rowGround ?? screenColor ?? theme.colors.bg)
                    }
                }
                .zIndex(1)
            side(.leading, style, x: x, isShown: shown == .leading)
            side(.trailing, style, x: x, isShown: shown == .trailing)
        }
        // For a caller that opens or closes the row.
        .animation(reducesMotion || isAtOnce ? nil : opening, value: external?.wrappedValue)
        .mask { DSSwipeClip(isOn: shown != nil) }
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        #if os(iOS)
            .background { DSFocusAnchor(box: anchor).accessibilityHidden(true) }
        #endif
        .dsHaptic(.armed, drag != nil && isPastFull(x)) { !$0 && $1 }
        .modifier(DSSwipeGesture(start: style.between("dragStart"), slope: style.between("dragSlope") ?? 1, onMove: move, onEnd: release, onCancel: { settle(at: revealed) }))
        .modifier(DSSwipeCloser(isOpen: revealed != nil && previewState != .committed && !isSample, isFocused: focused != nil) { reveal(nil) })
        .dsKeys([DSKey(.escape) { close(returnsFocus: true) }], isOn: revealed != nil && focused != nil)
        .padding(.horizontal, -reach)
        .accessibilityElement(children: .contain)
        .preference(key: DSRowReach.self, value: reach)
    }

    // MARK: Actions

    private func actions(_ edge: Edge) -> [DSSwipeAction] { edge == .leading ? leading : trailing }

    @ViewBuilder private func side(_ edge: Edge, _ style: DSComponentStyle, x: CGFloat, isShown: Bool) -> some View {
        let list = actions(edge)
        if !list.isEmpty {
            let card = DSSwipeCard(style, theme), reveal = reveal(style)
            let radius = card == nil ? style.radius("radius") : 0, isCommitted = committed == edge || isPastFull(x) && isShown
            DSSwipeSide(
                edge: edge, out: isShown ? abs(x) : 0, tuck: radius, outermost: isCommitted ? edge == .leading ? 0 : list.count - 1 : nil,
                gap: card?.gap ?? 0, inset: card?.inset ?? 0, grows: reveal == .grow
            ) {
                ForEach(list.indices, id: \.self) { index in
                    let isInner = isCommitted || index == (edge == .leading ? list.count - 1 : 0)
                    action(list[index], isBare: isBare(edge), tuck: isInner ? radius : 0, edge: edge, style, card)
                        .dsKeyboardFocus { focusChanged(to: $0, at: FocusedAction(edge: edge, index: index)) }
                }
            }
            .clipShape(DSBoxShape(radius: radius, squareEdges: edge == .leading ? .trailing : .leading))
            // Not drawn under a closed row, but there for Full Keyboard Access: it passes no key on that could open the row, so
            // the row opens for the focus itself. VoiceOver and Switch Control have the row's own actions instead.
            .opacity(!isShown ? 0.001 : reveal == .fade ? max(0.001, min(1, abs(x) / max(room(edge), 1))) : 1)
            .allowsHitTesting(isShown)
            .dsHidesContent(!isShown && (hasVoiceOver || hasSwitchControl))
            .dsFocusMark(.actions(isClosed: !isShown))
            .background { measures(edge, list, style) }
        }
    }

    /// With reduced motion an action is there at once.
    private func reveal(_ style: DSComponentStyle) -> DSSwipeReveal { reducesMotion ? .under : style.option("reveal", as: DSSwipeReveal.self) }

    /// Focus on an action opens its side, and moving on closes it. Of two actions either can hear of a move first.
    private func focusChanged(to hasFocus: Bool, at place: FocusedAction) {
        if hasFocus {
            focused = place
            if revealed != place.edge { settle(at: place.edge, isAtOnce: true) }
        } else if focused == place {
            focused = nil
            settle(at: nil, isAtOnce: true)
        }
    }

    private func action(_ item: DSSwipeAction, isBare: Bool, tuck: CGFloat, edge: Edge, _ style: DSComponentStyle, _ card: DSSwipeCard?) -> some View {
        let isSystem = style.option("press") == "system", box = DSBox(theme.swipeFill(item.tone, style), radius: card?.radius ?? 0, clipsContent: !isSystem)
        return Button {
            // Focus can still be on an action of a closed row, which then only opens.
            guard revealed == edge else { return settle(at: edge, isAtOnce: focused != nil) }
            let hadFocus = focused != nil
            item.action()
            if !staysOpen { close(returnsFocus: hadFocus) }
        } label: {
            DSSwipeActionFace(action: item, isBare: isBare, style: style, card: card)
                .padding(edge == .leading ? .trailing : .leading, tuck)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .modifier(DSSwipeSystemFace(box: isSystem ? box : nil))
        }
        .modifier(DSSwipePress(box: isSystem ? nil : box))
        .dsPreviewState(nil)
        // The ring goes round the part that shows.
        .contentShape(.accessibility, DSUntucked(tuck: tuck, isAtStart: edge == .trailing))
        .accessibilityLabel(item.spoken)
    }

    /// How wide the actions are at their own size. Nothing of this shows.
    private func measures(_ edge: Edge, _ list: [DSSwipeAction], _ style: DSComponentStyle) -> some View {
        let card = DSSwipeCard(style, theme)
        return ZStack {
            ForEach([false, true], id: \.self) { isBare in
                HStack(spacing: card?.gap ?? 0) { ForEach(list.indices, id: \.self) { DSSwipeActionFace(action: list[$0], isBare: isBare, style: style, card: card) } }
                    .fixedSize()
                    .padding(.horizontal, card?.gap ?? 0)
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

    /// With focus on the row, which has just lost it to an action.
    private func close(returnsFocus: Bool) {
        settle(at: nil, isAtOnce: returnsFocus)
        #if os(iOS)
            guard returnsFocus, let view = anchor.view else { return }
            DSFocusAreaController.around(view)?.moveFocus(to: view.convert(view.bounds, to: nil))
        #endif
    }

    /// The row when it is let go, or opened and closed by the caller.
    private var opening: Animation? { style.animation("open", or: theme.motion.animation(.standard)) }

    /// `isAtOnce` is for a key.
    private func settle(at edge: Edge?, isAtOnce: Bool = false) {
        self.isAtOnce = isAtOnce
        withAnimation(reducesMotion || isAtOnce ? nil : opening) {
            drag = nil
            committed = nil
            if let external { external.wrappedValue = edge } else { ownRevealed = edge }
        }
    }

    private func move(by distance: CGFloat) {
        let to = rest(revealed) + distance, edge: Edge = to > 0 ? .leading : .trailing
        guard !actions(edge).isEmpty else { return drag = 0 }
        drag = fullSwipe ? to : DSSwipe.resisted(to, past: room(edge), share: style.between("resist") ?? DSSwipe.resistance)
    }

    private func release(after distance: CGFloat, speed: CGFloat, further: CGFloat) {
        let to = drag ?? 0, edge: Edge = to > 0 ? .leading : .trailing
        guard to != 0 else { return settle(at: nil) }
        let style = style, flingAt = style.option("letGo") == "projected" ? style.between("flingAt") ?? 0.5 : nil
        switch DSSwipe.end(at: to, from: rest(revealed), room: room(edge), width: width, speed: speed, isFull: fullSwipe, further: further, flingAt: flingAt) {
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
            settle(at: staysOpen ? edge : nil)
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
    /// How much of a drag past the actions the row follows.
    static let resistance: CGFloat = 1 / 8

    /// `further` is how far the row would still go by itself. With `flingAt`, a share of the room, that decides in place of the speed.
    static func end(at x: CGFloat, from start: CGFloat, room: CGFloat, width: CGFloat, speed: CGFloat, isFull: Bool, further: CGFloat = 0, flingAt: CGFloat? = nil) -> End {
        if isFull, abs(x) > width * fullShare { return .commit }
        if let flingAt { return abs(x) > room / 2 || (x < 0 ? -1 : 1) * (x + further) > room * flingAt ? .open : .close }
        let isQuick = speed > quick
        // Further open, or back towards its place.
        if abs(x) > abs(start) || x * start < 0 { return abs(x) > room / 2 || isQuick ? .open : .close }
        return abs(x) > room / 2 && !isQuick ? .open : .close
    }

    static func resisted(_ x: CGFloat, past room: CGFloat, share: CGFloat = resistance) -> CGFloat {
        abs(x) <= room ? x : (x < 0 ? -1 : 1) * (room + (abs(x) - room) * share)
    }
}

enum DSSwipeReveal: String, CaseIterable { case under, fade, grow }

/// The sizes of an action that is a button of its own, with room round it.
private struct DSSwipeCard {
    let width: CGFloat
    let pad: CGFloat
    let gap: CGFloat
    let inset: CGFloat
    let radius: CGFloat

    /// Nil for an action that touches the row.
    @MainActor init?(_ style: DSComponentStyle, _ theme: DSTheme) {
        guard style.option("shape") == "card" else { return nil }
        width = style.between("actionWidth") ?? theme.size.touch * 1.5
        pad = style.between("actionPad") ?? theme.space.md
        gap = style.between("actionGap") ?? theme.space.sm
        inset = style.between("actionInset") ?? theme.space.xs
        radius = style.between("actionRadius") ?? theme.shape.sm
    }
}

private extension DSTheme {
    func swipeFill(_ tone: DSSwipeActionsTone, _ style: DSComponentStyle) -> DSFillStyle {
        let kind = style.fill("fill")
        var fill = switch tone {
        case .neutral: fill(.sunken)
        case .accent: fill(kind, tone: .accent)
        case .success: fill(kind, tone: .success)
        case .warning: fill(kind, tone: .warning)
        case .danger: fill(kind, tone: .danger)
        }
        if tone != .neutral, style.option("fill") == "solid", style.option("labelColor") == "onAccent" { fill.content = colors.onAccent }
        return fill
    }
}

/// One revealed action by itself, as wide and as tall as its place, for a caller that moves the row itself. Its words
/// are cut where they do not fit, and with `labelFit: shrink` they shrink first. With `width: hug` it is as wide as in a row of Swipe Actions,
/// for a caller that has to know how far its row goes.
public struct DSSwipeActionButton: View {
    public enum Width: String, CaseIterable, Sendable { case fill, hug }

    private let item: DSSwipeAction
    private let width: Width
    private let look: DSSwipeActionsLook?
    @Environment(\.dsTheme) private var theme

    public init(_ item: DSSwipeAction, width: Width = .fill, look: DSSwipeActionsLook? = nil) {
        self.item = item
        self.width = width
        self.look = look
    }

    public var body: some View {
        let style = theme.component("swipeActions", look: look), card = DSSwipeCard(style, theme), isSystem = style.option("press") == "system"
        let box = DSBox(theme.swipeFill(item.tone, style), radius: card?.radius ?? 0, clipsContent: !isSystem)
        Button(action: item.action) {
            DSSwipeActionFace(action: item, isBare: false, style: style, card: card, fillsPlace: width == .fill, hugsWords: width == .hug)
                .frame(maxWidth: width == .fill ? .infinity : nil, maxHeight: .infinity)
                .modifier(DSSwipeSystemFace(box: isSystem ? box : nil))
        }
        .modifier(DSSwipePress(box: isSystem ? nil : box))
        .padding(.horizontal, card?.gap ?? 0)
        .padding(.vertical, card?.inset ?? 0)
        .accessibilityLabel(item.spoken)
    }
}

/// The box of an action in the platform's own button, which has to hold it to fade it.
private struct DSSwipeSystemFace: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.dsBox(box).dsInSystemButton(radius: box.radius) } else { content } }
}

private struct DSSwipePress: ViewModifier {
    /// Nil for the platform's own button.
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.buttonStyle(DSInsetPressableStyle(box: box)) } else { content.buttonStyle(.plain) } }
}

/// The glyph and the label of an action with the room round them.
private struct DSSwipeActionFace: View {
    private enum Label: String, CaseIterable { case below, beside, hidden }

    let action: DSSwipeAction
    let isBare: Bool
    let style: DSComponentStyle
    let card: DSSwipeCard?
    /// The caller says how wide the action is, which may be narrower than its words.
    var fillsPlace = false
    /// As wide as its words, whatever `labelFit` says.
    var hugsWords = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let label = style.option("label", as: Label.self), text = style.text("text", weight: "weight")
        let shrinks = !hugsWords && card != nil && style.option("labelFit") == "shrink", isWhole = !fillsPlace && !shrinks
        let words = Text(action.label).dsTextStyle(text).lineLimit(1).minimumScaleFactor(shrinks ? 0.75 : 1).fixedSize(horizontal: isWhole, vertical: isWhole)
        Group {
            if let glyph = action.glyph {
                if isBare || label == .hidden {
                    DSIcon(glyph)
                } else if label == .below {
                    VStack(spacing: theme.space.xxs) {
                        DSIcon(glyph)
                        words
                    }
                } else {
                    HStack(spacing: theme.space.sm) {
                        DSIcon(glyph)
                        words
                    }
                }
            } else {
                // Without a glyph the words are all there is.
                words
            }
        }
        .padding(.horizontal, card?.pad ?? (label == .beside ? theme.space.xl : theme.space.md))
        .padding(.vertical, card == nil ? theme.space.xs : 0)
        .frame(minWidth: isWhole ? card?.width ?? theme.size.touch * 1.5 : nil)
        .frame(width: shrinks && !fillsPlace ? card?.width : nil)
    }
}

/// An action without the part that lies under the row's rounded corners.
private struct DSUntucked: Shape {
    let tuck: CGFloat
    let isAtStart: Bool

    func path(in rect: CGRect) -> Path {
        Path(CGRect(x: rect.minX + (isAtStart ? tuck : 0), y: rect.minY, width: max(0, rect.width - tuck), height: rect.height))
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
    /// Round and between the actions, and above and below them.
    let gap: CGFloat
    let inset: CGFloat
    /// The actions are as wide as the room there is.
    let grows: Bool

    var animatableData: CGFloat {
        get { out }
        set { out = newValue }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var widths = subviews.map { $0.sizeThatFits(.unspecified).width }
        let gaps = gap * CGFloat(widths.count + 1), inner = max(0, out - gaps), natural = widths.reduce(0, +)
        let more = out + tuck - gaps - natural
        if let outermost {
            for index in widths.indices { widths[index] = index == outermost ? max(0, out + tuck - 2 * gap) : 0 }
        } else if more > 0 {
            for index in widths.indices { widths[index] += more / CGFloat(widths.count) }
        } else if grows, natural > 0 {
            for index in widths.indices { widths[index] *= (inner + tuck) / natural }
        }
        let used = widths.reduce(0, +) + (outermost == nil ? gaps : 2 * gap)
        var x = (edge == .leading ? bounds.minX : bounds.maxX - used) + gap
        for (view, width) in zip(subviews, widths) {
            view.place(at: CGPoint(x: x, y: bounds.minY + inset), proposal: ProposedViewSize(width: width, height: max(0, bounds.height - 2 * inset)))
            x += width + (outermost == nil ? gap : 0)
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
                // What lies round a page in an overlay host or over it is no part of it.
                let isElsewhere = DSOutsidePlace.closes(
                    start, row: row.convert(row.bounds, to: nil), controlsEnd: DSFocusAreaController.controlsEnd(above: row),
                    above: DSAboveScreenMark.Mark.marks(in: row.window).map(\.place)
                )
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
