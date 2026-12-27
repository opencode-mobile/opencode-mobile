import SwiftUI

/// Draws `content` pressed for as long as a finger is down, and never shorter than `shortest`.
///
/// A scroll view holds a touch back until it knows that it is not a scroll, so a quick tap on a button
/// inside one is over in the frame it starts and its pressed look would not be seen.
struct DSPressPhase<Content: View>: View {
    let isPressed: Bool
    /// Off for a part of a component that shows the playground's pressed state as a whole.
    var showsPreview = true
    @ViewBuilder let content: (_ isPressed: Bool) -> Content
    @State private var start: ContinuousClock.Instant?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    var body: some View {
        content(isPressed || start != nil || showsPreview && previewState == .pressed)
            .onChange(of: isPressed) { if isPressed { start = .now } }
            .task(id: isPressed) {
                guard !isPressed, let start else { return }
                do { try await Task.sleep(until: start + Self.shortest(theme.motion)) } catch { return } // Pressed again.
                self.start = nil
            }
            #if os(iOS)
                .onDisappear { DSFocusInView.shared.controlWent() }
            #endif
    }

    /// Time to fade in and be seen, whatever the style's own timing.
    static func shortest(_ motion: DSMotion) -> Duration { .seconds(max(0.2, 2 * motion.seconds(.quick))) }
}
