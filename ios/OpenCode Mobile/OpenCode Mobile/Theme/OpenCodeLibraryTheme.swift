import DesignSystemKit
import OpenCodeKit
import os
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

    /// A library component outside every `openCodeTheme()` still draws in the selected preset, and the diagnostic log says once
    /// that it had to, in Android's words.
    static func setFallback(report: @escaping @Sendable (DiagnosticLogArea, String) -> Void = { DiagnosticLog.error($0, $1) }) {
        let reported = OSAllocatedUnfairLock(initialState: false)
        DSTheme.setFallback {
            let isFirst = reported.withLock { reported in
                defer { reported = true }
                return !reported
            }
            if isFirst { report(.ui, "library theme missing reason=no-host") }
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
        // For the move to the library only (#1426), so that every picture with an icon can be compared strictly. Whether the library's
        // own paths draw the icons is the last step of the move; after it this line and the app's icon assets go.
        .environment(\.dsGlyphHook, .openCode)
    }
}

extension View {
    /// Only the library's theme, for the root of a tree that takes nothing from the page, such as a window overlay or a
    /// collection view cell. Everything else gets it from `openCodeTheme()`.
    func openCodeLibraryTheme() -> some View {
        modifier(OpenCodeLibraryThemeModifier())
    }

    /// The library's text inside at its base size, whatever the region's text size: for a component whose text has never followed it.
    func openCodeLibraryFixedText() -> some View {
        transformEnvironment(\.dsHostTheme) { $0 = $0?.drawing(textSize: .given(1)) }
    }
}
