import DesignSystemKit
import OSLog
import SwiftUI

/// The design system library's theme for what the app shows: the OpenCode style, the selected preset, light or dark, and the
/// size the app draws its own text at. `openCodeTheme()` sets it, and so does every place that starts a new SwiftUI tree.
nonisolated enum OpenCodeLibraryTheme {
    static let styleID = "opencode"

    private struct Key: Hashable, Sendable {
        let presetID: String
        let isDark: Bool
    }

    private static let themes = OSAllocatedUnfairLock<[Key: DSTheme]>(initialState: [:])
    private static let reportedMissingHost = OSAllocatedUnfairLock(initialState: false)

    private static let style: DSStyle = {
        guard let style = DSLibrary.shared.style(styleID) else { fatalError("DesignSystemKit has no style \(styleID)") }
        return style
    }()

    /// The library's ids are the app's preset ids; `OpenCodeLibraryThemeTests` holds them together.
    static func theme(presetID: String, isDark: Bool, textScale: CGFloat = 1) -> DSTheme {
        let theme = themes.withLock { themes in
            let key = Key(presetID: presetID, isDark: isDark)
            if let known = themes[key] { return known }
            let made = DSTheme(style: style, themeID: presetID, dark: isDark)
            themes[key] = made
            return made
        }
        return theme.drawing(textSize: .given(textScale))
    }

    /// At launch. The library's files are read beside the rest of the start, since the first view already asks for a theme.
    static func prepare() {
        Task.detached(priority: .userInitiated) { _ = DSLibrary.shared }
        setFallback()
    }

    /// A library component outside every `openCodeTheme()` still draws in the selected preset, and says once that it had to.
    static func setFallback() {
        DSTheme.setFallback {
            let isFirst = reportedMissingHost.withLock { reported in
                defer { reported = true }
                return !reported
            }
            if isFirst {
                Logger(subsystem: "dev.opencode.mobile", category: "theme").fault("library theme missing: a view is outside openCodeTheme()")
            }
            return theme(
                presetID: UserDefaults.standard.string(forKey: ThemePersistence.selectedThemeIDKey) ?? "",
                isDark: UITraitCollection.current.userInterfaceStyle == .dark
            )
        }
    }
}

private struct OpenCodeLibraryThemeModifier: ViewModifier {
    @State private var themes = ThemeManager.shared
    @Environment(\.colorScheme) private var colorScheme
    @Environment(\.openCodeTextScale) private var textScale

    func body(content: Content) -> some View {
        content.environment(
            \.dsHostTheme,
            OpenCodeLibraryTheme.theme(presetID: themes.currentTheme.id, isDark: colorScheme == .dark, textScale: textScale)
        )
    }
}

extension View {
    /// Only the library's theme, for the root of a tree that takes nothing from the page, such as a window overlay or a
    /// collection view cell. Everything else gets it from `openCodeTheme()`.
    func openCodeLibraryTheme() -> some View {
        modifier(OpenCodeLibraryThemeModifier())
    }
}
