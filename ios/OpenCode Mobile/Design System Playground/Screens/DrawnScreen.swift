import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// A screen this playground draws. Its title and its group are in `ScreenList`.
@MainActor
struct DrawnScreen: Identifiable {
    let id: String
    let summary: String
    /// Captures show the overlay as an app opens it. See `SampleScreen.view`.
    let view: (_ start: SampleOverlay?, _ front: ScreenNotices) -> AnyView

    /// One that follows a picture of an app. Each app has a file and a list of its own.
    init(_ id: String, _ summary: String, @ViewBuilder view: @escaping () -> some View) {
        self.id = id
        self.summary = summary
        self.view = { _, _ in AnyView(view()) }
    }

    private init(_ screen: SampleScreen) {
        id = screen.id
        summary = screen.summary
        view = { AnyView(screen.view(start: $0, front: $1)) }
    }

    private static let apps = linear + tradeRepublic + bolt + spotify + reddit + wise + zalando

    /// Those that `SampleScreen` does not have.
    static var appIDs: Set<String> { Set(apps.map(\.id)) }

    static func named(_ id: String) -> DrawnScreen? {
        SampleScreen(rawValue: id).map(DrawnScreen.init) ?? apps.first { $0.id == id }
    }
}
