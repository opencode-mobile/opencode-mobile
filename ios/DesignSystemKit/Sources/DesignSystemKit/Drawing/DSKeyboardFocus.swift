import SwiftUI

extension View {
    /// `accessibilityHidden` for a view that holds others. With `false` that one brings out what is hidden inside, such as a
    /// Divider, which Full Keyboard Access then stops at.
    @ViewBuilder func dsHidesContent(_ isHidden: Bool) -> some View {
        if #available(iOS 18, macOS 15, *) { accessibilityHidden(true, isEnabled: isHidden) } else { accessibilityHidden(isHidden) }
    }

    /// Whether keyboard focus is on this view or on something in it. With Full Keyboard Access SwiftUI does not tell a
    /// button that it has focus, but UIKit does, so this compares places on the screen.
    func dsKeyboardFocus(_ action: @escaping (_ isFocused: Bool) -> Void) -> some View { modifier(DSKeyboardFocusReader(action: action)) }

    /// Makes a control with buttons in it one stop for a keyboard. The stop lies behind them: each button in a view with
    /// focus takes itself for focused. With Full Keyboard Access every button is a stop of its own instead.
    func dsKeyStop(_ hasFocus: FocusState<Bool>.Binding, action: @escaping (KeyPress) -> KeyPress.Result) -> some View {
        background {
            if !DSFullKeyboardAccess.isOn {
                Color.clear
                    .focusable()
                    .focused(hasFocus)
                    .focusEffectDisabled()
                    .onKeyPress(phases: [.down, .repeat], action: action)
                    .accessibilityHidden(true)
                #if os(iOS)
                    DSFocusMarker(mark: .stop, isCovered: false) { hasFocus.wrappedValue = true }.accessibilityHidden(true)
                #endif
            }
        }
    }

    /// Scrolls the page just far enough to see this view when `isOn` becomes true. For a part that only looks as if it has
    /// focus: what the system gives focus to comes into view by itself, see `DSFocusInView`.
    @ViewBuilder func dsShowsItself(_ isOn: Bool) -> some View {
        #if os(iOS)
            background { DSScrollProbe(isOn: isOn).accessibilityHidden(true) }
        #else
            self
        #endif
    }

    /// Runs `action` for a key while `isOn`. A shortcut works wherever focus is, and also with Full Keyboard Access.
    func dsKeys(_ keys: [DSKey], isOn: Bool = true) -> some View {
        background {
            if isOn {
                ForEach(keys.indices, id: \.self) { index in
                    Button("", action: keys[index].action)
                        .keyboardShortcut(keys[index].key, modifiers: keys[index].modifiers)
                        .frame(width: 0, height: 0)
                        .opacity(0)
                        .accessibilityHidden(true)
                }
            }
        }
    }
}

/// The system's Full Keyboard Access, which moves focus with the arrow keys and so keeps some of them from a control.
@MainActor enum DSFullKeyboardAccess {
    /// The system does not say, but only then can a plain button take focus. It needs a size for that.
    static var isOn: Bool {
        #if os(iOS)
            UIButton(frame: CGRect(x: 0, y: 0, width: 44, height: 44)).canBecomeFocused
        #else
            false
        #endif
    }
}

extension DSFullKeyboardAccess {
    /// Whether a control has keyboard focus now. Without a keyboard nothing has.
    static var hasFocus: Bool {
        #if os(iOS)
            DSFocusInView.shared.hasFocus
        #else
            false
        #endif
    }
}

struct DSKey {
    let key: KeyEquivalent
    var modifiers: EventModifiers = []
    let action: () -> Void

    init(_ key: KeyEquivalent, modifiers: EventModifiers = [], action: @escaping () -> Void) {
        self.key = key
        self.modifiers = modifiers
        self.action = action
    }
}

private struct DSKeyboardFocusReader: ViewModifier {
    let action: (Bool) -> Void
    @State private var frame = CGRect.zero
    @State private var isFocused = false
    #if os(iOS)
        @State private var anchor = DSFocusAnchor.Box()
    #endif
    @Environment(\.dsIsCovered) private var isCovered

    func body(content: Content) -> some View {
        #if os(iOS)
            content
                .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { frame = $0 }
                .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { note in
                    let update = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
                    // An overlay has its own controls over this place.
                    let place = isCovered ? nil : update?.nextFocusedItem.flatMap { anchor.isBeside($0) && anchor.scrolls(with: $0) ? Self.place(of: $0) : nil }
                    // Something much wider, such as the row this lies under, has its middle here too.
                    let isInside = place.map { frame.contains(CGPoint(x: $0.midX, y: $0.midY)) && $0.width < frame.width * 1.5 } ?? false
                    guard isInside != isFocused else { return }
                    isFocused = isInside
                    action(isInside)
                }
                .background { DSFocusAnchor(box: anchor).accessibilityHidden(true) }
        #else
            content
        #endif
    }

    #if os(iOS)
        /// In the window's coordinates, which SwiftUI calls global.
        private static func place(of item: any UIFocusItem) -> CGRect? {
            guard let container = item.parentFocusEnvironment?.focusItemContainer else { return nil }
            var environment = item.parentFocusEnvironment
            while let next = environment, !(next is UIView), !(next is UIViewController) { environment = next.parentFocusEnvironment }
            let window = (environment as? UIView)?.window ?? (environment as? UIViewController)?.view.window
            return window.map { container.coordinateSpace.convert(item.frame, to: $0) }
        }
    #endif
}

#if os(iOS)
    private struct DSScrollProbe: UIViewRepresentable {
        let isOn: Bool

        final class Probe: UIView { var isOn = false }

        func makeUIView(context _: Context) -> Probe {
            let probe = Probe()
            probe.isUserInteractionEnabled = false
            return probe
        }

        func updateUIView(_ probe: Probe, context _: Context) {
            defer { probe.isOn = isOn }
            guard isOn, !probe.isOn else { return }
            // Once it has its new place.
            Task { @MainActor in DSFocusInView.shared.show(probe) }
        }
    }
#endif

extension EnvironmentValues {
    /// Whether an overlay in the same host lies over this view.
    @Entry var dsIsCovered = false
}

#if os(iOS)
    /// Keeps a view of UIKit's at the place of one of SwiftUI's, to find the page or the window it is on.
    struct DSFocusAnchor: UIViewRepresentable {
        final class Box {
            weak var view: UIView?

            /// Whether the item is in the scroll area that the view is in, and not in a bar or a Snackbar over it.
            @MainActor func scrolls(with item: any UIFocusItem) -> Bool {
                let scroll = sequence(first: view?.superview, next: { $0?.superview }).lazy.compactMap { $0 as? UIScrollView }.first
                return scroll.map { own in DSFocusInView.around(item).contains { $0 === own } } ?? true
            }

            func isBeside(_ item: any UIFocusEnvironment) -> Bool { Self.screen(of: item) === view.flatMap(Self.screen) }

            private static func screen(of environment: any UIFocusEnvironment) -> UIViewController? {
                var found: UIViewController?
                var next: (any UIFocusEnvironment)? = environment
                while let environment = next {
                    if let controller = environment as? UIViewController {
                        found = controller
                        if controller.presentingViewController != nil, controller.parent == nil { break }
                    }
                    next = environment.parentFocusEnvironment
                }
                return found
            }
        }

        let box: Box

        func makeUIView(context _: Context) -> UIView {
            let view = UIView()
            view.isUserInteractionEnabled = false
            box.view = view
            return view
        }

        func updateUIView(_ view: UIView, context _: Context) { box.view = view }
    }
#endif
