import SwiftUI
#if os(iOS)
    import UIKit
#endif

public enum DSReorderableListHandleSide: String, CaseIterable, Sendable { case end, start }

/// What VoiceOver reads in a Reorderable List. Places start at one.
public struct DSReorderWords {
    let handle: (_ name: String) -> String
    let lifted, dropped, cancelled: (_ name: String, _ place: Int, _ count: Int) -> String
    let moved: (_ place: Int, _ count: Int) -> String
    let moveUp, moveDown, moveToTop, moveToBottom: String

    /// - Parameters:
    ///   - handle: The handle of a row, such as "Move Boathouse".
    ///   - lifted: Such as "Boathouse picked up, 2 of 4".
    ///   - moved: For every place it passes, such as "3 of 4".
    ///   - dropped: Such as "Boathouse is now 3 of 4".
    ///   - cancelled: Such as "Boathouse is back at 2 of 4".
    public init(
        handle: @escaping (_ name: String) -> String, lifted: @escaping (_ name: String, _ place: Int, _ count: Int) -> String,
        moved: @escaping (_ place: Int, _ count: Int) -> String, dropped: @escaping (_ name: String, _ place: Int, _ count: Int) -> String,
        cancelled: @escaping (_ name: String, _ place: Int, _ count: Int) -> String, moveUp: String, moveDown: String, moveToTop: String, moveToBottom: String
    ) {
        self.handle = handle
        self.lifted = lifted
        self.moved = moved
        self.dropped = dropped
        self.cancelled = cancelled
        self.moveUp = moveUp
        self.moveDown = moveDown
        self.moveToTop = moveToTop
        self.moveToBottom = moveToBottom
    }
}

/// Rows that are dragged into a new order: at once by the handle, or after a long press anywhere else. The keyboard moves
/// them on the handle, and VoiceOver with actions of the row.
///
/// The rows are usually List Items. It lays out all of them at once.
public struct DSReorderableList<Item: Identifiable, Row: View>: View {
    public typealias HandleSide = DSReorderableListHandleSide

    private let rows: [Item]
    private let handleSide: HandleSide
    private let label: String
    private let words: DSReorderWords
    private let name: (Item) -> String
    private let onMove: (Int, Int) -> Void
    private let row: (Item) -> Row
    @State private var frames: [Item.ID: CGRect] = [:]
    /// The row under a finger.
    @State private var drag: Drag?
    /// The row the keyboard has picked up.
    @State private var carry: Carry?
    /// The row whose handle has focus.
    @State private var focused: Item.ID?
    @State private var lifts = 0
    #if os(iOS)
        @State private var touch = DSReorderTouch()
    #endif
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver
    @Environment(\.isEnabled) private var isEnabled

    private struct Drag {
        let id: Item.ID
        let from: Int
        /// Where the rows were when it was lifted.
        let slots: [CGRect]
        var to: Int
        var shift: CGFloat = 0
        var isSettling = false
    }

    private struct Carry {
        let id: Item.ID
        let from: Int
        var to: Int
    }

    /// - Parameters:
    ///   - rows: In their order now.
    ///   - name: What a row is called in `words`.
    ///   - onMove: Called once, when a row is put down in another place. Take it out at `from` and put it in at `to`.
    public init(
        rows: [Item], handleSide: HandleSide = .end, accessibilityLabel: String, words: DSReorderWords, name: @escaping (Item) -> String,
        onMove: @escaping (_ from: Int, _ to: Int) -> Void, @ViewBuilder row: @escaping (Item) -> Row
    ) {
        self.rows = rows
        self.handleSide = handleSide
        label = accessibilityLabel
        self.words = words
        self.name = name
        self.onMove = onMove
        self.row = row
    }

    public var body: some View {
        let style = theme.component("reorderableList"), shown = shown
        VStack(spacing: 0) {
            ForEach(shown) { item in
                let index = shown.firstIndex { $0.id == item.id } ?? 0
                slot(item, index, shown.count, style)
            }
        }
        .coordinateSpace(.dsReorder)
        .background(alignment: .topLeading) { place(style) }
        .sensoryFeedback(.impact, trigger: lifts)
        .dsKeys([DSKey(.escape) { letGo(isCancelled: true) }], isOn: drag != nil)
        .dsTakesSideDrags(drag != nil)
        #if os(iOS)
            .background { DSReorderProbe(touch: touch, isOn: isEnabled, actions: touchActions).accessibilityHidden(true) }
        #endif
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    /// The rows with one that the keyboard carries at the place it has reached.
    private var shown: [Item] {
        guard let carry, rows.indices.contains(carry.from), rows[carry.from].id == carry.id else { return rows }
        return rows.moving(carry.from, to: carry.to)
    }

    // MARK: Rows

    private enum Handle: String, CaseIterable { case grip, bars }
    private enum Separator: String, CaseIterable { case none, divider }
    private enum Lift: String, CaseIterable { case raised, tonal }
    private enum Place: String, CaseIterable { case empty, sunken, line }

    /// The playground shows the second row lifted.
    private func isPreview(_ index: Int) -> Bool { previewState == .pressed && index == 1 }

    private func slot(_ item: Item, _ index: Int, _ count: Int, _ style: DSComponentStyle) -> some View {
        let isDragged = drag?.id == item.id, isLifted = isDragged || carry?.id == item.id || isPreview(index)
        return face(item, index, count, isLifted: isLifted, style)
            .offset(y: offset(item, index))
            // The others make way; the one under the finger follows it.
            .animation(reducesMotion || drag == nil || isDragged ? nil : theme.motion.animation(.quick), value: drag?.to)
            .overlay(alignment: .top) { if index > 0, style.option("separator", as: Separator.self) == .divider { DSDivider() } }
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .dsReorder) } action: { frames[item.id] = $0 }
            .zIndex(isLifted ? 1 : 0)
            .environment(\.dsPreviewState, nil)
    }

    private func offset(_ item: Item, _ index: Int) -> CGFloat {
        guard let drag, drag.slots.indices.contains(index) else { return isPreview(index) ? theme.space.md : 0 }
        if drag.id == item.id { return drag.shift }
        return DSReorder.shift(index, from: drag.from, to: drag.to, height: drag.slots[drag.from].height)
    }

    private func face(_ item: Item, _ index: Int, _ count: Int, isLifted: Bool, _ style: DSComponentStyle) -> some View {
        let isTonal = style.option("liftFill", as: Lift.self) == .tonal
        var fill = isTonal ? theme.fill(.soft, stroke: style.stroke("liftStroke")) : theme.grounds.fill(.raised, stroke: style.stroke("liftStroke"))
        if !isLifted { fill = .plain(theme.colors.text) }
        let box = DSBox(fill, radius: style.radius("liftRadius"), elevation: isLifted ? style.elevation("liftElevation") : .none)
        let words = row(item).environment(\.dsRowIsFlush, true).environment(\.dsRowLiftInk, isLifted && isTonal ? fill.content : nil).frame(maxWidth: .infinity, alignment: .leading)
            // Asked for a height, its words would be cut to fit in it.
            .fixedSize(horizontal: false, vertical: true)
        return HStack(spacing: theme.space.xs) {
            if handleSide == .start { handle(item, index, count, isLifted: isLifted, style) }
            words
            if handleSide == .end { handle(item, index, count, isLifted: isLifted, style) }
        }
        .padding(.horizontal, theme.space.sm)
        .dsBox(box)
        .dsFocusMark(.whole)
        .padding(.horizontal, -theme.space.sm)
        .animation(theme.motion.animation(.quick), value: isLifted)
        .accessibilityElement(children: .contain)
        .accessibilityActions { actions(item, index, count) }
    }

    private func handle(_ item: Item, _ index: Int, _ count: Int, isLifted: Bool, _ style: DSComponentStyle) -> some View {
        let bleed = (theme.size.touch - theme.size.iconMd) / 2, hasFocus = focused == item.id
        return DSReorderHandle(
            glyph: style.option("handle", as: Handle.self) == .bars ? .menu : .grip, isLifted: isLifted, hasFocus: hasFocus,
            keys: { key(item, $0) }, focusChanged: { focusChanged(item, $0) }
        )
        // The glyph stands on the text edge.
        .padding(handleSide == .end ? .trailing : .leading, -bleed)
        .accessibilityLabel(words.handle(name(item)))
        .accessibilityAddTraits(.isButton)
        // A row has actions of its own for this.
        .accessibilityHidden(hasVoiceOver)
        // After the words, which it would get as well.
        #if os(iOS)
            .background { DSReorderHandleMark(touch: touch, id: AnyHashable(item.id)).accessibilityHidden(true) }
        #endif
    }

    @ViewBuilder private func actions(_ item: Item, _ index: Int, _ count: Int) -> some View {
        if index > 0 {
            Button(words.moveUp) { move(item, index, to: index - 1, count) }
        }
        if index < count - 1 {
            Button(words.moveDown) { move(item, index, to: index + 1, count) }
        }
        if index > 0 {
            Button(words.moveToTop) { move(item, index, to: 0, count) }
        }
        if index < count - 1 {
            Button(words.moveToBottom) { move(item, index, to: count - 1, count) }
        }
    }

    private func move(_ item: Item, _ index: Int, to: Int, _ count: Int) {
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { onMove(index, to) }
        say(words.dropped(name(item), to + 1, count))
    }

    /// Marks where the lifted row will land.
    @ViewBuilder private func place(_ style: DSComponentStyle) -> some View {
        if let slot = landing {
            switch style.option("place", as: Place.self) {
            case .empty: EmptyView()
            case .sunken:
                dsShape(style.radius("liftRadius")).fill(theme.colors.surfaceSunken)
                    .frame(height: slot.height).padding(.horizontal, -theme.space.sm).offset(y: slot.minY).accessibilityHidden(true)
            case .line:
                Rectangle().fill(theme.marks.accentText).frame(height: theme.stroke.thick).offset(y: slot.minY).accessibilityHidden(true)
            }
        }
    }

    private var landing: CGRect? {
        if let drag { return drag.isSettling ? nil : DSReorder.landing(drag.slots, from: drag.from, to: drag.to) }
        return previewState == .pressed && rows.count > 1 ? frames[rows[1].id] : nil
    }

    private func say(_ text: String) { AccessibilityNotification.Announcement(text).post() }

    // MARK: Dragging

    #if os(iOS)
        private var touchActions: DSReorderTouch.Actions {
            DSReorderTouch.Actions(
                canLift: { drag == nil && carry == nil },
                lift: { y, handle in lift(handle.flatMap { id in rows.first { AnyHashable($0.id) == id }?.id } ?? rows.first { frames[$0.id]?.contains(CGPoint(x: frames[$0.id]?.midX ?? 0, y: y)) == true }?.id) },
                move: follow, end: { letGo(isCancelled: $0) }
            )
        }
    #endif

    private func lift(_ id: Item.ID?) {
        guard let id, let from = rows.firstIndex(where: { $0.id == id }) else { return }
        let slots = rows.compactMap { frames[$0.id] }
        guard slots.count == rows.count else { return }
        drag = Drag(id: id, from: from, slots: slots, to: from)
        lifts += 1
        say(words.lifted(name(rows[from]), from + 1, rows.count))
    }

    private func follow(_ distance: CGFloat) {
        guard var drag, !drag.isSettling else { return }
        drag.shift = DSReorder.held(distance, slots: drag.slots, from: drag.from)
        let to = DSReorder.target(drag.slots, from: drag.from, shift: drag.shift)
        if to != drag.to { say(words.moved(to + 1, rows.count)) }
        drag.to = to
        self.drag = drag
    }

    private func letGo(isCancelled: Bool) {
        guard var drag, !drag.isSettling else { return }
        #if os(iOS)
            touch.stop()
        #endif
        let from = drag.from, to = isCancelled ? from : drag.to
        drag.isSettling = true
        drag.to = to
        drag.shift = DSReorder.landing(drag.slots, from: from, to: to).minY - drag.slots[from].minY
        let item = rows.indices.contains(from) ? rows[from] : nil
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) { self.drag = drag } completion: {
            // The rows are where the new order puts them.
            var still = Transaction()
            still.disablesAnimations = true
            withTransaction(still) {
                self.drag = nil
                if to != from { onMove(from, to) }
            }
            guard let item else { return }
            say(isCancelled ? words.cancelled(name(item), from + 1, rows.count) : words.dropped(name(item), to + 1, rows.count))
        }
    }

    // MARK: Keys

    private func key(_ item: Item, _ key: KeyEquivalent) -> Bool {
        guard let at = shown.firstIndex(where: { $0.id == item.id }), drag == nil else { return false }
        if key == .space || key == .return {
            if carry == nil {
                carry = Carry(id: item.id, from: at, to: at)
                lifts += 1
                say(words.lifted(name(item), at + 1, rows.count))
            } else {
                putDown(isCancelled: false)
            }
            return true
        }
        guard carry?.id == item.id else { return false }
        switch key {
        case .escape: putDown(isCancelled: true)
        case .upArrow: carry(item, to: at - 1)
        case .downArrow: carry(item, to: at + 1)
        case .home: carry(item, to: 0)
        case .end: carry(item, to: rows.count - 1)
        default: return false
        }
        return true
    }

    private func carry(_ item: Item, to: Int) {
        guard rows.indices.contains(to), carry?.to != to else { return }
        withAnimation(reducesMotion ? nil : theme.motion.animation(.quick)) { carry?.to = to } completion: {
            #if os(iOS)
                if let frame = frames[item.id] { touch.show(frame) }
            #endif
        }
        say(words.moved(to + 1, rows.count))
    }

    private func putDown(isCancelled: Bool) {
        guard let carry else { return }
        let item = rows[carry.from]
        withAnimation(reducesMotion || !isCancelled ? nil : theme.motion.animation(.quick)) {
            self.carry = nil
            if !isCancelled, carry.to != carry.from { onMove(carry.from, carry.to) }
        }
        say(isCancelled ? words.cancelled(name(item), carry.from + 1, rows.count) : words.dropped(name(item), carry.to + 1, rows.count))
    }

    private func focusChanged(_ item: Item, _ hasFocus: Bool) {
        if hasFocus { focused = item.id } else if focused == item.id { focused = nil }
        // Leaving the handle puts the row down.
        if !hasFocus, carry?.id == item.id { putDown(isCancelled: false) }
    }
}

extension EnvironmentValues {
    /// The colour of all words and glyphs of a row that is lifted on a tonal fill.
    @Entry var dsRowLiftInk: Color?
}

private struct DSReorderHandle: View {
    let glyph: DSGlyph
    let isLifted: Bool
    let hasFocus: Bool
    /// Whether it used the key.
    let keys: (KeyEquivalent) -> Bool
    let focusChanged: (Bool) -> Void
    @FocusState private var isFocused: Bool
    /// With Full Keyboard Access, which does not set the other one.
    @State private var hasAccessFocus = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsContentColor) private var contentColor

    /// Full Keyboard Access moves focus with Up and Down, so the page keys go a place at a time.
    private var accessKeys: [DSKey] {
        [.escape, .home, .end, .return].map { key in DSKey(key) { _ = keys(key) } }
            + [DSKey(.pageUp) { _ = keys(.upArrow) }, DSKey(.pageDown) { _ = keys(.downArrow) }]
    }

    var body: some View {
        DSIcon(glyph)
            .environment(\.dsContentColor, isLifted ? contentColor : theme.colors.textMuted)
            .frame(width: theme.size.touch, height: theme.size.touch)
            .contentShape(Rectangle())
            // Full Keyboard Access goes to it on its own. With both, one key would count twice or not at all.
            .focusable(!DSFullKeyboardAccess.isOn)
            .focused($isFocused)
            .focusEffectDisabled()
            .onKeyPress(phases: [.down, .repeat]) { keys($0.key) ? .handled : .ignored }
            .dsKeys(accessKeys, isOn: hasAccessFocus)
            .dsKeyboardFocus { hasAccessFocus = $0 }
            .dsFocusRing(radius: theme.shape.sm, isFocused: isFocused)
            .onChange(of: isFocused || hasAccessFocus) { focusChanged(isFocused || hasAccessFocus) }
            .accessibilityElement()
            // Full Keyboard Access sends Space here, and the side arrows as steps.
            .accessibilityAction { _ = keys(.space) }
            .accessibilityAdjustableAction { _ = keys($0 == .decrement ? .upArrow : .downArrow) }
    }
}

/// Where rows go while one is dragged.
enum DSReorder {
    /// Not past the first or the last place.
    static func held(_ distance: CGFloat, slots: [CGRect], from: Int) -> CGFloat {
        guard let first = slots.first, let last = slots.last else { return 0 }
        return min(max(distance, first.minY - slots[from].minY), last.maxY - slots[from].maxY)
    }

    /// It takes the place of a row once it covers more than half of it.
    static func target(_ slots: [CGRect], from: Int, shift: CGFloat) -> Int {
        let top = slots[from].minY + shift, bottom = slots[from].maxY + shift
        if let to = slots.indices.last(where: { $0 > from && bottom > slots[$0].midY }) { return to }
        return slots.indices.first { $0 < from && top < slots[$0].midY } ?? from
    }

    static func shift(_ index: Int, from: Int, to: Int, height: CGFloat) -> CGFloat {
        if index > from, index <= to { return -height }
        if index < from, index >= to { return height }
        return 0
    }

    static func landing(_ slots: [CGRect], from: Int, to: Int) -> CGRect {
        var place = slots[from]
        place.origin.y = to > from ? slots[to].maxY - place.height : slots[to].minY
        return place
    }

    /// Units a second the page moves on its own, for a finger at `y` in what is seen. Over 0 is down.
    static func speed(at y: CGFloat, from top: CGFloat, to bottom: CGFloat) -> CGFloat {
        let near = min(64, (bottom - top) / 4), fastest: CGFloat = 720
        if y < top + near { return -min(1, (top + near - y) / near) * fastest }
        if y > bottom - near { return min(1, (y - bottom + near) / near) * fastest }
        return 0
    }
}

extension Array {
    func moving(_ from: Int, to: Int) -> [Element] {
        var copy = self
        copy.insert(copy.remove(at: from), at: to)
        return copy
    }
}

private extension CoordinateSpaceProtocol where Self == NamedCoordinateSpace {
    static var dsReorder: NamedCoordinateSpace { .named("dsReorder") }
}

extension EnvironmentValues {
    /// Set by a container that brings the room round a row and its fill.
    @Entry var dsRowIsFlush = false
}

#if os(iOS)
    /// The finger on a Reorderable List. The recognizers are on the scroll view around, as its own pan is: with a SwiftUI
    /// gesture either the page does not scroll or the row does not lift.
    @MainActor private final class DSReorderTouch: NSObject, UIGestureRecognizerDelegate {
        struct Actions {
            let canLift: () -> Bool
            /// Gets the place in the list, and the row whose handle it is on.
            let lift: (CGFloat, AnyHashable?) -> Void
            let move: (CGFloat) -> Void
            let end: (_ isCancelled: Bool) -> Void
        }

        /// As long as the platform's own long press, and how far a finger may slip meanwhile.
        private static let hold = 0.5, slip: CGFloat = 10

        var actions: Actions?
        private(set) weak var list: UIView?
        private weak var scroll: UIScrollView?
        private var handles: [AnyHashable: Weak] = [:]
        private let onHandle = UILongPressGestureRecognizer(), onRow = UILongPressGestureRecognizer()
        private var active: UIGestureRecognizer?
        private var start: CGFloat = 0
        private var link: CADisplayLink?

        private struct Weak { weak var view: UIView? }

        override init() {
            super.init()
            onHandle.minimumPressDuration = 0
            onRow.minimumPressDuration = Self.hold
            onRow.allowableMovement = Self.slip
            for recognizer in [onHandle, onRow] {
                recognizer.delegate = self
                recognizer.addTarget(self, action: #selector(changed))
            }
        }

        func attach(to list: UIView?) {
            stop()
            self.list = list
            for recognizer in [onHandle, onRow] { recognizer.view?.removeGestureRecognizer(recognizer) }
            guard let list, list.window != nil else { return }
            scroll = sequence(first: list.superview, next: { $0?.superview }).lazy.compactMap { $0 as? UIScrollView }.first
            let page = sequence(first: list as UIResponder, next: \.next).first { $0 is UIViewController } as? UIViewController
            for recognizer in [onHandle, onRow] { (scroll ?? page?.view)?.addGestureRecognizer(recognizer) }
        }

        func add(_ handle: UIView, _ id: AnyHashable) { handles[id] = Weak(view: handle) }

        var isOn = true {
            didSet { for recognizer in [onHandle, onRow] { recognizer.isEnabled = isOn } }
        }

        @objc private func changed(_ recognizer: UILongPressGestureRecognizer) {
            guard let list else { return }
            let y = recognizer.location(in: list).y
            switch recognizer.state {
            case .began:
                guard actions?.canLift() == true else { return }
                active = recognizer
                start = y
                actions?.lift(y, recognizer === onHandle ? handle(at: recognizer.location(in: list)) : nil)
                let link = CADisplayLink(target: DSReorderTick { [weak self] in self?.tick($0) }, selector: #selector(DSReorderTick.fire))
                link.add(to: .main, forMode: .common)
                self.link = link
            case .changed: if active === recognizer { actions?.move(y - start) }
            case .ended: if active === recognizer { finish(isCancelled: false) }
            case .cancelled, .failed: if active === recognizer { finish(isCancelled: true) }
            default: break
            }
        }

        private func finish(isCancelled: Bool) {
            stop()
            actions?.end(isCancelled)
        }

        func stop() {
            link?.invalidate()
            link = nil
            active = nil
        }

        /// Moves the page while the finger is near its edge, for as long as it is held there.
        private func tick(_ time: TimeInterval) {
            guard let active, let scroll, let list else { return }
            let seen = scroll.bounds.inset(by: scroll.adjustedContentInset)
            let speed = DSReorder.speed(at: active.location(in: scroll).y, from: seen.minY, to: seen.maxY)
            guard speed != 0 else { return }
            let least = -scroll.adjustedContentInset.top, most = max(least, scroll.contentSize.height + scroll.adjustedContentInset.bottom - scroll.bounds.height)
            let y = min(most, max(least, scroll.contentOffset.y + speed * min(0.05, time)))
            guard y != scroll.contentOffset.y else { return }
            scroll.contentOffset.y = y
            actions?.move(active.location(in: list).y - start)
        }

        /// Scrolls just far enough to see a row, given in the list.
        func show(_ frame: CGRect) {
            guard let list, let scroll else { return }
            scroll.scrollRectToVisible(list.convert(frame, to: scroll), animated: !UIAccessibility.isReduceMotionEnabled)
        }

        private func handle(at place: CGPoint) -> AnyHashable? {
            handles.first { $0.value.view.map { $0.window != nil && $0.convert($0.bounds, to: list).contains(place) } ?? false }?.key
        }

        func gestureRecognizer(_ recognizer: UIGestureRecognizer, shouldReceive touch: UITouch) -> Bool {
            guard let list, active == nil else { return false }
            let place = touch.location(in: list)
            guard list.bounds.contains(place), actions?.canLift() == true else { return false }
            return (handle(at: place) != nil) == (recognizer === onHandle)
        }

        // The page may scroll once a finger on a row has slipped, and never from a handle.
        func gestureRecognizer(_ recognizer: UIGestureRecognizer, shouldBeRequiredToFailBy other: UIGestureRecognizer) -> Bool {
            recognizer === onHandle && other === scroll?.panGestureRecognizer
        }
    }

    /// A display link holds on to its target.
    private final class DSReorderTick: NSObject {
        private let action: (TimeInterval) -> Void

        init(_ action: @escaping (TimeInterval) -> Void) { self.action = action }

        @objc func fire(_ link: CADisplayLink) { action(link.targetTimestamp - link.timestamp) }
    }

    private struct DSReorderProbe: UIViewRepresentable {
        let touch: DSReorderTouch
        let isOn: Bool
        let actions: DSReorderTouch.Actions

        func makeUIView(context _: Context) -> Probe {
            let probe = Probe()
            probe.touch = touch
            return probe
        }

        func updateUIView(_: Probe, context _: Context) {
            touch.actions = actions
            touch.isOn = isOn
        }

        final class Probe: UIView {
            var touch: DSReorderTouch?

            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                touch?.attach(to: window == nil ? nil : self)
            }
        }
    }

    private struct DSReorderHandleMark: UIViewRepresentable {
        let touch: DSReorderTouch
        let id: AnyHashable

        func makeUIView(context _: Context) -> UIView {
            let view = UIView()
            view.isUserInteractionEnabled = false
            return view
        }

        func updateUIView(_ view: UIView, context _: Context) { touch.add(view, id) }
    }
#endif
