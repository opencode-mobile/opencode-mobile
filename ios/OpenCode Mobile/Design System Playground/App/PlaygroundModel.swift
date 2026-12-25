import DesignSystemKit
import Observation
import SwiftUI

/// What the playground shows and in which style. Launch arguments set the start:
/// `-dsStyle hex -dsTheme indigo -dsMode dark -dsPage button`.
@Observable
final class PlaygroundModel {
    enum Mode: String, CaseIterable {
        case system, light, dark

        var isDark: Bool? {
            switch self {
            case .system: nil
            case .light: false
            case .dark: true
            }
        }
    }

    enum Area: String, CaseIterable {
        case foundations, components, screens, compare
    }

    enum Page: Equatable {
        case component(String)
        case screen(String)
    }

    let library = DSLibrary.shared
    private(set) var style: DSStyle
    var themeID: String
    var mode: Mode
    var area: Area
    /// The open page of the area, nil for its overview.
    var page: Page?
    /// What the Compare area shows: a component id, `screen:<id>`, or nil for the overview block.
    var comparedID: String?
    /// How many screenfuls a page starts scrolled down, for captures of long pages (`button@1`).
    let startScreenful: Int
    /// `capture-ios.sh` is taking a picture, so sample screens show without the playground's bar.
    let isCapturing: Bool

    /// Where a sample screen starts: at its end with `@1`.
    var startAnchor: UnitPoint { startScreenful == 0 ? .topLeading : .bottomLeading }

    init(arguments: UserDefaults = .standard) {
        let style = arguments.string(forKey: "dsStyle").flatMap(DSLibrary.shared.style) ?? DSLibrary.shared.defaultStyle
        self.style = style
        isCapturing = arguments.string(forKey: "dsCaptureToken") != nil
        themeID = arguments.string(forKey: "dsTheme") ?? style.themes[0].id
        mode = arguments.string(forKey: "dsMode").flatMap(Mode.init) ?? .system
        let parts = (arguments.string(forKey: "dsPage") ?? "components").split(separator: "@")
        let name = parts.first.map(String.init) ?? ""
        startScreenful = parts.count > 1 ? Int(parts[1]) ?? 0 : 0
        if let area = Area(rawValue: name) {
            self.area = area
        } else if name.hasPrefix("compare:") {
            area = .compare
            comparedID = String(name.dropFirst("compare:".count))
        } else if name.hasPrefix("screen:") {
            area = .screens
            page = .screen(String(name.dropFirst("screen:".count)))
        } else {
            area = .components
            page = .component(name)
        }
    }

    func select(_ style: DSStyle) {
        self.style = style
        if !style.themes.contains(where: { $0.id == themeID }) { themeID = style.themes[0].id }
    }

    func open(_ area: Area) {
        self.area = area
        page = nil
    }
}
