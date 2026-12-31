import DesignSystemKit
import OpenCodeKit
import os
import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

/// The design system library under the app draws in the preset, the mode and the text size that the app shows.
@MainActor
struct OpenCodeLibraryThemeTests {
    private final class Seen {
        var themes: [DSTheme] = []
    }

    private struct Reader: View {
        let seen: Seen
        @Environment(\.dsTheme) private var theme

        var body: some View {
            seen.themes.append(theme)
            return Color.clear
        }
    }

    private func theme(in style: UIUserInterfaceStyle = .light, @ViewBuilder _ wrap: (Reader) -> some View) throws -> DSTheme {
        let seen = Seen()
        let controller = UIHostingController(rootView: wrap(Reader(seen: seen)))
        controller.overrideUserInterfaceStyle = style
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 100, height: 100))
        window.rootViewController = controller
        window.isHidden = false
        defer { window.isHidden = true }
        controller.view.layoutIfNeeded()
        return try #require(seen.themes.last)
    }

    @Test func everyPresetHasItsLibraryTheme() throws {
        let presets = ThemeManager.shared.availablePresets().map(\.id)
        let style = try #require(DSLibrary.shared.style(OpenCodeLibraryTheme.styleID))
        #expect(presets.count > 1)
        #expect(Set(presets) == Set(style.themes.map(\.id)))
        for id in presets {
            for isDark in [false, true] {
                let theme = OpenCodeLibraryTheme.theme(presetID: id, isDark: isDark)
                #expect(theme.colorTheme.id == id)
                #expect(theme.isDark == isDark)
                #expect(theme.style.id == "opencode")
            }
        }
    }

    @Test func theAppsThemeCarriesTheLibrarys() throws {
        let selected = ThemeManager.shared.currentTheme.id
        for (style, isDark) in [(UIUserInterfaceStyle.light, false), (.dark, true)] {
            let theme = try theme(in: style) { $0.openCodeTheme() }
            #expect(theme == OpenCodeLibraryTheme.theme(presetID: selected, isDark: isDark))
            #expect(theme.textSize == .given(1))
        }
    }

    @Test func aTextRegionReachesTheLibraryInsideAndOutsideTheTheme() throws {
        let scale = OpenCodeTypography.textScale(size: .extraLarge, dynamicTypeSize: .xLarge)
        #expect(scale > 1)
        #expect(try theme { $0.openCodeTextScale(.extraLarge).openCodeTheme().environment(\.dynamicTypeSize, .xLarge) }.textSize == .given(scale))
        #expect(try theme { $0.openCodeTheme().openCodeTextScale(.extraLarge).environment(\.dynamicTypeSize, .xLarge) }.textSize == .given(scale))
    }

    @Test func aViewWithoutTheThemeStillDrawsTheSelectedPreset() throws {
        OpenCodeLibraryTheme.setFallback()
        let selected = UserDefaults.standard.string(forKey: ThemePersistence.selectedThemeIDKey) ?? "porcelain"
        let theme = try theme(in: .dark) { $0 }
        #expect(theme.style.id == "opencode")
        #expect(theme.colorTheme.id == selected)
        #expect(theme.isDark)
    }

    @Test func fixedTextKeepsItsSizeInARegion() throws {
        #expect(try theme { $0.openCodeLibraryFixedText().openCodeTextScale(.large).openCodeTheme() }.textSize == .given(1))
    }

    /// The same line as on Android, so one search works on either exported log.
    @Test func aMissingThemeIsReportedOnce() {
        let lines = OSAllocatedUnfairLock(initialState: [String]())
        OpenCodeLibraryTheme.setFallback { area, line in lines.withLock { $0.append("\(area.rawValue) \(line)") } }
        defer { OpenCodeLibraryTheme.setFallback() }
        _ = DSTheme.fallback
        _ = DSTheme.fallback
        #expect(lines.withLock { $0 } == ["ui library theme missing reason=no-host"])
    }

    /// The report of a missing theme is made once, so the bridge itself must not set it off.
    @Test func onlyAViewWithoutTheThemeAsksForTheFallback() throws {
        // The rendering here is synchronous on the main actor, so no other test's view is counted.
        nonisolated(unsafe) var asked = 0
        DSTheme.setFallback {
            if Thread.isMainThread { asked += 1 }
            return OpenCodeLibraryTheme.theme(presetID: "porcelain", isDark: false)
        }
        defer { OpenCodeLibraryTheme.setFallback() }

        _ = ImageRenderer(content: ThemeReader().openCodeTextScale(.large).openCodeTheme()).cgImage
        #expect(asked == 0)
        _ = ImageRenderer(content: ThemeReader()).cgImage
        #expect(asked > 0)
    }
}

private struct ThemeReader: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Text(theme.colorTheme.id)
    }
}
