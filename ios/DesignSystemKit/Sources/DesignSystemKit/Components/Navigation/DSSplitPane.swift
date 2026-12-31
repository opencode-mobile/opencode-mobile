import SwiftUI

/// A list and what is chosen in it side by side, with a divider that moves. Without room for both it is stacked: one pane
/// at a time over the whole width, the first one first.
///
/// Each pane scrolls on its own and has its own bars, usually a Screen Scaffold each. The second one's Top Bar has
/// `leading: .back`: that button shows only while the panes are stacked, and goes back to the list. The page around is a
/// Screen Scaffold with `placement: .fill`.
public struct DSSplitPane<Primary: View, Secondary: View>: View {
    private let label: String
    private let closedLabel: String
    @Binding private var showsSecondary: Bool
    private let isCollapsed: Binding<Bool>?
    private let primary: Primary
    private let secondary: Secondary
    @State private var ownCollapsed = false
    /// What the person chose, whatever there is room for now.
    @State private var width = DSPaneRoom.start
    /// The width when the finger came down, while it moves the divider.
    @State private var dragStart: CGFloat?
    /// How far a finger has pulled the second pane off the first one, from 0 to 1.
    @State private var pull: CGFloat = 0
    @FocusState private var hasFocus: Bool
    /// With Full Keyboard Access, which does not set the other one.
    @State private var hasAccessFocus = false
    #if os(iOS)
        @State private var opener = DSPaneOpener()
    #endif
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Environment(\.isPresented) private var isPresented
    @Environment(\.dismiss) private var dismiss

    /// - Parameters:
    ///   - label: What VoiceOver reads for the divider, such as "Width of the list".
    ///   - closedLabel: What it reads as the divider's value while the first pane is closed. Otherwise that is the pane's
    ///     share of the width.
    ///   - showsSecondary: Which pane a narrow window shows. Set it when something is chosen in the list; the way back
    ///     clears it.
    ///   - isCollapsed: Whether the first pane is closed. Without it the component keeps that itself.
    public init(
        label: String,
        closedLabel: String,
        showsSecondary: Binding<Bool>,
        isCollapsed: Binding<Bool>? = nil,
        @ViewBuilder primary: () -> Primary,
        @ViewBuilder secondary: () -> Secondary
    ) {
        self.label = label
        self.closedLabel = closedLabel
        _showsSecondary = showsSecondary
        self.isCollapsed = isCollapsed
        self.primary = primary()
        self.secondary = secondary()
    }

    public var body: some View {
        GeometryReader { area in
            let room = DSPaneRoom(total: area.size.width), isStacked = room.isStacked
            let isClosed = isClosed && !isStacked
            let style = theme.component("splitPane")
            DSPaneLayout(
                at: room.held(width), shown: isClosed ? 0 : room.held(width), line: style.stroke("stroke"), isStacked: isStacked,
                progress: showsSecondary ? 1 - pull : 0
            ) {
                primary
                    .environment(\.dsPreviewState, nil)
                    .environment(\.dsPaneIsAlone, isStacked)
                    #if os(iOS)
                        .background { DSFocusAnchor(box: opener.first).accessibilityHidden(true) }
                    #endif
                    .modifier(DSHiddenPane(isHidden: isStacked ? showsSecondary : isClosed))
                    .dsFocusMark(.firstPane(isShown: isStacked ? !showsSecondary : !isClosed))
                divider(style, room: room, isClosed: isClosed, isStacked: isStacked)
                    .opacity(isStacked ? 0 : 1)
                    .allowsHitTesting(!isStacked)
                    .zIndex(1)
                secondary
                    .environment(\.dsPreviewState, nil)
                    .environment(\.dsPaneBack, DSPaneBack(isShown: isStacked) { showsSecondary = false })
                    .modifier(DSHiddenPane(isHidden: isStacked && !showsSecondary))
                    .dsFocusMark(.secondPane(isShown: !isStacked || showsSecondary))
                    .accessibilityAction(.escape) { if isStacked { showsSecondary = false } else if isPresented { dismiss() } }
                    .modifier(DSPaneSwipe(isOn: isStacked && showsSecondary, width: area.size.width, pull: $pull) { showsSecondary = false })
            }
            // Only sideways: the fill of a bar runs on under the status bar.
            .clipShape(DSTallClip())
            .animation(reducesMotion || !isStacked ? nil : theme.motion.animation(.standard), value: showsSecondary)
            .dsKeys(keys(room), isOn: hasAccessFocus && !hasFocus && !isStacked)
            #if os(iOS)
                .onChange(of: isClosed) { if isClosed { opener.closes() } }
                .onChange(of: showsSecondary) { if isStacked { opener.changed(toSecondary: showsSecondary) } }
                .background { DSFocusAnchor(box: opener.anchor).accessibilityHidden(true) }
            #endif
        }
    }

    // MARK: Divider

    private func divider(_ style: DSComponentStyle, room: DSPaneRoom, isClosed: Bool, isStacked: Bool) -> some View {
        let isActive = dragStart != nil || isFocused || previewState == .pressed || previewState == .focused
        let active = style.color("activeColor")
        let showsHandle = isClosed || style.option("handle", as: Handle.self) == .bar
        return Rectangle().fill(isActive ? active : theme.colors.border)
            // Drawn over the panes, so nothing moves.
            .overlay { if isActive { Rectangle().fill(active).frame(width: theme.stroke.thick) } }
            .ignoresSafeArea(edges: .vertical)
            .overlay(alignment: isClosed ? .leading : .center) {
                if showsHandle {
                    dsShape(theme.shape.full).fill(isActive ? active : theme.colors.borderStrong)
                        .frame(width: theme.space.xs, height: theme.size.controlSm)
                        .padding(.leading, isClosed ? theme.space.xs : 0)
                }
            }
            .accessibilityHidden(true)
            .overlay(alignment: isClosed ? .leading : .center) {
                ZStack(alignment: isClosed ? .leading : .center) {
                    // Only this narrow, so no button at the edge of a pane is taken for the divider.
                    Color.clear.frame(width: isClosed ? theme.space.md : theme.space.md * 2)
                        .focusable(!isStacked)
                        .focused($hasFocus)
                        .focusEffectDisabled()
                        .onKeyPress(phases: [.down, .repeat]) { press in
                            guard let key = keys(room).first(where: { $0.key == press.key }) else { return .ignored }
                            key.action()
                            return .handled
                        }
                        .dsKeyboardFocus { hasAccessFocus = $0 }
                        .accessibilityElement()
                        .accessibilityLabel(label)
                        .accessibilityValue(isClosed ? closedLabel : room.share(room.held(width)).formatted(.percent.precision(.fractionLength(0))))
                        .accessibilityAdjustableAction { adjust($0, room) }
                        .accessibilityAction { toggle() }
                        .accessibilityHidden(isStacked)
                        #if os(iOS)
                            .background { DSFocusAnchor(box: opener.divider).accessibilityHidden(true) }
                        #endif
                        .dsFocusMark(.divider)
                        .dsTakesSideDrags(!isStacked)
                    if showsHandle {
                        Color.clear.frame(width: theme.size.touch, height: theme.size.touch * 1.5).dsTakesSideDrags(!isStacked).accessibilityHidden(true)
                    }
                }
                .contentShape(DSDividerTarget(
                    line: isClosed ? theme.space.md : theme.space.md * 2, handle: showsHandle ? theme.size.touch : 0, height: theme.size.touch * 1.5,
                    isAtStart: isClosed
                ))
                .gesture(dragging(room, isClosed: isClosed))
                .onTapGesture { if isClosed { toggle() } }
            }
    }

    private func adjust(_ direction: AccessibilityAdjustmentDirection, _ room: DSPaneRoom) {
        // Full Keyboard Access sends the arrow keys here.
        let page = DSFullKeyboardAccess.isOn ? DSPaneRoom.step : DSPaneRoom.page
        switch direction {
        case .increment: move(to: isClosed ? DSPaneRoom.primary : room.held(width) + page, room)
        case .decrement where !isClosed: move(to: room.held(width) - page, room)
        default: break
        }
    }

    private enum Handle: String, CaseIterable { case bar, none }

    private var isFocused: Bool { hasFocus || hasAccessFocus }
    private var isClosed: Bool { isCollapsed?.wrappedValue ?? ownCollapsed }

    private func setClosed(_ isClosed: Bool) {
        guard isClosed != self.isClosed else { return }
        #if os(iOS)
            // While the pane still has it.
            if isClosed { opener.closes() }
        #endif
        withAnimation(reducesMotion ? nil : theme.motion.animation(.standard)) {
            if let isCollapsed { isCollapsed.wrappedValue = isClosed } else { ownCollapsed = isClosed }
        }
    }

    private func toggle() { setClosed(!isClosed) }

    private func move(to width: CGFloat, _ room: DSPaneRoom) {
        self.width = room.held(width)
        setClosed(false)
    }

    private func dragging(_ room: DSPaneRoom, isClosed: Bool) -> some Gesture {
        DragGesture(minimumDistance: 3, coordinateSpace: .global)
            .onChanged { value in
                let start = dragStart ?? (isClosed ? 0 : room.held(width))
                dragStart = start
                let to = start + (layoutDirection == .rightToLeft ? -value.translation.width : value.translation.width)
                if to < DSPaneRoom.primary / 2 { setClosed(true) } else { move(to: to, room) }
            }
            .onEnded { _ in dragStart = nil }
    }

    private func keys(_ room: DSPaneRoom) -> [DSKey] {
        let step = layoutDirection == .rightToLeft ? -DSPaneRoom.step : DSPaneRoom.step
        func by(_ distance: CGFloat) { move(to: isClosed ? DSPaneRoom.primary : room.held(width) + distance, room) }
        return [
            DSKey(.rightArrow) { by(step) }, DSKey(.leftArrow) { by(-step) },
            DSKey(.pageUp) { by(DSPaneRoom.page) }, DSKey(.pageDown) { by(-DSPaneRoom.page) },
            DSKey(.home) { move(to: DSPaneRoom.primary, room) }, DSKey(.end) { move(to: room.most, room) },
            DSKey(.return) { toggle() }, DSKey(.space) { toggle() },
        ]
    }
}

/// How the width of a Split Pane is shared, in units.
struct DSPaneRoom {
    /// The least width of each pane, the width the first one starts with, and how far a key moves the divider.
    static let primary: CGFloat = 280, secondary: CGFloat = 320, start: CGFloat = 360, step: CGFloat = 24, page: CGFloat = 96

    let total: CGFloat

    /// The widest the first pane can be.
    var most: CGFloat { total - Self.secondary }
    var isStacked: Bool { most < Self.primary }

    /// What the first pane gets of a width the person chose.
    func held(_ width: CGFloat) -> CGFloat { max(Self.primary, min(width, most)) }
    func share(_ width: CGFloat) -> Double { total > 0 ? (width / total * 100).rounded() / 100 : 0 }
}

/// What a `back` button in the second pane is for.
struct DSPaneBack {
    let isShown: Bool
    let action: () -> Void
}

extension EnvironmentValues {
    @Entry var dsPaneBack: DSPaneBack?
    /// Whether this is the first pane of a Split Pane that has no room for the second one.
    @Entry var dsPaneIsAlone = false
}

/// The first pane, the divider and the second pane.
private struct DSPaneLayout: Layout {
    /// The first pane's own width.
    var at: CGFloat
    /// How much of it shows.
    var shown: CGFloat
    let line: CGFloat
    let isStacked: Bool
    /// 0 while the first of two stacked panes shows, 1 for the second one.
    var progress: CGFloat

    var animatableData: AnimatablePair<CGFloat, AnimatablePair<CGFloat, CGFloat>> {
        get { .init(at, .init(shown, progress)) }
        set { (at, shown, progress) = (newValue.first, newValue.second.first, newValue.second.second) }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        func place(_ index: Int, x: CGFloat, width: CGFloat) {
            subviews[index].place(at: CGPoint(x: bounds.minX + x, y: bounds.minY), proposal: ProposedViewSize(width: max(0, width), height: bounds.height))
        }
        if isStacked {
            place(0, x: -progress * bounds.width / 4, width: bounds.width)
            place(1, x: 0, width: 0)
            place(2, x: (1 - progress) * bounds.width, width: bounds.width)
        } else {
            place(0, x: shown - at, width: at)
            place(1, x: shown, width: line)
            place(2, x: shown + line, width: bounds.width - shown - line)
        }
    }
}

/// Out of reach of every kind of input, with what was done on it kept.
private struct DSHiddenPane: ViewModifier {
    let isHidden: Bool

    func body(content: Content) -> some View { content.dsBusy(isHidden).dsHidesContent(isHidden) }
}

/// The line with some room on both sides and the handle's larger place on it. Shapes are mirrored by the system.
private struct DSDividerTarget: Shape {
    let line, handle, height: CGFloat
    let isAtStart: Bool

    func path(in rect: CGRect) -> Path {
        func box(_ width: CGFloat, _ height: CGFloat) -> CGRect {
            CGRect(x: isAtStart ? rect.minX : rect.midX - width / 2, y: rect.midY - height / 2, width: width, height: height)
        }
        var path = Path(box(line, rect.height))
        if handle > 0 { path.addRect(box(handle, height)) }
        return path
    }
}

/// The system's way back from the second of two stacked panes: a swipe in from the edge the list went to.
private struct DSPaneSwipe: ViewModifier {
    let isOn: Bool
    let width: CGFloat
    @Binding var pull: CGFloat
    let back: () -> Void
    @Environment(\.dsTheme) private var theme

    /// As far in as the system's own swipe starts.
    private static let edge: CGFloat = 24

    func body(content: Content) -> some View {
        content.background {
            if isOn {
                Color.clear.modifier(DSSwipeGesture(edge: Self.edge, onMove: { pull = min(1, max(0, $0 / width)) }, onEnd: { distance, speed, _ in
                    if distance > width / 2 || distance > 0 && speed > 500 { back() }
                    settle()
                }, onCancel: settle))
            }
        }
    }

    private func settle() { withAnimation(theme.motion.animation(.standard)) { pull = 0 } }
}

#if os(iOS)
    /// Remembers what VoiceOver and the keyboard were on when the second pane opened, and goes back there with the list.
    @MainActor private final class DSPaneOpener {
        let anchor = DSFocusAnchor.Box(), divider = DSFocusAnchor.Box(), first = DSFocusAnchor.Box()
        private weak var element: NSObject?

        /// Its divider is what brings the first pane back. A plain keyboard can only be in a field there. The system lets
        /// nothing take focus from one, and the next arrow key goes to the divider.
        func closes() {
            guard let divider = divider.view, DSFocusInView.shared.isFocus(in: first.view) else { return }
            DSFocusAreaController.around(anchor.view)?.moveFocus(toControlIn: divider)
        }

        func changed(toSecondary: Bool) {
            DSFocusAreaController.around(anchor.view)?.paneChanged(toSecondary: toSecondary)
            if toSecondary {
                element = UIAccessibility.focusedElement(using: .notificationVoiceOver) as? NSObject
                UIAccessibility.post(notification: .screenChanged, argument: nil)
            } else {
                UIAccessibility.post(notification: .screenChanged, argument: element)
            }
        }
    }
#endif
