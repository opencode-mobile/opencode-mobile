import SwiftUI

/// The messages of one `DSSnackbarHost`, shown one at a time in the order they came.
@MainActor
@Observable
public final class DSSnackbarHostState {
    /// One message's place in the queue.
    struct Visit: Identifiable {
        let id: UUID
        let message: String
        let tone: DSSnackbar.Tone
        let actionLabel: String?
        fileprivate let gone: CheckedContinuation<Bool, Never>
    }

    private(set) var queue: [Visit] = []
    /// How tall the message is that a Screen Scaffold draws for a host in its `floating` slot.
    var height: CGFloat = 0

    public init() {}

    /// Shows a message and waits until it is gone. With an `actionLabel` it has a button; true means it was
    /// pressed. Cancelling the task takes the message away.
    @discardableResult
    public func show(_ message: String, tone: DSSnackbar.Tone = .neutral, actionLabel: String? = nil) async -> Bool {
        let id = UUID()
        return await withTaskCancellationHandler {
            await withCheckedContinuation { gone in
                guard !Task.isCancelled else { return gone.resume(returning: false) }
                queue.append(Visit(id: id, message: message, tone: tone, actionLabel: actionLabel, gone: gone))
            }
        } onCancel: {
            Task { @MainActor in self.finish(id, acted: false) }
        }
    }

    /// Only the first call for a message counts.
    func finish(_ id: Visit.ID, acted: Bool) {
        guard let index = queue.firstIndex(where: { $0.id == id }) else { return }
        queue.remove(at: index).gone.resume(returning: acted)
    }
}

public extension View {
    /// Shows the messages of `state` over the bottom of this view.
    func dsSnackbarHost(_ state: DSSnackbarHostState) -> some View {
        overlay(alignment: .bottom) { DSSnackbarHost(state) }
    }
}

/// Where the messages of a state appear: the `floating` slot of a Screen Scaffold, or the bottom of any
/// view with `dsSnackbarHost`. A message
/// leaves after five seconds, but not while it is touched, focused or under the pointer. With VoiceOver on,
/// one with a button stays until it is used or dismissed with the escape gesture.
public struct DSSnackbarHost: View {
    private let state: DSSnackbarHostState
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsIsInFloatingSlot) private var isInSlot

    public init(_ state: DSSnackbarHostState) { self.state = state }

    public var body: some View {
        if isInSlot {
            // Only its place. The scaffold draws the message, outside what the on-screen keyboard makes inert.
            Color.clear
                .frame(maxWidth: .infinity)
                .frame(height: state.height)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
                .anchorPreference(key: DSSlotMessages.self, value: .bounds) { [DSSlotMessage(state: state, place: $0)] }
        } else {
            DSSnackbarMessages(state: state)
                .padding(.horizontal, theme.space.screen)
                .padding(.vertical, theme.space.lg)
        }
    }
}

/// The host of a message in the `floating` slot of a Screen Scaffold, and its place there.
struct DSSlotMessage: Identifiable {
    let state: DSSnackbarHostState
    let place: Anchor<CGRect>
    var id: ObjectIdentifier { ObjectIdentifier(state) }
}

struct DSSlotMessages: PreferenceKey {
    static var defaultValue: [DSSlotMessage] { [] }
    static func reduce(value: inout [DSSlotMessage], nextValue: () -> [DSSlotMessage]) { value += nextValue() }
}

/// The messages of a state, one at a time.
struct DSSnackbarMessages: View {
    let state: DSSnackbarHostState
    /// Follows the queue, with a pause between two messages for the first one to leave.
    @State private var shown: DSSnackbarHostState.Visit?
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        ZStack(alignment: .bottom) {
            if let shown {
                DSSnackbarVisitView(visit: shown) { state.finish(shown.id, acted: $0) }
                    .id(shown.id)
                    .transition(DSSnackbarTransition(moves: !reducesMotion))
            }
        }
        .frame(maxWidth: .infinity)
        .animation(theme.motion.animation(.standard), value: shown?.id)
        .dsAboveKeyboard(gap: theme.space.lg)
        .task(id: state.queue.first?.id) {
            guard shown?.id != state.queue.first?.id else { return }
            if shown != nil {
                shown = nil
                do { try await Task.sleep(for: .seconds(theme.motion.seconds(.standard))) } catch { return }
            }
            shown = state.queue.first
        }
    }
}

private struct DSSnackbarTransition: Transition {
    let moves: Bool

    func body(content: Content, phase: TransitionPhase) -> some View {
        content.modifier(DSSnackbarPosition(shift: phase.isIdentity || !moves ? 0 : 0.6, opacity: phase.isIdentity ? 1 : 0))
    }
}

/// One message on screen, with its countdown.
private struct DSSnackbarVisitView: View {
    let visit: DSSnackbarHostState.Visit
    let leave: (_ acted: Bool) -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver
    @State private var isHovered = false
    #if os(iOS)
        @State private var anchor = DSFocusAnchor.Box()
        @State private var hasKeyFocus = false
    #endif
    @AccessibilityFocusState private var isRead: Bool

    /// To read a short message. No style changes how fast people read.
    private static let readingTime = Duration.seconds(5)

    var body: some View {
        DSSnackbar(
            visit.message,
            tone: visit.tone,
            action: visit.actionLabel == nil ? .none : .button,
            actionLabel: visit.actionLabel ?? ""
        ) {
            #if os(iOS)
                // Focus goes back to where it was before the button that is about to go.
                DSFocusAreaController.around(anchor.view)?.returnFocus(from: anchor.view)
            #endif
            leave(true)
        }
        #if os(iOS)
            .background { DSFocusAnchor(box: anchor).accessibilityHidden(true) }
            .dsFocusMark(.passing)
            .onReceive(NotificationCenter.default.publisher(for: UIFocusSystem.didUpdateNotification)) {
                hasKeyFocus = DSFocusInView.isFocus(of: $0, in: anchor.view)
            }
        #endif
            .onHover { isHovered = $0 }
            .accessibilityFocused($isRead)
            .accessibilityAction(.escape) { leave(false) }
            .onAppear { AccessibilityNotification.Announcement(visit.message).post() }
            .task(id: isHeld) {
                guard !isHeld else { return }
                do { try await Task.sleep(for: Self.readingTime) } catch { return }
                leave(false)
            }
    }

    private var isHeld: Bool {
        #if os(iOS)
            if hasKeyFocus { return true }
        #endif
        return isHovered || isRead || (hasVoiceOver && visit.actionLabel != nil)
    }
}
