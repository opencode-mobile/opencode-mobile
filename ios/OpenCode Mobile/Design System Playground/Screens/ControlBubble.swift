import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// The playground's controls over a sample screen: a round button that can be moved, and a panel that grows out of it. It takes no
/// room and no touch outside its own shapes, until the panel is open.
struct ControlBubble: View {
    let title: String
    /// Whether the screen is the one that shows an overlay of choice.
    let hasOverlays: Bool
    /// Whether it lies in the screen's own area, and not over a wide window.
    let isInPage: Bool
    @Binding var isOpen: Bool
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.layoutDirection) private var direction
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    /// Its centre under the finger.
    @State private var dragged: CGPoint?
    @State private var isPressed = false
    @State private var isQuiet = false
    @State private var focus = PanelFocus()
    /// Goes up with every touch, and the time until it fades starts again.
    @State private var touches = 0
    @FocusState private var hasFocus: Bool
    @State private var hasAccessFocus = false
    @AccessibilityFocusState private var isRead: Bool

    private static let name = "Playground controls"

    var body: some View {
        // What is left beside the system's bars and the keyboard, and round it the window.
        GeometryReader { clear in
            let insets = clear.safeAreaInsets, isRightToLeft = direction == .rightToLeft
            let window = BubbleWindow(
                size: CGSize(width: clear.size.width + insets.leading + insets.trailing, height: clear.size.height + insets.top + insets.bottom),
                top: insets.top, bottom: insets.bottom, left: isRightToLeft ? insets.trailing : insets.leading,
                right: isRightToLeft ? insets.leading : insets.trailing, isRightToLeft: isRightToLeft
            )
            layer(window)
                .frame(width: window.size.width, height: window.size.height)
                // Places are counted from the left.
                .environment(\.layoutDirection, .leftToRight)
                .ignoresSafeArea()
        }
        .task(id: Rest(touches: touches, isHeld: isHeld)) {
            isQuiet = false
            guard !isHeld else { return }
            do { try await Task.sleep(for: .seconds(4)) } catch { return }
            withAnimation(reducesMotion ? nil : .easeOut(duration: 0.25)) { isQuiet = true }
        }
        .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) { note in
            // With Full Keyboard Access SwiftUI does not tell a button that it has focus.
            let context = note.userInfo?[UIFocusSystem.focusUpdateContextUserInfoKey] as? UIFocusUpdateContext
            hasAccessFocus = (context?.nextFocusedItem as? NSObject)?.accessibilityLabel == Self.name
            if hasAccessFocus { focus.bubble = context?.nextFocusedItem }
        }
        .modifier(FirstFocus(isOn: isInPage, focus: $hasFocus))
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(isOpen ? .isModal : [])
        .accessibilityAction(.escape) { if isOpen { close() } }
    }

    private var isHeld: Bool { isOpen || isPressed || hasFocus || hasAccessFocus || dragged != nil }

    private struct Rest: Equatable {
        let touches: Int
        let isHeld: Bool
    }

    private func layer(_ window: BubbleWindow) -> some View {
        let center = dragged ?? window.center(of: model.bubble)
        return ZStack(alignment: .topLeading) {
            if isOpen {
                // Any press beside the panel closes it, and the screen gets nothing of it.
                Color.clear.contentShape(Rectangle())
                    .gesture(DragGesture(minimumDistance: 0).onEnded { _ in close() })
                    .accessibilityHidden(true)
            }
            EscapeKey(isOn: isOpen, isTyping: window.hasKeyboard, action: close).frame(width: 1, height: 1).accessibilityHidden(true)
            button(window).position(center).accessibilitySortPriority(1)
            if isOpen {
                PanelPlace(window: window, place: model.bubble) {
                    FocusKeeper(focus: focus, content: BubblePanel(title: title, hasOverlays: hasOverlays).environment(\.layoutDirection, direction).environment(model))
                }
                .transition(
                    .opacity.combined(with: .scale(scale: 0.9, anchor: UnitPoint(x: center.x / max(1, window.size.width), y: center.y / max(1, window.size.height))))
                )
            }
        }
    }

    private func button(_ window: BubbleWindow) -> some View {
        Button { if isOpen { close() } else { open() } } label: {
            ToolGlyph(.sliders, side: 20)
                .dynamicTypeSize(.large)
                .foregroundStyle(ToolColor.text)
                .frame(width: BubbleWindow.side, height: BubbleWindow.side)
                .background(ToolColor.page, in: Circle())
                .overlay { Circle().strokeBorder(ToolColor.line) }
                .compositingGroup()
                .bubbleShadow()
                .contentShape(Circle())
        }
        .buttonStyle(Watched(isPressed: $isPressed))
        .focused($hasFocus)
        .opacity(isQuiet ? 0.55 : 1)
        .highPriorityGesture(drag(window))
        .accessibilityFocused($isRead)
        .accessibilityLabel(Self.name)
        .accessibilityValue(isOpen ? "Expanded" : "Collapsed")
        .accessibilityAction(named: "Move to the other side") {
            glide { model.move(bubble: BubblePlace(side: model.bubble.side.other, share: model.bubble.share)) }
        }
    }

    private func drag(_ window: BubbleWindow) -> some Gesture {
        DragGesture(minimumDistance: 10, coordinateSpace: .global)
            .onChanged { drag in
                if isOpen { withAnimation(reducesMotion ? nil : .easeOut(duration: 0.18)) { isOpen = false } }
                let from = window.center(of: model.bubble)
                dragged = CGPoint(x: from.x + drag.translation.width, y: from.y + drag.translation.height)
            }
            .onEnded { _ in
                guard let dropped = dragged else { return }
                glide {
                    model.move(bubble: window.place(droppedAt: dropped))
                    dragged = nil
                }
            }
    }

    private func glide(_ change: () -> Void) {
        touches += 1
        withAnimation(reducesMotion ? nil : .easeOut(duration: 0.25), change)
    }

    private func open() {
        withAnimation(reducesMotion ? nil : .easeOut(duration: 0.18)) { isOpen = true }
    }

    private func close() {
        focus.giveBack()
        withAnimation(reducesMotion ? nil : .easeOut(duration: 0.18)) { isOpen = false }
        touches += 1
        isRead = true
    }
}

/// Takes Escape while the panel is open. A shortcut would leave it to the sheet or menu the screen has open.
private struct EscapeKey: UIViewRepresentable {
    let isOn: Bool
    /// With the system's keyboard up the field keeps it, or the screen would move.
    let isTyping: Bool
    let action: () -> Void

    final class Catcher: UIView {
        var isOn = false
        var action: () -> Void = {}

        override var canBecomeFirstResponder: Bool { true }
        override var keyCommands: [UIKeyCommand]? {
            guard isOn else { return nil }
            let command = UIKeyCommand(input: UIKeyCommand.inputEscape, modifierFlags: [], action: #selector(escaped))
            command.wantsPriorityOverSystemBehavior = true
            return [command]
        }

        @objc private func escaped() { action() }
    }

    func makeUIView(context _: Context) -> Catcher {
        let view = Catcher()
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ view: Catcher, context _: Context) {
        view.action = action
        guard view.isOn != isOn else { return }
        view.isOn = isOn
        if isOn, !isTyping { view.becomeFirstResponder() } else if !isOn { view.resignFirstResponder() }
    }
}

/// Keyboard focus on its way between the bubble and the open panel.
@MainActor private final class PanelFocus {
    weak var bubble: (any UIFocusItem)?
    weak var panel: PanelController?

    /// Before the panel closes. Once what has focus is gone, Full Keyboard Access goes on to the screen.
    func giveBack() { if let bubble { panel?.leave(for: bubble) } }
}

/// Holds the panel in a controller, which can keep keyboard focus from leaving it for the screen. UIKit asks the controllers round
/// what has focus before it moves on, and SwiftUI has nothing like it.
private struct FocusKeeper<Content: View>: UIViewControllerRepresentable {
    let focus: PanelFocus
    let content: Content

    func makeUIViewController(context _: Context) -> PanelController {
        let controller = PanelController(rootView: AnyView(content))
        controller.view.backgroundColor = .clear
        controller.safeAreaRegions = []
        focus.panel = controller
        return controller
    }

    func updateUIViewController(_ controller: PanelController, context: Context) {
        withTransaction(context.transaction) { controller.rootView = AnyView(content) }
    }

    func sizeThatFits(_ proposal: ProposedViewSize, uiViewController: PanelController, context _: Context) -> CGSize? {
        let size = uiViewController.sizeThatFits(in: CGSize(width: proposal.width ?? .infinity, height: proposal.height ?? .infinity))
        return CGSize(width: proposal.width ?? size.width, height: proposal.height ?? size.height)
    }
}

private final class PanelController: UIHostingController<AnyView> {
    private weak var target: (any UIFocusItem)?

    override var preferredFocusEnvironments: [any UIFocusEnvironment] { target.map { [$0] } ?? super.preferredFocusEnvironments }

    func leave(for item: any UIFocusItem) {
        guard let system = UIFocusSystem.focusSystem(for: self), let focused = system.focusedItem, around(focused).contains(where: { $0 === self }) else { return }
        target = item
        system.requestFocusUpdate(to: self)
        system.updateFocusIfNeeded()
    }

    override func shouldUpdateFocus(in context: UIFocusUpdateContext) -> Bool {
        guard target == nil, let from = context.previouslyFocusedItem, let next = context.nextFocusedItem else { return true }
        // An open menu of the panel lies in the window and not in the page.
        let way = around(next)
        guard around(from).contains(where: { $0 === self }), let page = parent, way.contains(where: { $0 === page }) else { return true }
        return way.contains { $0 === self }
    }

    private func around(_ item: any UIFocusItem) -> [any UIFocusEnvironment] {
        Array(sequence(first: item as any UIFocusEnvironment) { $0.parentFocusEnvironment })
    }
}

/// In the screen's area Tab only goes round all there is with this. Over a wide window it would never leave the bubble with it.
private struct FirstFocus: ViewModifier {
    let isOn: Bool
    let focus: FocusState<Bool>.Binding

    func body(content: Content) -> some View {
        if isOn { content.defaultFocus(focus, true, priority: .userInitiated) } else { content }
    }
}

/// Says when it is pressed, and looks the same.
private struct Watched: ButtonStyle {
    @Binding var isPressed: Bool

    func makeBody(configuration: Configuration) -> some View {
        configuration.label.onChange(of: configuration.isPressed) { isPressed = $1 }
    }
}

private extension View {
    func bubbleShadow() -> some View { shadow(color: .black.opacity(0.18), radius: 8, y: 2) }
}

/// Puts the panel where the window has room for it.
private struct PanelPlace: Layout {
    let window: BubbleWindow
    let place: BubblePlace

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for panel in subviews {
            let height = panel.sizeThatFits(ProposedViewSize(width: window.panelWidth, height: nil)).height
            let frame = window.panel(at: place, height: height)
            panel.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}

/// What the bar of the other pages holds, in rows.
private struct BubblePanel: View {
    let title: String
    let hasOverlays: Bool
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        let shape = RoundedRectangle(cornerRadius: ToolSize.stage)
        ScrollView {
            VStack(alignment: .leading, spacing: 0) {
                Text(title).tool(.heading).lineLimit(1).padding(.horizontal, 8).accessibilityAddTraits(.isHeader)
                row { BackButton(title: "Screens", label: "Back to the playground") { model.open(page: nil) }.padding(.leading, 8) }
                StyleTrack(form: .rows).padding(.vertical, 6)
                row { ModeButton() }
                if hasOverlays { row { OverlayMenu().padding(.leading, 8) } }
                row { ToolButton("Reset", glyph: .refresh) { model.reset() } }
            }
            .padding(12)
        }
        .scrollBounceBehavior(.basedOnSize)
        .background(ToolColor.page)
        .clipShape(shape)
        .overlay { shape.strokeBorder(ToolColor.line).allowsHitTesting(false) }
        .compositingGroup()
        .bubbleShadow()
        .tint(ToolColor.text)
    }

    private func row(_ content: () -> some View) -> some View {
        content().frame(maxWidth: .infinity, minHeight: ToolSize.touch, alignment: .leading)
    }
}

/// Which overlay the Overlays screen has open. Choosing the one that is open opens it again.
private struct OverlayMenu: View {
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        let picked = SampleOverlay.picked(in: model)
        // Large text has the two in a column.
        ViewThatFits(in: .horizontal) {
            HStack(spacing: 8) { name; menu(picked) }
            VStack(alignment: .leading, spacing: 0) { name; menu(picked) }
        }
    }

    private var name: some View { Text("Overlay").tool(.ui, .faint).accessibilityHidden(true) }

    private func menu(_ picked: SampleOverlay) -> some View {
        Menu {
            ForEach(SampleOverlay.allCases, id: \.self) { overlay in Button(overlay.title) { model.pick(overlay: overlay.rawValue) } }
        } label: {
            ToolMenuLabel(picked.title)
                .padding(.horizontal, 10)
                .frame(minHeight: 32)
                .overlay { RoundedRectangle(cornerRadius: ToolSize.control).strokeBorder(ToolColor.edge) }
                .padding(.vertical, 6)
                .contentShape(Rectangle())
        }
        .menuOrder(.fixed)
        .buttonStyle(.plain)
        .accessibilityLabel("Overlay")
        .accessibilityValue(picked.title)
    }
}
