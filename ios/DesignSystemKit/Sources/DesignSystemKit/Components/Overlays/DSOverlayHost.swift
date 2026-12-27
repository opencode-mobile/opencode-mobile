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
                        .accessibilityHidden(isCovered)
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
            .accessibilityHidden(isCovered)
            .overlayPreferenceValue(DSHostedOverlays.self) { overlays in
                ZStack { ForEach(overlays) { $0.view } }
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
}

struct DSHostedOverlays: PreferenceKey {
    static var defaultValue: [DSHostedOverlay] { [] }
    static func reduce(value: inout [DSHostedOverlay], nextValue: () -> [DSHostedOverlay]) { value += nextValue() }
}

extension EnvironmentValues {
    @Entry var dsHasOverlayHost = false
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
                    .environment(\.dynamicTypeSize, outer.dynamicTypeSize)
                    .environment(\.layoutDirection, outer.layoutDirection)
                    .environment(\.locale, outer.locale)
                    .environment(\.openURL, outer.openURL)
                    .disabled(!outer.isEnabled))
            }
        }
    }

    final class DSFocusAreaController: UIHostingController<AnyView> {
        /// Whether a place in the window is on the controls above the page that `view` is on.
        static func isOnControls(_ place: CGPoint, above view: UIView) -> Bool {
            let area = sequence(first: view as UIResponder, next: \.next).first { $0 is DSFocusAreaController } as? DSFocusAreaController
            return area.map { place.y < $0.controlsEnd } ?? false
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

        /// To the first control there is without an `opener`.
        private func moveFocus(to opener: (any UIFocusItem)?, in system: UIFocusSystem) {
            target = opener
            move?.cancel()
            move = Task {
                // What was covered can take focus a few frames later, and what has opened once it stands still.
                var last: CGRect?
                for _ in 0 ..< 30 {
                    do { try await Task.sleep(for: .milliseconds(50)) } catch { return }
                    if opener == nil {
                        let first = firstOverlayItem
                        if let first, first.place == last { target = first.item }
                        last = first?.place
                    }
                    if opener?.canBecomeFocused ?? (target != nil) { break }
                }
                guard target != nil else { return }
                system.requestFocusUpdate(to: self)
                system.updateFocusIfNeeded()
                target = nil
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
        private var firstOverlayItem: (item: any UIFocusItem, place: CGRect)? {
            // One that slides in stands still under the window first.
            let end = view.window?.bounds.maxY ?? 0
            let items = items(in: view).filter { $0.place.minY >= controlsEnd && $0.place.maxY <= end }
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

        private func items(in environment: any UIFocusEnvironment) -> [(item: any UIFocusItem, place: CGRect)] {
            guard let container = environment.focusItemContainer, let window = view.window else { return [] }
            let area = window.convert(window.bounds, to: container.coordinateSpace)
            return container.focusItems(in: area).flatMap { item in
                (item.canBecomeFocused ? [(item, container.coordinateSpace.convert(item.frame, to: window))] : []) + items(in: item)
            }
        }
    }
#endif
