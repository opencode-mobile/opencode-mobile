import SwiftUI

/// Draws `content` pressed for as long as a finger is down, and never shorter than `shortest`, or than the style's `pressLeast`.
///
/// A scroll view holds a touch back until it knows that it is not a scroll, so a quick tap on a button
/// inside one is over in the frame it starts and its pressed look would not be seen.
struct DSPressPhase<Content: View>: View {
    let isPressed: Bool
    /// Off for a part of a component that shows the playground's pressed state as a whole.
    var showsPreview = true
    @ViewBuilder let content: (_ isPressed: Bool) -> Content
    @State private var start: ContinuousClock.Instant?
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsHeld) private var held
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let least = DSPressMotion.least(theme.state)
        content(isPressed || start != nil || showsPreview && previewState == .pressed)
            .onChange(of: isPressed) {
                if isPressed, least > .zero { start = .now }
                // A finger that slid off the button after it was held gives no tap to leave out.
                if isPressed { held?.isHeld = false }
            }
            .task(id: isPressed) {
                guard !isPressed, let start else { return }
                // A scroll that took the press away starts to move only after that.
                while ContinuousClock.now < start + least, !DSPressMotion.isScrolling {
                    do { try await Task.sleep(for: .milliseconds(8)) } catch { return } // Pressed again.
                }
                self.start = nil
            }
            #if os(iOS)
                .onDisappear { DSFocusInView.shared.controlWent() }
            #endif
    }
}

/// How a press and a pointer come and go: "Press, hover and haptics" in the spec.
enum DSPressMotion {
    /// The tint shows at full strength for this long at least.
    static let shortest = Duration.milliseconds(200)

    static func least(_ state: DSStateStyle) -> Duration { state.pressLeast.map { Duration.milliseconds($0) } ?? shortest }

    /// The tint is there at once and leaves over `quick`.
    static func tint(isPressed: Bool, _ motion: DSMotion, reducesMotion: Bool) -> Animation? { isPressed ? nil : move(motion, reducesMotion: reducesMotion) }

    /// `scale`, `sink` and the wash under a pointer.
    static func move(_ motion: DSMotion, reducesMotion: Bool) -> Animation? { reducesMotion ? nil : motion.animation(.quick) }

    /// Whether a finger moves a scroll view right now, which has then taken the press away.
    @MainActor static var isScrolling: Bool {
        #if os(iOS)
            RunLoop.main.currentMode == .tracking
        #else
            false
        #endif
    }
}

/// The strength of a tint, never more than `limit` in any frame. A press that comes while the last one still leaves is
/// there at once, and SwiftUI adds what is left of the leaving to it.
struct DSTintStrength: ViewModifier, Animatable {
    var strength: Double
    let limit: Double

    nonisolated var animatableData: Double {
        get { strength }
        set { strength = newValue }
    }

    var drawn: Double { min(limit, max(0, strength)) }

    func body(content: Content) -> some View { content.opacity(drawn) }
}

extension View {
    /// For what draws the tint of a press.
    func dsAnimatesTint(_ isPressed: Bool) -> some View { modifier(DSTintMotion(isPressed: isPressed)) }

    /// The system's highlight for a pointer, in the shape of the control. On glass the control draws a wash instead: see `DSPointer`.
    func dsHighlights(_ shape: some Shape, isOn: Bool) -> some View { modifier(DSHighlight(shape: shape, isOn: isOn)) }

    /// A box that is no control has the same modifiers and answers nothing. Leaving them out with an `if` splits the layers there,
    /// which smooths a thin line in it differently.
    func dsAnswersPointer(_ isOn: Bool, in shape: some Shape, highlights: Bool, isUnder: Binding<Bool>?) -> some View {
        dsHighlights(shape, isOn: isOn && highlights).modifier(DSHears(isUnder: isUnder, isOn: isOn))
    }
}

private struct DSHears: ViewModifier {
    let isUnder: Binding<Bool>?
    let isOn: Bool

    func body(content: Content) -> some View { if let isUnder { content.onHover { if isOn { isUnder.wrappedValue = $0 } } } else { content } }
}

private struct DSTintMotion: ViewModifier {
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View {
        content.animation(DSPressMotion.tint(isPressed: isPressed, theme.motion, reducesMotion: reducesMotion), value: isPressed)
    }
}

private struct DSHighlight<S: Shape>: ViewModifier {
    let shape: S
    let isOn: Bool
    @DSPointer private var pointer

    func body(content: Content) -> some View {
        #if os(iOS)
            content.contentShape(.hoverEffect, shape).hoverEffect(.highlight, isEnabled: isOn && pointer.canRest)
        #else
            content
        #endif
    }
}

/// Whether a pointer that rests here is answered at all: not where something is disabled, loading or busy, or shown pressed.
@propertyWrapper
struct DSPointer: DynamicProperty {
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsIsLoading) private var isLoading
    @Environment(\.dsPreviewState) private var previewState

    struct State { let canRest: Bool }
    var wrappedValue: State { State(canRest: isEnabled && !isLoading && previewState != .pressed) }
}

extension EnvironmentValues {
    /// A button that waits takes no press and no pointer, and is not disabled.
    @Entry var dsIsLoading = false
}
