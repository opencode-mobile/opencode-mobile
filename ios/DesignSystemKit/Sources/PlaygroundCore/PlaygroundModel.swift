import CoreGraphics
import DesignSystemKit
import Foundation
import Observation

/// What the playground shows and in which style. Launch arguments set the start:
/// `-dsStyle hex -dsTheme indigo -dsMode dark -dsPage button`.
///
/// The style, its theme and the group of screens are kept for the next start. A style or a page in the arguments goes first.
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

    /// What is kept from one start to the next.
    private enum Kept { static let style = "keptStyle", themes = "keptThemes", group = "keptScreenGroup", side = "keptBubbleSide", share = "keptBubbleShare" }

    public let library: DSLibrary
    public let screens: ScreenList
    /// The group the Screens area shows.
    public private(set) var screenGroup: ScreenList.Group
    /// Nil while captures are taken, which always start the same.
    @ObservationIgnored private let kept: UserDefaults?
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

    /// Where the bubble with the controls lies over a sample screen.
    public private(set) var bubble: BubblePlace

    /// How many screenfuls a page starts scrolled down, for captures of long pages (`button@1`).
    public let startScreenful: Int
    /// `capture-ios.sh` is taking a picture, so sample screens show without the playground's bubble.
    public let isCapturing: Bool
    /// Asks for the window to be wide, for captures on a tablet: `-dsSize wide`.
    public let wantsLandscape: Bool
    /// Draws glass as a system without it does, for captures of the fallback: `-dsGlass off`.
    public let hidesGlass: Bool

    /// - Parameter drawnScreens: The screens that follow a picture of an app, which this playground draws beside those of `SampleScreen`.
    public init(arguments: UserDefaults = .standard, library: DSLibrary = .shared, drawnScreens: Set<String> = [], isBuilt: (String) -> Bool = { _ in true }) {
        self.library = library
        order = ComponentOrder(ComponentSearch("", in: library.catalog, isBuilt: isBuilt))
        let screens: ScreenList
        do { screens = try ScreenList(library, drawn: drawnScreens) } catch { fatalError("Playground: cannot read the bundled list of screens: \(error)") }
        self.screens = screens
        let isCapturing = arguments.string(forKey: "dsCaptureToken") != nil
        self.isCapturing = isCapturing
        let kept = isCapturing ? nil : arguments
        self.kept = kept
        let side = kept?.string(forKey: Kept.side).flatMap(BubblePlace.Side.init), share = kept?.object(forKey: Kept.share) as? Double
        bubble = BubblePlace(side: side ?? BubblePlace.start.side, share: share.map { max(0, min(1, $0)) } ?? BubblePlace.start.share)
        let parts = (arguments.string(forKey: "dsPage") ?? "components").split(separator: "@")
        let names = (parts.first ?? "").split(separator: ":").map(String.init)

        // `screens:<group>` opens in the style of the group, and `screen:<id>` makes its group the one that is shown next.
        let asked = names.count < 2 ? nil : names[0] == "screens" ? names[1] : names[0] == "screen" ? screens.screen(names[1])?.group : nil
        func group(_ id: String?) -> ScreenList.Group? { screens.groups.first { $0.id == id } }
        screenGroup = group(asked) ?? group(kept?.string(forKey: Kept.group)) ?? screens.groups[0]

        let named = arguments.string(forKey: "dsStyle").flatMap(library.style)
        let style = named ?? (names.first == "screens" ? asked.flatMap(library.style) : nil) ?? kept?.string(forKey: Kept.style).flatMap(library.style) ?? library.defaultStyle
        self.style = style
        let theme = arguments.string(forKey: "dsTheme").flatMap { id in style.themes.first { $0.id == id } }
        var themes = named == nil ? kept?.dictionary(forKey: Kept.themes) as? [String: String] ?? [:] : [:]
        themes = themes.filter { id, theme in library.style(id)?.themes.contains { $0.id == theme } ?? false }
        if let theme { themes[style.id] = theme.id }
        self.themes = themes
        wantsLandscape = arguments.string(forKey: "dsSize") == "wide"
        hidesGlass = arguments.string(forKey: "dsGlass") == "off"
        isDark = ["light": false, "dark": true][arguments.string(forKey: "dsMode") ?? ""]
        compare = CompareChoice(current: style.id, styles: library.styles.map(\.id))

        startScreenful = parts.count > 1 ? Int(parts[1]) ?? 0 : 0
        let name = names.first ?? ""
        startOverlay = name == "screen" && names.count > 2 ? names[2] : nil
        overlay = startOverlay
        switch name {
        case "screen" where names.count > 1:
            area = .screens
            // One that only the web draws opens its group, which says so.
            page = screens.screen(names[1])?.isWebOnly == true ? nil : .screen(names[1])
        // `compare`, `compare:button` or `compare:overview:b`.
        case "compare":
            area = .compare
            if names.count > 1, names[1] != "overview" { compare.subject = names[1] }
            if names.last == "b" { compare.shown = .b }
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
        kept?.set(themes, forKey: Kept.themes)
    }

    public func select(_ style: DSStyle) {
        self.style = style
        kept?.set(style.id, forKey: Kept.style)
        compare.choose(style.id, for: .a)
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

    /// A group that follows the app of a style chooses that style too, in the theme it was last shown in. Choosing the group
    /// that is shown brings its style back.
    public func choose(screenGroup id: String) {
        guard let group = screens.groups.first(where: { $0.id == id }) else { return }
        screenGroup = group
        kept?.set(id, forKey: Kept.group)
        if let style = library.style(id) { select(style) }
    }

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

    /// Kept across screens and starts.
    public func move(bubble place: BubblePlace) {
        bubble = place
        kept?.set(place.side.rawValue, forKey: Kept.side)
        kept?.set(Double(place.share), forKey: Kept.share)
    }

    public func pick(overlay: String?) {
        self.overlay = overlay
        overlayRun += 1
    }
}
