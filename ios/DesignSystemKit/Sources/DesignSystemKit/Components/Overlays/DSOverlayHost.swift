import SwiftUI

public extension View {
    /// Sheets, dialogs and menus opened inside stay in this view's area and block only this view. The `controls`
    /// go above it and can still be tapped; the keyboard and VoiceOver stay inside what is open. Without a host
    /// overlays cover the window, which is right for an app; this is for showing a whole screen as a part of another,
    /// as the playground does.
    ///
    /// `front` goes over whatever is open, in this view's area, such as a Snackbar that must stay in sight.
    ///
    /// The view, the controls and the front get the theme and the system's settings. Give them your own environment objects inside.
    ///
    /// `maxSize` keeps this view and its overlays in the middle of a larger area, as on a tablet.
    func dsOverlayHost(
        maxSize: CGSize? = nil, @ViewBuilder controls: () -> some View, @ViewBuilder front: () -> some View = { EmptyView() }
    ) -> some View { DSOverlayHost(maxSize: maxSize, controls: controls(), front: front(), content: self) }

    /// Overlays opened inside stay in one of `count` equal parts of the `dsOverlayHost` around, side by side, so the same thing
    /// can be open in each.
    func dsOverlayPane(_ index: Int, of count: Int) -> some View {
        environment(\.dsOverlayPane, count > 1 ? DSOverlayPane(index: index, count: count) : nil)
    }

    /// Lets the components in this view move keyboard focus: to the next control when one goes away, to the divider when a
    /// pane closes. Put it once round an app's root view. A view with `dsOverlayHost` has it already.
    ///
    /// The view gets the theme and the system's settings. Give it your own environment objects inside.
    @ViewBuilder func dsFocusHost() -> some View {
        #if os(iOS)
            DSFocusArea { _ in self }.ignoresSafeArea()
        #else
            self
        #endif
    }
}

private struct DSOverlayHost<Controls: View, Front: View, Content: View>: View {
    let maxSize: CGSize?
    let controls: Controls
    let front: Front
    let content: Content
    @State private var isCovered = false

    var body: some View {
        #if os(iOS)
            // The area keeps its own safe area and moves for the keyboard by itself.
            DSFocusArea { focus in
                VStack(spacing: 0) {
                    VStack(spacing: 0) { controls }
                        .dsHidesContent(isCovered)
                        .onGeometryChange(for: CGFloat.self) { $0.frame(in: .global).maxY } action: { focus.controlsEnd = $0 }
                    DSOverlayHostLayers(content: content) {
                        focus.overlaysChanged(isCovered: $0)
                        isCovered = $0
                    }
                        .overlay { front }
                        .modifier(DSHeldSize(maxSize: maxSize))
                }
            }
            .ignoresSafeArea()
        #else
            VStack(spacing: 0) {
                controls
                DSOverlayHostLayers(content: content) { _ in }.overlay { front }.modifier(DSHeldSize(maxSize: maxSize))
            }
        #endif
    }
}

/// Cuts what it keeps small, or an overlay on its way in would show beside it.
private struct DSHeldSize: ViewModifier {
    let maxSize: CGSize?

    func body(content: Content) -> some View {
        content
            .frame(maxWidth: maxSize?.width ?? .infinity, maxHeight: maxSize?.height ?? .infinity)
            .clipShape(DSOptionalClip(shape: maxSize == nil ? nil : dsShape(0)))
            .frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

private struct DSOverlayHostLayers<Content: View>: View {
    let content: Content
    /// Runs when an overlay opens or is gone, with whether any is left.
    let onChange: (_ isCovered: Bool) -> Void
    @State private var isCovered = false

    var body: some View {
        content
            .environment(\.dsHasOverlayHost, true)
            .environment(\.dsIsCovered, isCovered)
            .dsBusy(isCovered)
            .dsHidesContent(isCovered)
            .overlayPreferenceValue(DSHostedOverlays.self) { overlays in
                ZStack { ForEach(overlays) { overlay in overlay.view.modifier(DSInPane(pane: overlay.pane)) } }
                    .onChange(of: overlays.map(\.id)) {
                        // Before the page is disabled, while the button that opened the overlay still has focus.
                        onChange(!overlays.isEmpty)
                        isCovered = !overlays.isEmpty
                    }
            }
    }
}

struct DSHostedOverlay: Identifiable {
    let id: Namespace.ID
    let view: AnyView
    var pane: DSOverlayPane?
}

struct DSOverlayPane: Equatable {
    let index, count: Int
}

private struct DSInPane: ViewModifier {
    let pane: DSOverlayPane?

    func body(content: Content) -> some View {
        if let pane {
            GeometryReader { area in
                let width = area.size.width / CGFloat(pane.count)
                // Cut, or one on its way in would show beside its part.
                content.frame(width: width, height: area.size.height).clipped().offset(x: width * CGFloat(pane.index))
            }
        } else {
            content
        }
    }
}

struct DSHostedOverlays: PreferenceKey {
    static var defaultValue: [DSHostedOverlay] { [] }
    static func reduce(value: inout [DSHostedOverlay], nextValue: () -> [DSHostedOverlay]) { value += nextValue() }
}

extension EnvironmentValues {
    @Entry var dsHasOverlayHost = false
    @Entry var dsOverlayPane: DSOverlayPane?
}

/// Marks the control behind which it lies as the one that gets keyboard focus when its overlay opens.
struct DSFirstFocus: View {
    var body: some View {
        #if os(iOS)
            DSFirstFocusMark().accessibilityHidden(true)
        #endif
    }
}

#if os(iOS)
    private struct DSFirstFocusMark: UIViewRepresentable {
        final class Mark: UIView {}

        func makeUIView(context _: Context) -> Mark {
            let mark = Mark()
            mark.isUserInteractionEnabled = false
            return mark
        }

        func updateUIView(_: Mark, context _: Context) {}
    }

    /// A part of the window that can move keyboard focus between its own controls.
    ///
    /// UIKit only takes such a request from a view that contains what has focus, and SwiftUI has no call for buttons
    /// that Full Keyboard Access can still reach. So the page and its overlays get a hosting controller to ask from.
    private struct DSFocusArea<Content: View>: UIViewControllerRepresentable {
        @ViewBuilder let content: (DSFocusAreaController) -> Content

        func makeUIViewController(context: Context) -> DSFocusAreaController {
            let controller = DSFocusAreaController(rootView: AnyView(EmptyView()))
            controller.view.backgroundColor = .clear
            update(controller, context)
            return controller
        }

        func updateUIViewController(_ controller: DSFocusAreaController, context: Context) { update(controller, context) }

        private func update(_ controller: DSFocusAreaController, _ context: Context) {
            withTransaction(context.transaction) {
                // One by one: with a copy of the whole environment, VoiceOver finds nothing in the area.
                let outer = context.environment
                controller.rootView = AnyView(content(controller)
                    .environment(\.dsTheme, outer.dsTheme)
                    .environment(\.colorScheme, outer.colorScheme)
                    .environment(\.dsDrawsGlass, outer.dsDrawsGlass)
                    .environment(\.dynamicTypeSize, outer.dynamicTypeSize)
                    .environment(\.dsTextBounds, outer.dsTextBounds)
                    .environment(\.layoutDirection, outer.layoutDirection)
                    .environment(\.locale, outer.locale)
                    .environment(\.openURL, outer.openURL)
                    .disabled(!outer.isEnabled))
            }
        }
    }

    final class DSFocusAreaController: UIHostingController<AnyView> {
        /// How far down the window the controls above the page that `view` is on reach. Without any it is no limit.
        static func controlsEnd(above view: UIView) -> CGFloat {
            let end = around(view)?.controlsEnd ?? 0
            return end > 0 ? end : -.infinity
        }

        /// The one round a view. Nil in an app without a host.
        static func around(_ view: UIResponder?) -> DSFocusAreaController? {
            sequence(first: view, next: { $0?.next }).lazy.compactMap { $0 as? DSFocusAreaController }.first
        }

        /// What had focus when the first overlay opened, or the control above the page that opened the next one.
        private weak var opener: (any UIFocusItem)?
        /// Where focus goes when UIKit asks this area.
        private weak var target: (any UIFocusItem)?
        private var isCovered = false
        /// How far down the window the controls above the page reach.
        var controlsEnd: CGFloat = 0
        private var move: Task<Void, Never>?

        override var preferredFocusEnvironments: [any UIFocusEnvironment] {
            target.map { [$0] } ?? super.preferredFocusEnvironments
        }

        override func viewDidLoad() {
            super.viewDidLoad()
            NotificationCenter.default.addObserver(self, selector: #selector(moveFailed), name: UIFocusSystem.movementDidFailNotification, object: nil)
        }

        override func viewDidAppear(_ animated: Bool) {
            super.viewDidAppear(animated)
            beginAtFirstStop()
        }

        /// Full Keyboard Access starts at a control of its own choice, such as a search field, and before what lies over the screen is
        /// there. A field that has the cursor keeps it.
        private func beginAtFirstStop() {
            guard DSFullKeyboardAccess.isOn else { return }
            move = Task {
                defer { if !Task.isCancelled { move = nil } }
                for _ in 0 ..< 20 {
                    do { try await Task.sleep(for: .milliseconds(50)) } catch { return }
                    guard let system = UIFocusSystem.focusSystem(for: self), let stop = firstStop else { continue }
                    if system.focusedItem === stop { return }
                    target = stop
                    system.requestFocusUpdate(to: self)
                    system.updateFocusIfNeeded()
                    target = nil
                    if system.focusedItem === stop { return }
                }
            }
        }

        override func didUpdateFocus(in context: UIFocusUpdateContext, with coordinator: UIFocusAnimationCoordinator) {
            super.didUpdateFocus(in: context, with: coordinator)
            // Afterwards, since the system tries others by itself when it is refused.
            guard let item = tabStop(in: context), item !== context.nextFocusedItem else { return }
            correct(to: item)
        }

        /// From a first stop beside the others the system may find none.
        @objc private func moveFailed(_ note: Notification) {
            guard let context = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext, let item = tabStop(in: context) else { return }
            correct(to: item)
        }

        private func correct(to item: any UIFocusItem) {
            move?.cancel()
            // Not during the system's own update.
            move = Task {
                defer { if !Task.isCancelled { move = nil } }
                guard !Task.isCancelled, let system = UIFocusSystem.focusSystem(for: self), system.focusedItem !== item else { return }
                // A field keeps the cursor otherwise, and takes the next key.
                if !(item is any UITextInput) { view.window?.endEditing(false) }
                target = item
                system.requestFocusUpdate(to: self)
                system.updateFocusIfNeeded()
                target = nil
            }
        }

        /// Where Tab goes when something over the screen is the first stop. Nil when that is the system's to say.
        private func tabStop(in context: UIFocusUpdateContext) -> (any UIFocusItem)? {
            // Round the end it says `first`, and `last` the other way.
            let isForward = !context.focusHeading.isDisjoint(with: [.next, .first])
            guard isForward || !context.focusHeading.isDisjoint(with: [.previous, .last]), DSFullKeyboardAccess.isOn,
                  let first = firstStop, let from = context.previouslyFocusedItem ?? UIFocusSystem.focusSystem(for: self)?.focusedItem else { return nil }
            let stops = [first] + DSFocusItems.reachable(in: view, reach: 4000).map(\.item).filter { $0 !== first }
            guard let index = stops.firstIndex(where: { $0 === from }) else { return nil }
            var names: [String] = []
            let groups = stops.enumerated().map { place, item in
                // Whatever group the system has the first one in, it is a stop of its own.
                let name = place == 0 ? "" : Self.group(of: item)
                if let known = names.firstIndex(of: name) { return known }
                names.append(name)
                return names.count - 1
            }
            return stops[DSTabRing.next(from: index, groups: groups, offered: stops.firstIndex { $0 === context.nextFocusedItem }, isForward: isForward)]
        }

        private static func group(of item: any UIFocusItem) -> String {
            ([item] + DSFocusInView.around(item)).lazy.compactMap { $0.focusGroupIdentifier ?? nil }.first ?? "page"
        }

        /// The control over the screen that asks to be the first. The area nearest to it is the one that sends focus there and on from
        /// there: UIKit takes no request from an area that focus has left.
        private var firstStop: (any UIFocusItem)? {
            guard let window = view.window, let mark = DSAboveScreenMark.Mark.marks(in: window).first(where: \.isFirstStop) else { return nil }
            let middle = CGPoint(x: mark.place.midX, y: mark.place.midY)
            let there = DSFocusItems.all(in: window, of: window).filter { $0.place.contains(middle) }
            guard let stop = there.min(by: { $0.place.height < $1.place.height })?.item else { return nil }
            return DSFocusInView.around(stop).lazy.compactMap { $0 as? DSFocusAreaController }.first === self ? stop : nil
        }

        /// Focus goes into an overlay that opens, and back to the opener when the last one is gone. Without a
        /// keyboard nothing has focus, and nothing happens.
        func overlaysChanged(isCovered: Bool) {
            guard let system = UIFocusSystem.focusSystem(for: self) else { return }
            if isCovered, let focused = system.focusedItem, !self.isCovered || isControl(focused) { opener = focused }
            self.isCovered = isCovered
            holdControls(isCovered)
            guard let opener else { return }
            moveFocus(to: isCovered ? nil : opener, in: system)
        }

        /// What had focus when the second pane of a stacked Split Pane opened.
        private weak var paneOpener: (any UIFocusItem)?

        /// Focus goes to the first control of the page that opens, and back to what opened it.
        func paneChanged(toSecondary: Bool) {
            guard let system = UIFocusSystem.focusSystem(for: self), let focused = system.focusedItem else { return }
            if toSecondary { paneOpener = focused } else if paneOpener == nil { return }
            moveFocus(to: toSecondary ? nil : paneOpener, in: system)
        }

        /// Focus goes back to what had it before it came to a control in `view`.
        func returnFocus(from view: UIView?) {
            guard let view, let system = UIFocusSystem.focusSystem(for: self), let focused = system.focusedItem, let before = DSFocusInView.shared.before,
                  items(in: self.view).contains(where: { $0.item === focused && view.convert(view.bounds, to: nil).contains(CGPoint(x: $0.place.midX, y: $0.place.midY)) })
            else { return }
            moveFocus(to: before, in: system)
        }

        /// Whether focus is on its way to a control.
        var isMoving: Bool { move != nil }

        func moveFocus(to item: any UIFocusItem) {
            guard let system = UIFocusSystem.focusSystem(for: self) else { return }
            moveFocus(to: item, in: system)
        }

        /// Focus goes to the control in `view`, before the one that has it closes.
        func moveFocus(toControlIn view: UIView) {
            guard let system = UIFocusSystem.focusSystem(for: self) else { return }
            let to = view.convert(view.bounds, to: nil)
            let there = items(in: self.view).filter { $0.place.contains(CGPoint(x: to.midX, y: to.midY)) }
            var found = there.filter { abs($0.place.height - to.height) < 1 }
            // A small button is larger for a finger than it is drawn.
            if found.isEmpty, let least = there.map(\.place.height).min() { found = there.filter { $0.place.height == least } }
            // Full Keyboard Access can only press the one with a label.
            guard let item = (found.first { ($0.item as? NSObject)?.accessibilityLabel != nil } ?? found.first)?.item else { return }
            moveFocus(to: item, in: system)
        }

        /// Focus goes to the control that is about at `place` in the window.
        func moveFocus(to place: CGRect) {
            guard let system = UIFocusSystem.focusSystem(for: self), system.focusedItem != nil else { return }
            func shared(_ other: CGRect) -> CGFloat {
                let common = place.intersection(other)
                return common.isNull ? 0 : common.width * common.height / max(place.width * place.height, other.width * other.height)
            }
            guard let best = items(in: view).max(by: { shared($0.place) < shared($1.place) }), shared(best.place) > 0.5 else { return }
            moveFocus(to: best.item, in: system)
        }

        /// To the first control there is without an `opener`.
        private func moveFocus(to opener: (any UIFocusItem)?, in system: UIFocusSystem) {
            target = opener
            move?.cancel()
            move = Task {
                defer { if !Task.isCancelled { move = nil } }
                // What was covered can take focus a few frames later, and what has opened once it stands still.
                var last: CGRect?
                for turn in 0 ..< 30 {
                    do { try await Task.sleep(for: .milliseconds(50)) } catch { return }
                    if opener == nil {
                        // After a while it moves no more, and has its first control further down, where it scrolls.
                        let first = firstOverlayItem(isInSight: turn < 10)
                        if let first, first.place == last { target = first.item }
                        last = first?.place
                    }
                    if opener?.canBecomeFocused ?? (target != nil) { break }
                }
                guard target != nil else { return }
                system.requestFocusUpdate(to: self)
                system.updateFocusIfNeeded()
                if system.focusedItem == nil, let target { take(target) }
                target = nil
            }
        }

        /// Without Full Keyboard Access, UIKit gives nothing focus on request once nothing has it.
        private func take(_ item: any UIFocusItem) {
            if let field = item as? any UIView & UITextInput {
                field.becomeFirstResponder()
            } else if let place = DSFocusInView.place(of: item) {
                DSFocusInView.shared.take(at: place, in: view.window)
            }
        }

        /// A row of controls that scrolls would stay a stop for Tab with nothing in it.
        private func holdControls(_ isHeld: Bool) {
            func scrollViews(in view: UIView) -> [UIScrollView] { ((view as? UIScrollView).map { [$0] } ?? []) + view.subviews.flatMap(scrollViews) }
            for scroll in scrollViews(in: view) where scroll.convert(scroll.bounds, to: nil).midY < controlsEnd { scroll.allowsKeyboardScrolling = !isHeld }
        }

        private static func editedField(in view: UIView) -> UIView? {
            if view is any UITextInput, view.isFirstResponder { return view }
            return view.subviews.lazy.compactMap(editedField).first
        }

        /// By its middle: the place for a finger can reach under the last row of controls.
        private func isControl(_ item: any UIFocusItem) -> Bool {
            items(in: view).contains { $0.item === item && $0.place.midY < controlsEnd }
        }

        private static func mark(in view: UIView) -> UIView? {
            view is DSFirstFocusMark.Mark ? view : view.subviews.lazy.compactMap(mark).first
        }

        /// The control the overlay has marked, the field it has put the cursor in, or else the first control under the ones
        /// above the page. While the page is covered it is the overlay's.
        private func firstOverlayItem(isInSight: Bool) -> (item: any UIFocusItem, place: CGRect)? {
            // One that slides in stands still under the window first.
            let end = view.window?.bounds.maxY ?? 0
            let items = items(in: view, reach: isInSight ? 0 : 4000).filter { $0.place.minY >= controlsEnd && (!isInSight || $0.place.maxY <= end) }
            if let field = Self.mark(in: view) ?? Self.editedField(in: view) {
                let middle = field.convert(CGPoint(x: field.bounds.midX, y: field.bounds.midY), to: nil)
                if let item = items.last(where: { $0.place.contains(middle) && $0.place.height <= field.bounds.height * 2 }) { return item }
            }
            // What fills the area, such as the picture of an Image Viewer, comes after its buttons.
            func isLarge(_ place: CGRect) -> Bool { place.height > (end - controlsEnd) / 2 }
            return items.min {
                isLarge($0.place) != isLarge($1.place) ? isLarge($1.place) : ($0.place.minY, $0.place.minX) < ($1.place.minY, $1.place.minX)
            }
        }

        private func items(in environment: any UIFocusEnvironment, reach: CGFloat = 0) -> [(item: any UIFocusItem, place: CGRect)] {
            DSFocusItems.all(in: environment, of: view.window, reach: reach)
        }
    }
#endif
