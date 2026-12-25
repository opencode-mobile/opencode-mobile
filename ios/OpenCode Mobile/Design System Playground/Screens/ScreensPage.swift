import DesignSystemKit
import SwiftUI

/// A sample screen composed from components, opened with `-dsPage screen:<id>`.
struct SampleScreen: Identifiable {
    let id: String
    let title: String
    let summary: String
    let content: () -> AnyView

    init(id: String, title: String, summary: String, @ViewBuilder content: @escaping () -> some View) {
        self.id = id
        self.title = title
        self.summary = summary
        self.content = { AnyView(content()) }
    }
}

/// Add a screen by putting its view in its own file in this folder and one entry here.
enum ScreenRegistry {
    static let screens: [SampleScreen] = [
        SampleScreen(id: "placeholder", title: "Placeholder", summary: "Shows where sample screens go.") { PlaceholderScreen() },
    ]
}

struct ScreensPage: View {
    @Environment(PlaygroundModel.self) private var model
    @Environment(\.dsTheme) private var theme

    var body: some View {
        PageScroll {
            ForEach(ScreenRegistry.screens) { screen in
                DSSurface(action: { model.page = .screen(screen.id) }) {
                    HStack(spacing: theme.space.md) {
                        VStack(alignment: .leading, spacing: theme.space.xxs) {
                            DSText(screen.title, role: .bodyStrong)
                            DSText(screen.summary, role: .caption, tone: .muted)
                        }
                        .frame(maxWidth: .infinity, alignment: .leading)
                        DSIcon(.chevronRight, size: .small, tone: .muted)
                    }
                    .padding(theme.space.lg)
                }
            }
        }
    }
}

/// A sample screen fills the page area and scrolls by itself.
struct ScreenPage: View {
    let id: String

    var body: some View {
        if let screen = ScreenRegistry.screens.first(where: { $0.id == id }) {
            screen.content()
        } else {
            DSText("There is no screen \"\(id)\".", tone: .danger)
        }
    }
}

private struct PlaceholderScreen: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(spacing: theme.space.lg) {
            DSIcon(.image, size: .large, tone: .muted)
            DSText("Sample screens are planned", role: .heading)
            DSText("They will be put together from the library's components.", tone: .muted)
                .multilineTextAlignment(.center)
        }
        .padding(theme.space.screen)
    }
}
