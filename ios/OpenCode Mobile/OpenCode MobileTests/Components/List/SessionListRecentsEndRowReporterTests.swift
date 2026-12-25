import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// The All sessions row's measure across a real push and pop: opening All sessions (or a chat)
/// makes the row disappear, and coming back shows it again in the same place.
@MainActor
struct SessionListRecentsEndRowReporterTests {
    @Observable
    final class Model {
        var path: [Int] = []
        var measure = SessionListRecentsEndRowMeasure()
    }

    private struct Host: View {
        @Bindable var model: Model

        var body: some View {
            NavigationStack(path: $model.path) {
                ScrollView {
                    LazyVStack(spacing: 0) {
                        Color.clear.frame(height: 100)
                        SessionListRecentsEndRowReporter(measure: $model.measure) {
                            Color.clear.frame(height: 40)
                        }
                    }
                    .coordinateSpace(.named(sessionListContentSpace))
                }
                .navigationDestination(for: Int.self) { _ in Color.clear }
            }
        }
    }

    @Test func comingBackToTheRowMeasuresItAgain() async throws {
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let model = Model()
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIHostingController(rootView: Host(model: model))
        window.makeKeyAndVisible()
        defer { window.isHidden = true }

        try await waitForMeasure(model, "first layout") { $0 == 140 }

        model.path = [1]
        try await waitForMeasure(model, "pushed") { $0 == nil }

        model.path = []
        try await waitForMeasure(model, "came back") { $0 == 140 }
    }

    /// Waits on observed changes of the measure; the time limit only ends a wait that never comes true.
    private func waitForMeasure(
        _ model: Model,
        _ step: String,
        until matches: (CGFloat?) -> Bool
    ) async throws {
        let (changes, continuation) = AsyncStream.makeStream(of: Void.self)
        let timeout = Task {
            try await Task.sleep(for: .seconds(10))
            continuation.finish()
        }
        defer { timeout.cancel() }
        var iterator = changes.makeAsyncIterator()
        while true {
            let maxY = withObservationTracking { model.measure.maxY } onChange: { continuation.yield() }
            if matches(maxY) { return }
            let changed = await iterator.next() != nil
            try #require(changed, "\(step): the measure stayed at \(String(describing: maxY))")
        }
    }
}
