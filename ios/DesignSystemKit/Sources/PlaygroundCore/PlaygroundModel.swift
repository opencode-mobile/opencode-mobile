import CoreGraphics
import DesignSystemKit
import Foundation
import Observation

/// What the playground shows and in which style. Launch arguments set the start:
/// `-dsStyle hex -dsTheme indigo -dsMode dark -dsPage button`.
///
/// Style, theme and mode never change what is open or its identity, so everything done on a page stays.
@MainActor
@Observable
public final class PlaygroundModel {
    public enum Area: String, CaseIterable, Sendable {
        case foundations, components, screens, compare
    }

    public enum Page: Equatable, Sendable {
        case component(String)
        case screen(String)
    }

    public let library: DSLibrary
    public private(set) var style: DSStyle
    /// The theme each style was last shown in. A style that is not here shows its first.
    private var themes: [String: String]
    /// Nil follows the system until the mode button is used.
    public private(set) var isDark: Bool?
    public private(set) var area: Area
    /// The open page of the area, nil for its overview.
    public private(set) var page: Page?
    public var compare: CompareChoice
    /// The component whose page was open last, which the list shows on the way back.
    public private(set) var lastComponent: String?
    /// The component pages in the order of the list.
    public let order: ComponentOrder
    /// What is typed in the search of the Components list, and whether its Planned group is open.
    public var search = ""
    public var isPlannedOpen = false
    /// The overlay of the Overlays screen, by name. Nil is its first one.
    public private(set) var overlay: String?
    /// Goes up when an overlay is picked, the same one too, which opens it again.
    public private(set) var overlayRun = 0
    /// Where a page was scrolled to, by name, so the way back leads to the same place.
    @ObservationIgnored public var offsets: [String: CGFloat] = [:]
    /// Goes up with every fresh start of a sample screen.
    private var starts = 0
    private let startOverlay: String?

    /// How many screenfuls a page starts scrolled down, for captures of long pages (`button@1`).
    public let startScreenful: Int
    /// `capture-ios.sh` is taking a picture, so sample screens show without the playground's bar.
    public let isCapturing: Bool
    /// Asks for the window to be wide, for captures on a tablet: `-dsSize wide`.
    public let wantsLandscape: Bool
    /// Draws glass as a system without it does, for captures of the fallback: `-dsGlass off`.
    public let hidesGlass: Bool

    public init(arguments: UserDefaults = .standard, library: DSLibrary = .shared, isBuilt: (String) -> Bool = { _ in true }) {
        self.library = library
        order = ComponentOrder(ComponentSearch("", in: library.catalog, isBuilt: isBuilt))
        let style = arguments.string(forKey: "dsStyle").flatMap(library.style) ?? library.defaultStyle
        self.style = style
        let theme = arguments.string(forKey: "dsTheme").flatMap { id in style.themes.first { $0.id == id } }
        themes = theme.map { [style.id: $0.id] } ?? [:]
        isCapturing = arguments.string(forKey: "dsCaptureToken") != nil
        wantsLandscape = arguments.string(forKey: "dsSize") == "wide"
        hidesGlass = arguments.string(forKey: "dsGlass") == "off"
        isDark = ["light": false, "dark": true][arguments.string(forKey: "dsMode") ?? ""]
        compare = CompareChoice(current: style.id, styles: library.styles.map(\.id))

        let parts = (arguments.string(forKey: "dsPage") ?? "components").split(separator: "@")
        let names = (parts.first ?? "").split(separator: ":").map(String.init)
        startScreenful = parts.count > 1 ? Int(parts[1]) ?? 0 : 0
        let name = names.first ?? ""
        startOverlay = name == "screen" && names.count > 2 ? names[2] : nil
        overlay = startOverlay
        switch name {
        case "screen" where names.count > 1:
            area = .screens
            page = .screen(names[1])
        // `compare`, `compare:button` or `compare:overview:b`.
        case "compare":
            area = .compare
            if names.count > 1, names[1] != "overview" { compare.subject = names[1] }
            compare.showsB = names.last == "b"
        default:
            if let area = Area(rawValue: name) {
                self.area = area
            } else {
                area = .components
                page = .component(name)
                lastComponent = name
            }
        }
    }

    // MARK: Style, theme and mode

    /// The theme of the current style.
    public var themeID: String { themeID(of: style) }

    public func themeID(of style: DSStyle) -> String { themes[style.id] ?? style.themes[0].id }

    /// Does not change which style is the current one.
    public func choose(theme: String, of style: DSStyle) {
        guard style.themes.contains(where: { $0.id == theme }) else { return }
        themes[style.id] = theme
    }

    public func select(_ style: DSStyle) {
        self.style = style
        compare.selectA(style.id)
    }

    /// `isDarkNow` is what the page shows, which the system decides until this is used.
    public func switchMode(from isDarkNow: Bool) { isDark = !isDarkNow }

    // MARK: Pages

    public func open(_ area: Area) {
        self.area = area
        compare.startAgain()
        open(page: nil)
    }

    /// Nil goes back to the area's overview. A sample screen always opens in its first state.
    public func open(page: Page?) {
        self.page = page
        if case let .component(id)? = page { lastComponent = id }
        reset()
    }

    /// The page of another component takes the place of the open one.
    public func turn(to component: String) {
        guard case .component? = page, page != .component(component) else { return }
        page = .component(component)
        lastComponent = component
    }

    public func openCompare(on component: String) {
        compare.subject = component
        open(.compare)
    }

    // MARK: Sample screens

    /// The identity of the open screen: everything done on it lasts as long as this stays the same.
    public var screenIdentity: String {
        guard case let .screen(id)? = page else { return "" }
        return "\(id) \(starts)"
    }

    /// Puts the open sample screen back in its first state.
    public func reset() {
        starts += 1
        pick(overlay: startOverlay)
    }

    public func pick(overlay: String?) {
        self.overlay = overlay
        overlayRun += 1
    }
}
