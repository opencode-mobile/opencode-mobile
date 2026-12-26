import DesignSystemKit
import SwiftUI

/// What a sample screen says after a tap. Each message replaces the one before it. Its `host` goes in the
/// `floating` slot of the screen's scaffold.
@MainActor
@Observable
final class ScreenNotices {
    let host = DSSnackbarHostState()
    @ObservationIgnored private var shown: Task<Void, Never>?
    @ObservationIgnored private var timer: Task<Void, Never>?

    /// Shorter than the five seconds of a message with a button: there is nothing to press.
    private static let time = Duration.seconds(2.5)

    /// The tap notice: the label of what was tapped, and that this is the playground speaking.
    func tap(_ label: String) { show("\(label) · demo") }

    /// A button in the message only says its own name.
    func show(_ message: String, tone: DSSnackbar.Tone = .neutral, actionLabel: String? = nil) {
        timer?.cancel()
        shown?.cancel()
        let message = Task { [host] in
            guard await host.show(message, tone: tone, actionLabel: actionLabel), let actionLabel else { return }
            tap(actionLabel)
        }
        shown = message
        guard actionLabel == nil else { return }
        timer = Task {
            do { try await Task.sleep(for: Self.time) } catch { return } // Another message took its place.
            message.cancel()
        }
    }

    func routeSaved() { show("Route saved", tone: .success, actionLabel: "Undo") }
}
