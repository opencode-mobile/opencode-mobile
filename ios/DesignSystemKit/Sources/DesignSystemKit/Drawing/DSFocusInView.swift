import SwiftUI

/// What a view is to keyboard focus, for a view where its own place does not say it. See `DSFocusInView`.
enum DSFocusMark: Equatable {
    /// It lies over a scroll area and counts as its edge.
    case cover
    /// All of what shows that something in it has focus, such as a field round its text.
    case whole
    /// A table header. The rows pass under it, and the `isFirst` one stays over the start of the others too.
    case header(isFirst: Bool)
    /// Of something that is larger than the room, the part to show.
    case heart
    /// What scrolls this brings its pages to rest itself.
    case restsItself
    /// The content of a table: how much of the top and of the start its header and its first column cover.
    case covered(top: CGFloat, leading: CGFloat)
}

extension View {
    @ViewBuilder func dsFocusMark(_ mark: DSFocusMark) -> some View {
        #if os(iOS)
            modifier(DSFocusMarkModifier(mark: mark))
        #else
            self
        #endif
    }

    /// Shows what has keyboard focus again after a change of size, of text size or of style.
    @ViewBuilder func dsKeepsFocusInView(_ theme: DSTheme) -> some View {
        #if os(iOS)
            modifier(DSFocusKeeper(look: [theme.style.id, theme.colorTheme.id]))
        #else
            self
        #endif
    }
}

/// How far a scroll area has to move. All lengths are in the window.
enum DSFocusRoom {
    /// One that does not fit moves until it fills the room, and starts with its near end.
    static func missing(_ from: CGFloat, _ to: CGFloat, low: CGFloat, high: CGFloat) -> CGFloat {
        if to - from > high - low { return from > low ? from - low : to < high ? to - high : 0 }
        return from < low ? from - low : to > high ? to - high : 0
    }

    /// With room for the ring as well, where there is any.
    static func missing(_ from: CGFloat, _ to: CGFloat, low: CGFloat, high: CGFloat, ring: CGFloat) -> CGFloat {
        let room = max(0, min(ring, (high - low - (to - from)) / 2))
        return missing(from - room, to + room, low: low, high: high)
    }

    /// What is left of `room` beside something that lies over its top or its bottom.
    static func clear(_ room: CGRect, of cover: CGRect, for shape: CGRect) -> CGRect {
        guard cover.intersects(room), !cover.isEmpty, cover.minX < shape.maxX, cover.maxX > shape.minX else { return room }
        let isAbove = cover.midY < room.midY
        let top = isAbove ? max(room.minY, cover.maxY) : room.minY, bottom = isAbove ? room.maxY : min(room.maxY, cover.minY)
        return CGRect(x: room.minX, y: top, width: room.width, height: max(0, bottom - top))
    }
}

#if os(iOS)
    /// Brings all of what gets keyboard focus into view, clear of what lies over the scroll areas round it. The system leaves
    /// a wide control cut at the edge or under a bar of ours, and does nothing for one it was asked to move to.
    ///
    /// One listener does it for every component: `dsTheme` starts it. Nothing happens without a keyboard or Full Keyboard
    /// Access, since then nothing has focus.
    @MainActor final class DSFocusInView: NSObject {
        static let shared = DSFocusInView()

        /// The width of a ring and its distance.
        private static let ring: CGFloat = 4
        private let marks = NSHashTable<DSFocusMarker.Mark>.weakObjects()
        private weak var item: (any UIFocusItem)?
        /// What had focus before the thing that has it now, for a Snackbar.
        private(set) weak var before: (any UIFocusItem)?
        /// Where it was when the system drew its highlight.
        private var drawn: CGRect?
        /// Whether the person has not scrolled away from it.
        private var isInView = false
        private var hasStarted = false
        private var showing: Task<Void, Never>?

        func start() {
            guard !hasStarted else { return }
            hasStarted = true
            NotificationCenter.default.addObserver(self, selector: #selector(focusMoved), name: UIFocusSystem.didUpdateNotification, object: nil)
        }

        func add(_ mark: DSFocusMarker.Mark) { marks.add(mark) }

        @objc private func focusMoved(_ note: Notification) {
            guard let update = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext else { return }
            showing?.cancel()
            before = item
            item = update.nextFocusedItem
            drawn = item.flatMap(Self.place)
            // A tap on a field moves nothing: the finger is already there.
            guard let item, !(item is any UITextInput && update.focusHeading.isEmpty) else { return isInView = false }
            isInView = true
            // At once, and again when the system's own scroll and the bars that stay have settled.
            show(after: [0, 60, 350])
        }

        /// Whether what has focus after the update a note tells of lies in `view`.
        static func isFocus(of note: Notification, in view: UIView?) -> Bool {
            let update = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
            return isIn(view, update?.nextFocusedItem)
        }

        /// Whether what has focus now lies in `view`.
        func isFocus(in view: UIView?) -> Bool { Self.isIn(view, item) }

        private static func isIn(_ view: UIView?, _ item: (any UIFocusItem)?) -> Bool {
            guard let view, let place = item.flatMap(place) else { return false }
            return view.convert(view.bounds, to: nil).contains(CGPoint(x: place.midX, y: place.midY))
        }

        /// After a change of size. One the person has scrolled away from stays where it is.
        func keep() {
            guard isInView, item != nil else { return }
            showing?.cancel()
            show(after: [50, 350, 500])
        }

        private func show(after waits: [Int]) {
            showing = Task { [weak self] in
                for wait in waits {
                    do { try await Task.sleep(for: .milliseconds(wait)) } catch { return }
                    guard let self, let item = self.item, isInView else { return }
                    let hasMoved = show(item)
                    // One that moved by itself, such as a row that closes when focus comes back to it from its action.
                    if let place = Self.place(of: item), let old = drawn, !hasMoved, abs(place.minX - old.minX) > 1 || abs(place.minY - old.minY) > 1 {
                        nudge(around: item)
                    }
                    drawn = Self.place(of: item)
                }
            }
        }

        private static func around(_ item: any UIFocusItem) -> [any UIFocusEnvironment] {
            sequence(first: item.parentFocusEnvironment, next: { $0?.parentFocusEnvironment }).compactMap(\.self)
        }

        private static func place(of item: any UIFocusItem) -> CGRect? {
            let around = around(item)
            guard let container = around.first?.focusItemContainer, let window = around.lazy.compactMap({ ($0 as? UIView)?.window }).first else { return nil }
            return container.coordinateSpace.convert(item.frame, to: window)
        }

        /// Whether it has scrolled.
        private func show(_ item: any UIFocusItem) -> Bool {
            let around = Self.around(item)
            guard let window = around.lazy.compactMap({ ($0 as? UIView)?.window }).first else { return false }
            return show(in: around.compactMap { $0 as? UIScrollView }, of: window) { Self.place(of: item) ?? .zero }
        }

        /// The highlight of Full Keyboard Access only looks for its place again after a scroll that ends by itself.
        private func nudge(around item: any UIFocusItem) {
            guard let scroll = Self.around(item).lazy.compactMap({ $0 as? UIScrollView }).first, !scroll.isTracking else { return }
            let place = scroll.contentOffset
            scroll.setContentOffset(CGPoint(x: place.x, y: place.y + 1), animated: false)
            scroll.setContentOffset(place, animated: true)
        }

        /// Shows a view that only looks as if it has focus, such as the day or the row the keys have moved to.
        func show(_ view: UIView) {
            guard let window = view.window else { return }
            show(in: sequence(first: view.superview, next: { $0?.superview }).compactMap { $0 as? UIScrollView }, of: window) { view.convert(view.bounds, to: nil) }
        }

        /// The inner scroll areas first. Each one moves the item, so its place is asked for again.
        @discardableResult private func show(in scrolls: [UIScrollView], of window: UIWindow, place: () -> CGRect) -> Bool {
            var hasMoved = false
            let marks = marks.allObjects.filter { $0.window === window && !$0.isCovered }
            let first = place(), middle = CGPoint(x: first.midX, y: first.midY)
            func isRound(_ mark: DSFocusMarker.Mark) -> Bool { mark.place.contains(middle) && scrolls.first.map { mark.isDescendant(of: $0) } ?? true }
            /// The smallest one round it.
            let shape = marks.filter { $0.mark.isShape && isRound($0) }.min { $0.place.area < $1.place.area }
            // The system's own scroll to what has focus counts as slowing down, and this takes its place.
            for scroll in scrolls where scroll.isScrollEnabled && !scroll.isTracking {
                let own = marks.filter { $0.scroll === scroll }
                scroll.panGestureRecognizer.addTarget(self, action: #selector(scrolled))
                guard !own.contains(where: { $0.mark == .restsItself }) else { continue }
                var place = shape?.place ?? place()
                let full = scroll.convert(scroll.bounds, to: nil), isRightToLeft = scroll.effectiveUserInterfaceLayoutDirection == .rightToLeft
                var room = scroll.convert(scroll.bounds.inset(by: scroll.adjustedContentInset), to: nil).intersection(window.bounds)
                guard !room.isNull else { continue }
                for cover in marks where cover.mark == .cover && !cover.isDescendant(of: scroll) && cover.isBeside(scroll) {
                    room = DSFocusRoom.clear(room, of: cover.place, for: place)
                }
                var isPinned = false
                for table in marks where table.isDescendant(of: scroll) && table.place.contains(CGPoint(x: place.midX, y: place.midY)) {
                    guard case let .covered(top, leading) = table.mark else { continue }
                    if table.scroll === scroll, leading > 0 {
                        if case .header(isFirst: true) = shape?.mark { isPinned = true }
                        room = CGRect(x: room.minX + (isRightToLeft ? 0 : leading), y: room.minY, width: max(0, room.width - leading), height: room.height)
                    }
                    // The header stays at the top of what is seen of the table.
                    if case .header = shape?.mark { continue }
                    room = CGRect(x: room.minX, y: room.minY + top, width: room.width, height: max(0, room.height - top))
                }
                if place.height > room.height, let heart = marks.first(where: { $0.mark == .heart && place.contains($0.place) })?.place { place = heart }
                let rolls = (x: scroll.contentSize.width > full.width + 0.5, y: scroll.contentSize.height > full.height - scroll.adjustedContentInset.vertical + 0.5)
                let x = rolls.x && !isPinned ? DSFocusRoom.missing(place.minX, place.maxX, low: room.minX, high: room.maxX, ring: Self.ring) : 0
                let y = rolls.y ? DSFocusRoom.missing(place.minY, place.maxY, low: room.minY, high: room.maxY, ring: Self.ring) : 0
                guard abs(x) > 0.5 || abs(y) > 0.5 else { continue }
                let inset = scroll.adjustedContentInset, size = scroll.contentSize
                func held(_ to: CGFloat, _ least: CGFloat, _ most: CGFloat) -> CGFloat { min(max(to, least), max(least, most)) }
                let to = CGPoint(
                    x: x == 0 ? scroll.contentOffset.x : held(scroll.contentOffset.x + x, -inset.left, size.width + inset.right - full.width),
                    y: y == 0 ? scroll.contentOffset.y : held(scroll.contentOffset.y + y, -inset.top, size.height + inset.bottom - full.height)
                )
                scroll.setContentOffset(CGPoint(x: to.x - (x == 0 ? 0 : x > 0 ? 1 : -1), y: to.y - (y == 0 ? 0 : y > 0 ? 1 : -1)), animated: false)
                // The highlight of Full Keyboard Access only follows a scroll that ends by itself, so the last unit is one.
                scroll.setContentOffset(to, animated: true)
                hasMoved = true
            }
            return hasMoved
        }

        /// The person has moved the page with a finger.
        @objc private func scrolled(_ pan: UIPanGestureRecognizer) {
            guard pan.state == .ended, let window = pan.view?.window, let place = item.flatMap(Self.place) else { return }
            showing?.cancel()
            isInView = place.intersects(window.bounds)
        }
    }

    private extension DSFocusMark {
        var isShape: Bool {
            switch self {
            case .whole, .header: true
            default: false
            }
        }
    }

    private extension CGRect {
        var area: CGFloat { width * height }
    }

    private extension UIEdgeInsets {
        var vertical: CGFloat { top + bottom }
    }

    private struct DSFocusMarkModifier: ViewModifier {
        let mark: DSFocusMark
        @Environment(\.dsIsCovered) private var isCovered

        func body(content: Content) -> some View {
            content.background { DSFocusMarker(mark: mark, isCovered: isCovered).accessibilityHidden(true) }
        }
    }

    /// Keeps a view of UIKit's at the place of what is marked.
    struct DSFocusMarker: UIViewRepresentable {
        final class Mark: UIView {
            var mark = DSFocusMark.whole
            var isCovered = false
            var place: CGRect { convert(bounds, to: nil) }
            var scroll: UIScrollView? { sequence(first: superview, next: { $0?.superview }).lazy.compactMap { $0 as? UIScrollView }.first }

            func isBeside(_ other: UIView) -> Bool {
                let box = DSFocusAnchor.Box()
                box.view = self
                return box.isBeside(other)
            }
        }

        let mark: DSFocusMark
        let isCovered: Bool

        func makeUIView(context _: Context) -> Mark {
            let view = Mark()
            view.isUserInteractionEnabled = false
            DSFocusInView.shared.add(view)
            return view
        }

        func updateUIView(_ view: Mark, context _: Context) {
            view.mark = mark
            view.isCovered = isCovered
        }
    }

    private struct DSFocusKeeper: ViewModifier {
        let look: [String]
        @Environment(\.dynamicTypeSize) private var typeSize

        func body(content: Content) -> some View {
            content
                .onAppear { DSFocusInView.shared.start() }
                .onGeometryChange(for: CGSize.self) { $0.size } action: { _ in DSFocusInView.shared.keep() }
                .onChange(of: typeSize) { DSFocusInView.shared.keep() }
                .onChange(of: look) { DSFocusInView.shared.keep() }
        }
    }
#endif
