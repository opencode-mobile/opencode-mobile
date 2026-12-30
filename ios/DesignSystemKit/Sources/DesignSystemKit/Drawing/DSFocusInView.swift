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
    /// What scrolls this brings its pages to rest itself. With a `page` in it, it comes to rest at the start of one.
    case restsItself
    /// One item of a Carousel.
    case page
    /// The actions under a row. While they are closed, focus is not sent to them.
    case actions(isClosed: Bool)
    /// Goes away by itself, so focus is not sent to it either.
    case passing
    /// A stop for a keyboard that is no control of the system's. See `dsKeyStop`.
    case stop
    /// The places of the app: a Tab Bar or a Navigation Rail. A change of width swaps one for the other.
    case places
    /// The line between two panes, and the panes while they show.
    case divider, firstPane(isShown: Bool), secondPane(isShown: Bool)
    /// The content of a table: how much of the top and of the start its header and its first column cover.
    case covered(top: CGFloat, leading: CGFloat)
}

public extension View {
    /// Says that this lies over a scroll view beside it, such as a bar of your own. What gets keyboard focus comes clear of it.
    func dsCoversScroll() -> some View { dsFocusMark(.cover) }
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

    /// Of the places where a row of pages comes to rest, the nearest one that shows all of `page`. Nil when it shows already,
    /// or fits nowhere. A page and a place are counted from the row's start, and `width` is how much of the row shows.
    static func rest(for page: ClosedRange<CGFloat>, at offset: CGFloat, width: CGFloat, rests: [CGFloat]) -> CGFloat? {
        func shows(_ place: CGFloat) -> Bool { page.lowerBound >= place - 0.5 && page.upperBound <= place + width + 0.5 }
        guard !shows(offset) else { return nil }
        return rests.filter(shows).min { abs($0 - offset) < abs($1 - offset) }
    }

    /// What is left of `room` beside something that lies over its top or its bottom.
    static func clear(_ room: CGRect, of cover: CGRect, for shape: CGRect) -> CGRect {
        guard cover.intersects(room), !cover.isEmpty, cover.minX < shape.maxX, cover.maxX > shape.minX else { return room }
        let isAbove = cover.midY < room.midY
        let top = isAbove ? max(room.minY, cover.maxY) : room.minY, bottom = isAbove ? room.maxY : min(room.maxY, cover.minY)
        return CGRect(x: room.minX, y: top, width: room.width, height: max(0, bottom - top))
    }
}

/// The order in which a person reads the blocks of a screen: beside each other from the start, or under each other from the top.
enum DSReadingOrder {
    /// - Parameter isSidewaysFirst: Whether what stands side by side is read one after the other as a whole, such as a Navigation
    ///   Rail and the page, two panes, or the cards of a Carousel. In a page, it is line by line.
    static func of(_ places: [CGRect], isSidewaysFirst: Bool = true, isRightToLeft: Bool = false) -> [Int] {
        func order(_ all: [Int]) -> [Int] {
            guard all.count > 1 else { return all }
            for isSideways in [isSidewaysFirst, !isSidewaysFirst] {
                guard let parts = cut(all, { isSideways ? places[$0].minX ... places[$0].maxX : places[$0].minY ... places[$0].maxY }) else { continue }
                return (isSideways && isRightToLeft ? parts.reversed() : parts).flatMap(order)
            }
            // One lies over another, such as a floating button over the page, or the actions of a closed row under it.
            return all.sorted { (places[$0].minY.rounded(), $0) < (places[$1].minY.rounded(), $1) }
        }
        return order(Array(places.indices))
    }

    /// Which of `count` controls gets focus when one goes: the one after the nearest that was `before` it and is still there,
    /// or else that one.
    static func next(before: Int?, count: Int) -> Int? {
        guard count > 0 else { return nil }
        return min((before ?? -1) + 1, count - 1)
    }

    /// Groups with room between them, or nil when there is none.
    private static func cut(_ all: [Int], _ side: (Int) -> ClosedRange<CGFloat>) -> [[Int]]? {
        var groups: [[Int]] = [], end = -CGFloat.infinity
        for index in all.sorted(by: { side($0).lowerBound < side($1).lowerBound }) {
            // Bars and the page between them touch.
            if side(index).lowerBound >= end - 1 { groups.append([]) }
            groups[groups.count - 1].append(index)
            end = max(end, side(index).upperBound)
        }
        return groups.count > 1 ? groups : nil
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
        /// The controls round it in reading order, for when it goes. See `DSFocusOrder`.
        private var order: DSFocusOrder?
        /// What had focus before the thing that has it now, for a Snackbar.
        private(set) weak var before: (any UIFocusItem)?
        /// Where it was when the system drew its highlight.
        private var drawn: CGRect?
        /// Whether focus moves because what had it went.
        private var isMovingOn = false
        /// Whether the person has not scrolled away from it.
        private var isInView = false
        /// What is at the top of the page while the person reads on, away from what has focus.
        private var reading: Reading?
        private var hasStarted = false
        /// Tells when what is round it grows or shrinks.
        private var sizes: [NSKeyValueObservation] = []
        private var showing: Task<Void, Never>?

        private struct Reading {
            weak var item: (any UIFocusItem)?
            weak var scroll: UIScrollView?
            /// How far it is below the top of what shows.
            let gap: CGFloat
            /// Where the page was, and how large it was then.
            let offset: CGFloat, size: CGSize
        }

        func start() {
            guard !hasStarted else { return }
            hasStarted = true
            NotificationCenter.default.addObserver(self, selector: #selector(focusMoved), name: UIFocusSystem.didUpdateNotification, object: nil)
            NotificationCenter.default.addObserver(self, selector: #selector(keyboardMoved), name: UIResponder.keyboardDidChangeFrameNotification, object: nil)
        }

        /// The system only brings the cursor clear of the on-screen keyboard. This brings all of the field, also without a
        /// focus system, and also clear of a bar that stands on the keyboard. When the keyboard goes, the bars it covered are back.
        @objc private func keyboardMoved() {
            guard let field = Self.editedField else { return keep() }
            showing?.cancel()
            isInView = item != nil
            showing = Task { [weak field] in
                for wait in [0, 100, 350] {
                    do { try await Task.sleep(for: .milliseconds(wait)) } catch { return }
                    guard let field, field.isFirstResponder else { return }
                    show(field) { Self.cursor(in: field) }
                }
            }
        }

        private static var editedField: UIView? {
            func field(in view: UIView) -> UIView? {
                if view is any UITextInput, view.isFirstResponder { return view }
                return view.subviews.lazy.compactMap(field).first
            }
            let scenes = UIApplication.shared.connectedScenes.lazy.compactMap { $0 as? UIWindowScene }
            return scenes.compactMap(\.keyWindow).compactMap(field).first
        }

        private static func cursor(in field: UIView) -> CGRect? {
            guard let input = field as? any UIView & UITextInput, let end = input.selectedTextRange?.end else { return nil }
            let place = input.caretRect(for: end)
            return place.isNull || place.isInfinite ? nil : (input.textInputView ?? input).convert(place, to: nil)
        }

        func add(_ mark: DSFocusMarker.Mark) { marks.add(mark) }

        func places(of parts: [DSFocusMark], in window: UIWindow?) -> [(mark: DSFocusMark, place: CGRect)] {
            marks.allObjects.filter { $0.window === window && parts.contains($0.mark) }.map { ($0.mark, $0.place) }
        }

        /// The part with a place of its own for focus that something at `middle` in `scrolls` belongs to. A page that scrolls on
        /// under a floating Tab Bar is not a part of it.
        func part(at middle: CGPoint, scrolls: [UIScrollView], in window: UIWindow?) -> DSFocusMark? {
            marks.allObjects.first { mark in
                switch mark.mark {
                case .places, .divider, .firstPane(isShown: true), .secondPane(isShown: true): break
                default: return false
                }
                guard mark.window === window, mark.place.contains(middle) else { return false }
                return mark.mark != .places || scrolls.allSatisfy { mark.isDescendant(of: $0) || mark.place.insetBy(dx: -1, dy: -1).contains($0.convert($0.bounds, to: nil)) }
            }?.mark
        }

        /// Asks the stop at a place to take focus itself.
        func take(at place: CGRect, in window: UIWindow?) {
            marks.allObjects.first { $0.window === window && $0.mark == .stop && $0.place.contains(CGPoint(x: place.midX, y: place.midY)) }?.take?()
        }

        /// Where the controls are that focus is not sent to.
        func skipped(in window: UIWindow?) -> [CGRect] {
            marks.allObjects.filter { $0.window === window }.compactMap { mark in
                switch mark.mark {
                case .actions(isClosed: true): mark.place
                // It may still be on its way in.
                case .passing: mark.place.insetBy(dx: 0, dy: -mark.bounds.height)
                default: nil
                }
            }
        }

        @objc private func focusMoved(_ note: Notification) {
            guard let update = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext else { return }
            showing?.cancel()
            sizes = []
            reading = nil
            before = item
            item = update.nextFocusedItem
            // The system has picked something itself, or nothing, because what had focus went. That is not the next control.
            if let order, !order.isMoving, order.isGone, order.isOnSamePage(item) { return controlWent() }
            let isAway = order?.isAway ?? false, isMovingOn = isMovingOn
            self.isMovingOn = false
            // Focus can come back to a row that its own action has just removed. Then it goes on from where it was before.
            if let found = item.flatMap(DSFocusOrder.init) { order = found } else if item == nil || !(order?.isGone ?? false) { order = nil }
            if let item { DSFocusEnd.watch(item) { DSFocusInView.shared.controlWent() } }
            drawn = item.flatMap(Self.place)
            // A tap on a field moves nothing: the finger is already there.
            guard let item, !(item is any UITextInput && update.focusHeading.isEmpty) else { return isInView = false }
            controlWent()
            // Nobody asked to go back there.
            guard !(isMovingOn && isAway) else {
                order?.isAway = true
                return isInView = false
            }
            isInView = true
            // A list that opens above its button pushes the button away.
            sizes = Self.around(item).compactMap { $0 as? UIScrollView }.map { scroll in
                scroll.observe(\.contentSize, options: [.old, .new]) { _, change in
                    guard change.oldValue != change.newValue else { return }
                    Task { @MainActor in DSFocusInView.shared.keep() }
                }
            }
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

        var hasFocus: Bool { item != nil }

        /// A control has been taken away. When it had focus the system says nothing about it and leaves focus there, so this
        /// gives it to the next one.
        func controlWent() {
            guard order != nil else { return }
            Task {
                // Once what takes its place is drawn, and focus that is on its way has come.
                repeat {
                    do { try await Task.sleep(for: .milliseconds(20)) } catch { return }
                } while order?.isMoving ?? false
                guard let order, order.isGone else { return }
                isMovingOn = order.moveOn()
            }
        }

        /// After a change of size. One the person has scrolled away from stays where it is.
        func keep() {
            controlWent()
            guard item != nil, isInView || reading != nil else { return }
            showing?.cancel()
            guard !isInView else { return show(after: [50, 350, 500]) }
            showing = Task { [weak self] in
                for wait in [50, 350] {
                    do { try await Task.sleep(for: .milliseconds(wait)) } catch { return }
                    self?.readOn()
                }
            }
        }

        /// Notes the first thing that starts below the top of `scroll`. Full Keyboard Access knows the texts too. Only the
        /// person's own scrolling comes here, so a layout that is too short for the place does not lose it.
        private func note(in scroll: UIScrollView) {
            reading = nil
            guard let window = scroll.window, let root = DSFocusAreaController.around(scroll)?.view else { return }
            let top = Self.top(of: scroll)
            let all = DSFocusItems.all(in: root, of: window).filter { found in
                found.place.minY >= top - 1 && Self.around(found.item).contains { $0 === scroll }
            }
            let first = all.min { $0.place.minY < $1.place.minY }
            reading = Reading(item: first?.item, scroll: scroll, gap: (first?.place.minY ?? top) - top, offset: scroll.contentOffset.y, size: scroll.contentSize)
        }

        /// Puts that back at the top after a new layout.
        private func readOn() {
            guard let reading, let scroll = reading.scroll, !scroll.isTracking else { return }
            let inset = scroll.adjustedContentInset, least = -inset.top
            let place: CGFloat
            if scroll.contentSize == reading.size {
                place = reading.offset
            } else if let now = reading.item.flatMap(Self.place) {
                place = scroll.contentOffset.y + now.minY - reading.gap - Self.top(of: scroll)
            } else {
                return
            }
            let to = min(max(place, least), max(least, scroll.contentSize.height + inset.bottom - scroll.bounds.height))
            if abs(to - scroll.contentOffset.y) > 0.5 { scroll.setContentOffset(CGPoint(x: scroll.contentOffset.x, y: to), animated: false) }
        }

        private static func top(of scroll: UIScrollView) -> CGFloat {
            scroll.convert(scroll.bounds.inset(by: scroll.adjustedContentInset), to: nil).minY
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

        static func around(_ item: any UIFocusItem) -> [any UIFocusEnvironment] {
            sequence(first: item.parentFocusEnvironment, next: { $0?.parentFocusEnvironment }).compactMap(\.self)
        }

        static func place(of item: any UIFocusItem) -> CGRect? {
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
        /// - Parameter heart: The part of it to show when all of it is larger than the room.
        func show(_ view: UIView, heart: () -> CGRect? = { nil }) {
            guard let window = view.window else { return }
            show(in: sequence(first: view.superview, next: { $0?.superview }).compactMap { $0 as? UIScrollView }, of: window, heart: heart) { view.convert(view.bounds, to: nil) }
        }

        /// The inner scroll areas first. Each one moves the item, so its place is asked for again.
        @discardableResult private func show(
            in scrolls: [UIScrollView], of window: UIWindow, heart: () -> CGRect? = { nil }, place: () -> CGRect
        ) -> Bool {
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
                guard !own.contains(where: { $0.mark == .restsItself }) else {
                    hasMoved = turn(scroll, to: middle, pages: own.filter { $0.mark == .page }.map(\.place)) || hasMoved
                    continue
                }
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
                if place.height > room.height {
                    place = heart() ?? marks.first { $0.mark == .heart && place.contains($0.place) }?.place ?? place
                }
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
                move(scroll, to: to)
                hasMoved = true
            }
            return hasMoved
        }

        /// The highlight of Full Keyboard Access only follows a scroll that ends by itself, so the last unit is one.
        private func move(_ scroll: UIScrollView, to: CGPoint) {
            let from = scroll.contentOffset
            func unit(_ way: CGFloat) -> CGFloat { way == 0 ? 0 : way > 0 ? 1 : -1 }
            scroll.setContentOffset(CGPoint(x: to.x - unit(to.x - from.x), y: to.y - unit(to.y - from.y)), animated: false)
            scroll.setContentOffset(to, animated: true)
        }

        /// Shows all of the page that `middle` is on. The system would only slide to the control in it.
        private func turn(_ scroll: UIScrollView, to middle: CGPoint, pages: [CGRect]) -> Bool {
            let full = scroll.convert(scroll.bounds, to: nil), inset = scroll.adjustedContentInset
            let isRightToLeft = scroll.effectiveUserInterfaceLayoutDirection == .rightToLeft
            guard let page = pages.first(where: { $0.minX <= middle.x && middle.x <= $0.maxX }) else { return false }
            let least = -inset.left, most = max(least, scroll.contentSize.width + inset.right - full.width), now = scroll.contentOffset.x
            let rests = pages.map { min(most, max(least, now + (isRightToLeft ? $0.maxX - full.maxX + inset.right : $0.minX - full.minX - inset.left))) }
            let shown = page.offsetBy(dx: now - full.minX, dy: 0)
            guard let to = DSFocusRoom.rest(for: shown.minX ... shown.maxX, at: now, width: full.width, rests: rests), abs(to - now) > 0.5 else { return false }
            move(scroll, to: CGPoint(x: to, y: scroll.contentOffset.y))
            return true
        }

        /// The person has moved the page with a finger. It goes on for a while after the finger is gone.
        @objc private func scrolled(_ pan: UIPanGestureRecognizer) {
            guard pan.state == .ended, let scroll = pan.view as? UIScrollView else { return }
            showing?.cancel()
            showing = Task { [weak self, weak scroll] in
                while scroll?.isDecelerating ?? false {
                    do { try await Task.sleep(for: .milliseconds(50)) } catch { return }
                }
                guard let self, let item, let scroll, !Task.isCancelled else { return }
                isInView = Self.isInView(item)
                order?.isAway = !isInView
                if isInView { reading = nil } else { note(in: scroll) }
            }
        }

        /// Whether some of it shows in every scroll area round it.
        private static func isInView(_ item: any UIFocusItem) -> Bool {
            guard let place = place(of: item) else { return false }
            return around(item).compactMap { $0 as? UIScrollView }.allSatisfy { scroll in
                let room = scroll.convert(scroll.bounds.inset(by: scroll.adjustedContentInset), to: nil).intersection(scroll.window?.bounds ?? .zero)
                return !room.isNull && place.intersects(room)
            }
        }
    }

    /// What can take focus in a part of the window.
    @MainActor enum DSFocusItems {
        static func all(in environment: any UIFocusEnvironment, of window: UIWindow?, reach: CGFloat = 0) -> [(item: any UIFocusItem, place: CGRect)] {
            guard let container = environment.focusItemContainer, let window else { return [] }
            let area = window.convert(window.bounds.insetBy(dx: -reach, dy: -reach), to: container.coordinateSpace)
            return container.focusItems(in: area).flatMap { item in
                (item.canBecomeFocused ? [(item, container.coordinateSpace.convert(item.frame, to: window))] : []) + all(in: item, of: window, reach: reach)
            }
        }

        /// Full Keyboard Access lists the texts between the controls too, and passes them over.
        static func isControl(_ item: any UIFocusItem) -> Bool {
            guard let object = item as? NSObject else { return true }
            // Full Keyboard Access can only press what has a label.
            if DSFullKeyboardAccess.isOn, !(item is any UITextInput), object.accessibilityLabel == nil { return false }
            let traits = object.accessibilityTraits
            if traits.contains(.notEnabled) { return false }
            return !traits.isDisjoint(with: [.button, .link, .adjustable, .searchField]) || traits.isDisjoint(with: [.staticText, .header, .image])
        }

        /// The controls in reading order without those that focus is not sent to. `own` stays.
        static func reachable(in root: UIView, reach: CGFloat, with own: (any UIFocusItem)? = nil) -> [(item: any UIFocusItem, place: CGRect)] {
            let skipped = DSFocusInView.shared.skipped(in: root.window)
            return inOrder(in: root, reach: reach).filter { found in
                found.item === own || !skipped.contains {
                    // Closed actions are as wide as their row, which is not hidden itself.
                    $0.insetBy(dx: -1, dy: -1).contains(found.place) && found.place.width < $0.width - 1
                }
            }
        }

        /// The controls in `root` in reading order. What scrolls together is one block, such as the page, a pane or a row of chips.
        static func inOrder(in root: UIView, reach: CGFloat) -> [(item: any UIFocusItem, place: CGRect)] {
            var seen: Set<ObjectIdentifier> = []
            let found = all(in: root, of: root.window, reach: reach).filter { seen.insert(ObjectIdentifier($0.item)).inserted && isControl($0.item) }
            let isRightToLeft = root.effectiveUserInterfaceLayoutDirection == .rightToLeft
            typealias Stop = (item: any UIFocusItem, place: CGRect, scrolls: [UIScrollView])
            func order(_ stops: [Stop], in scroll: UIScrollView?) -> [Stop] {
                var blocks: [(scroll: UIScrollView?, place: CGRect, stops: [Stop])] = []
                for var stop in stops {
                    guard let inner = stop.scrolls.popLast() else { blocks.append((nil, stop.place, [stop])); continue }
                    if let index = blocks.firstIndex(where: { $0.scroll === inner }) { blocks[index].stops.append(stop); continue }
                    blocks.append((inner, inner.convert(inner.bounds.inset(by: inner.adjustedContentInset), to: nil), [stop]))
                }
                let isRow = scroll.map { $0.contentSize.width > $0.bounds.width + 0.5 } ?? true
                return DSReadingOrder.of(blocks.map(\.place), isSidewaysFirst: isRow, isRightToLeft: isRightToLeft).flatMap { index in
                    blocks[index].scroll.map { order(blocks[index].stops, in: $0) } ?? blocks[index].stops
                }
            }
            // The outermost scroll area is last.
            let stops: [Stop] = found.map { ($0.item, $0.place, DSFocusInView.around($0.item).compactMap { $0 as? UIScrollView }) }
            return order(stops, in: nil).map { ($0.item, $0.place) }
        }
    }

    /// The controls on a page or in an overlay in reading order, as they were when one of them got focus.
    @MainActor private final class DSFocusOrder {
        private struct Stop { weak var item: (any UIFocusItem)? }
        private struct Scroll { weak var view: UIScrollView? }

        /// How far outside the window it looks.
        private static let reach: CGFloat = 4000
        private weak var root: UIView?
        private weak var item: (any UIFocusItem)?
        private let scrolls: [Scroll]
        /// The controls before it.
        private let before: [Stop]
        private let isAbove: Bool
        /// What it was a part of, when that has another place for focus than the next control.
        private let part: DSFocusMark?
        /// The chosen row of the first pane, for the divider and the second pane: a list that is alone shows no choice.
        private weak var chosen: (any UIFocusItem)?
        /// Whether the person has scrolled away from it.
        var isAway = false

        init?(_ item: any UIFocusItem) {
            let around = DSFocusInView.around(item).lazy.compactMap { $0 as? UIResponder }.first, area = DSFocusAreaController.around(around)
            guard let root = area?.view, let own = Self.place(of: item, in: root) else { return nil }
            isAbove = own.midY < (area?.controlsEnd ?? 0)
            let near = Self.controls(in: root, isAbove: isAbove, with: item)
            guard let place = near.firstIndex(where: { $0 === item }) else { return nil }
            let round = DSFocusInView.around(item).compactMap { $0 as? UIScrollView }
            part = DSFocusInView.shared.part(at: CGPoint(x: own.midX, y: own.midY), scrolls: round, in: root.window)
            if part == .divider || part == .secondPane(isShown: true) { chosen = Self.chosen(among: near, in: [.firstPane(isShown: true)], root) }
            self.root = root
            self.item = item
            scrolls = round.map(Scroll.init)
            before = near[..<place].map(Stop.init)
        }

        private static func place(of item: any UIFocusItem, in root: UIView) -> CGRect? {
            DSFocusItems.all(in: root, of: root.window, reach: reach).first { $0.item === item }?.place
        }

        /// The controls above the page of a host are a place of their own.
        private static func controls(in root: UIView, isAbove: Bool, with own: (any UIFocusItem)? = nil) -> [any UIFocusItem] {
            let end = DSFocusAreaController.around(root)?.controlsEnd ?? 0
            return DSFocusItems.reachable(in: root, reach: reach, with: own).filter { ($0.place.midY < end) == isAbove }.map(\.item)
        }

        /// The control that is marked as chosen in one of those parts, if they are drawn.
        private static func chosen(among controls: [any UIFocusItem], in parts: [DSFocusMark], _ root: UIView) -> (any UIFocusItem)? {
            inside(parts, controls, root).first { ($0 as? NSObject)?.accessibilityTraits.contains(.selected) ?? false }
        }

        private static func inside(_ parts: [DSFocusMark], _ controls: [any UIFocusItem], _ root: UIView) -> [any UIFocusItem] {
            let places = DSFocusInView.shared.places(of: parts, in: root.window).map(\.place)
            return controls.filter { item in place(of: item, in: root).map { own in places.contains { $0.contains(CGPoint(x: own.midX, y: own.midY)) } } ?? false }
        }

        func isOnSamePage(_ item: (any UIFocusItem)?) -> Bool {
            guard let item else { return true }
            return DSFocusAreaController.around(DSFocusInView.around(item).lazy.compactMap { $0 as? UIResponder }.first)?.view === root
        }

        var isMoving: Bool { DSFocusAreaController.around(root)?.isMoving ?? false }

        /// Whether it is not on the page any more. One that a lazy list lets go while a finger scrolls it away is not gone.
        var isGone: Bool {
            guard let root, !scrolls.contains(where: { $0.view.map { $0.isTracking || $0.isDecelerating } ?? false }) else { return false }
            guard let item else { return true }
            return Self.place(of: item, in: root) == nil
        }

        /// Where the part it was in has a place for focus.
        /// - Parameter nearest: The nearest control before it that is still there.
        private func own(among now: [any UIFocusItem], after nearest: Int?, _ root: UIView) -> (any UIFocusItem)? {
            switch part {
            case .places: Self.chosen(among: now, in: [.places], root)
            // A pane that still shows has only lost the control, such as its Back button, and keeps focus.
            case .firstPane where DSFocusInView.shared.places(of: [.firstPane(isShown: false)], in: root.window).isEmpty,
                 .secondPane where DSFocusInView.shared.places(of: [.secondPane(isShown: false)], in: root.window).isEmpty:
                first(of: Self.inside([.firstPane(isShown: true), .secondPane(isShown: true)].filter { $0 == part }, now, root), unlessIn: nearest.map { now[$0] })
            case .divider, .firstPane, .secondPane:
                chosen.flatMap { row in now.first { $0 === row } } ?? Self.inside([.firstPane(isShown: true), .secondPane(isShown: true)], now, root).first
            default: nil
            }
        }

        private func first(of controls: [any UIFocusItem], unlessIn nearest: (any UIFocusItem)?) -> (any UIFocusItem)? {
            controls.contains { $0 === nearest } ? nil : controls.first
        }

        /// Gives focus to what stands in its place now, which is the next control, or to the one before when there is none.
        /// Returns whether there is one.
        func moveOn() -> Bool {
            guard let root, let area = DSFocusAreaController.around(root) else { return false }
            let now = Self.controls(in: root, isAbove: isAbove)
            func index(of stop: Stop) -> Int? { now.firstIndex { $0 === stop.item } }
            let nearest = before.lazy.reversed().compactMap(index).first
            guard let next = DSReadingOrder.next(before: nearest, count: now.count) else { return false }
            area.moveFocus(to: own(among: now, after: nearest, root) ?? now[next])
            // Full Keyboard Access would still go to what is gone.
            UIAccessibility.post(notification: .layoutChanged, argument: nil)
            return true
        }
    }

    /// Tells when what has focus is freed, which is when SwiftUI has taken its view away.
    private final class DSFocusEnd: @unchecked Sendable {
        @MainActor private static var key: UInt8 = 0
        private let action: @MainActor @Sendable () -> Void

        private init(_ action: @escaping @MainActor @Sendable () -> Void) { self.action = action }

        @MainActor static func watch(_ item: any UIFocusItem, action: @escaping @MainActor @Sendable () -> Void) {
            objc_setAssociatedObject(item, &key, DSFocusEnd(action), .OBJC_ASSOCIATION_RETAIN)
        }

        deinit {
            let action = action
            Task { @MainActor in action() }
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
            var take: (() -> Void)?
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
        /// Gives focus to a `stop`.
        var take: (() -> Void)?

        func makeUIView(context _: Context) -> Mark {
            let view = Mark()
            view.isUserInteractionEnabled = false
            DSFocusInView.shared.add(view)
            return view
        }

        func updateUIView(_ view: Mark, context _: Context) {
            view.mark = mark
            view.isCovered = isCovered
            view.take = take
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
