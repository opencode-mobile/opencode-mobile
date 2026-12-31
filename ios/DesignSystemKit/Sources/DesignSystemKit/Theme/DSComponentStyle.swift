import SwiftUI

/// The settings of one component in the current style. Getters take the setting key from
/// `catalog.json`; asking for a key the component does not have is a programming error.
public struct DSComponentStyle: Sendable {
    public let id: String
    private let theme: DSTheme
    private let lineage: [DSCatalogComponent]
    /// The name the instance asks for.
    private let look: String?

    init(id: String, theme: DSTheme, look: String? = nil) {
        self.id = id
        self.look = look
        self.theme = theme
        lineage = theme.library.catalog.lineage(id)
        assert(!lineage.isEmpty, "Design system: no component \"\(id)\" in the catalogue")
    }

    /// The style's custom drawing for this component. Not inherited through `extends`: a renderer
    /// draws one component's configuration.
    public var renderer: String? { theme.style.components[id]?["renderer"] }

    var refusesGlass: Bool { theme.refusesGlass(id) }

    /// The style's own size between two steps goes before the step.
    public func radius(_ key: String) -> CGFloat {
        if lineage.contains(where: { $0.between[key] != nil }), let units = between(key) { return units }
        return step(key, DSRadiusStep.self).map { theme.shape[$0] } ?? 0
    }

    public func stroke(_ key: String) -> CGFloat { step(key, DSStrokeStep.self).map { theme.stroke[$0] } ?? 0 }
    public func elevation(_ key: String) -> DSElevation { step(key, DSElevationLevel.self).map { theme.elevation[$0] } ?? .none }
    public func space(_ key: String) -> CGFloat { step(key, DSSpaceStep.self).map { theme.space[$0] } ?? 0 }
    public func size(_ key: String) -> CGFloat { step(key, DSSizeStep.self).map { theme.size[$0] } ?? 0 }
    /// Nil where the setting has the word `other` and names no size.
    func size(_ key: String, or other: String) -> CGFloat? { option(key) == other ? nil : size(key) }
    /// Nil where the setting has the word `other` and names no space.
    func space(_ key: String, or other: String) -> CGFloat? { option(key) == other ? nil : space(key) }
    /// The size of a glyph. `iconXl` is a third larger than `iconLg`, for a chevron or an arrow, whose drawing fills little of its box.
    func glyphSize(_ key: String) -> CGFloat { option(key) == "iconXl" ? theme.size.iconLg * 4 / 3 : size(key) }
    public func text(_ key: String) -> DSTextStyle { theme.type[step(key, DSTextRole.self) ?? .body] }
    /// The size between two steps that the style gives a control the catalogue names, in units at the usual text size. Nil without one, and
    /// the control is then what its setting says. That of the look goes first, then a step the look sets.
    public func between(_ key: String) -> CGFloat? {
        assert(lineage.contains { $0.between[key] != nil }, "Design system: \(id).\(key) takes no size between two steps")
        let sizes = theme.style.between[id]
        if let look, theme.style.looks[id]?[look] != nil {
            if let units = sizes?.looks[look]?[key] { return units }
            if theme.style.looks[id]?[look]?[key] != nil { return nil }
        }
        return sizes?.sizes[key]
    }

    /// How the style moves a part the catalogue names, or `usual` where it says nothing. Nil is at once, and so is every movement with reduced motion,
    /// which is for the caller to ask.
    func animation(_ part: String, or usual: Animation?) -> Animation? {
        assert(lineage.contains { $0.moves.contains(part) }, "Design system: \(id) has no movement \"\(part)\"")
        return theme.style.moves[id]?[part].map(\.animation) ?? usual
    }

    /// The word of a setting that the catalogue may not have yet.
    func optionIfNamed(_ key: String) -> String? { lineage.contains { $0.settings[key] != nil } ? option(key) : nil }

    /// The same for a size that the catalogue may not have yet.
    func betweenIfNamed(_ key: String) -> CGFloat? { lineage.contains { $0.between[key] != nil } ? between(key) : nil }

    /// Words of a size between two roles, and how much larger than the smaller role they are.
    func betweenText(_ key: String) -> (style: DSTextStyle, growth: CGFloat)? {
        let ends = lineage.lazy.compactMap { $0.between[key] }.first ?? []
        let roles = ends.compactMap { end -> DSTextStyle? in
            guard case let .step(name) = end else { return nil }
            return DSTextRole(rawValue: name).map { theme.type[$0] }
        }
        guard let units = between(key), roles.count == 2 else { return nil }
        return (roles[0].reaching(units, towards: roles[1]), units / roles[0].size)
    }

    /// For `type: color` settings and for options that name a colour role. Where `text` is one of the
    /// options the colour is for content, so `accent` gives `accentText`.
    public func color(_ key: String) -> Color {
        guard let role = step(key, DSColorRole.self) else { return theme.colors.text }
        let isForContent = resolve(key)?.setting.options?.contains("text") ?? false
        return theme.colors[isForContent && role == .accent ? .accentText : role]
    }

    func role(_ role: DSColorRole) -> Color { theme.colors[role] }

    /// For options that name a fill.
    public func fill(_ key: String) -> DSFill { step(key, DSFill.self) ?? .surface }
    /// For options that name the colour of a fill, such as `primary` or `accent`.
    public func tone(_ key: String) -> DSTone { step(key, DSTone.self) ?? .neutral }
    /// `fill: tint`: the tone's own colour, see-through, with the words `tonal` has there.
    func tinted(_ tone: DSTone, stroke: CGFloat = 0) -> DSFillStyle {
        guard tone != .neutral else { return theme.fill(.raised, stroke: stroke) }
        var fill = theme.fill(.tonal, tone: tone, stroke: stroke)
        fill.background = theme.solid(tone).opacity(theme.style.tint[id]?[tone.rawValue] ?? 0.12)
        return fill
    }

    /// The words of a role in the weight the setting names, or in the role's own.
    func text(_ key: String, weight: String) -> DSTextStyle {
        let text = text(key)
        return switch option(weight) {
        case "medium": text.weighing(500)
        case "semibold": text.weighing(600)
        case "bold": text.weighing(700)
        default: text
        }
    }

    /// `fill` with its line in the colour the setting `key` names, where the fill is an `outline`: `borderStrong` unless it says otherwise.
    func lined(_ fill: DSFillStyle, as word: DSFill, _ key: String) -> DSFillStyle {
        guard word == .outline, fill.border != nil else { return fill }
        var fill = fill
        switch option(key) {
        case "faint": fill.border = theme.colors.border
        case "control": fill.border = theme.colors.borderControl
        case "label": fill.border = fill.content
        default: break
        }
        return fill
    }

    /// The thickness of a `slim`, `regular` or `chunky` track.
    public func track(_ key: String) -> CGFloat { step(key, DSTrack.self)?.thickness ?? DSTrack.regular.thickness }

    /// The unfilled part of a meter or progress bar, in the colour its `trackColor` setting names.
    func trackFill(_ stroke: CGFloat) -> DSFillStyle {
        var fill = theme.fill(.sunken, stroke: stroke)
        fill.background = trackColor
        return fill
    }

    /// The line between two rows. Nil is the Divider's own colour.
    var separatorColor: DSColorRole? { DSColorRole(rawValue: option("separatorColor")) }

    var trackColor: Color {
        switch option("trackColor") {
        case "sunken": theme.colors.surfaceSunken
        case "borderSoft": theme.colors[.borderSoft]
        case "surface": theme.colors.surface
        default: theme.colors.border
        }
    }

    /// The word itself.
    public func option(_ key: String) -> String { resolve(key)?.value ?? "" }

    /// The word as an enum: `style.option("kind", as: Kind.self)`.
    public func option<Option: RawRepresentable & CaseIterable>(_ key: String, as _: Option.Type) -> Option
        where Option.RawValue == String
    {
        let word = option(key)
        guard let option = Option(rawValue: word) ?? notDrawnYet(key).flatMap(Option.init(rawValue:)) else {
            assertionFailure("Design system: \(id).\(key) is \"\(word)\", which \(Option.self) does not have")
            return Option.allCases.first!
        }
        return option
    }

    /// Every setting in the catalogue's order, the component's own before those of its parents.
    public var settings: [DSResolvedSetting] {
        var seen = Set<String>()
        return lineage.flatMap(\.settingKeys).filter { seen.insert($0).inserted }.compactMap(resolve)
    }

    private func step<Step: RawRepresentable>(_ key: String, _: Step.Type) -> Step? where Step.RawValue == String {
        guard let word = resolve(key)?.value else { return nil }
        let step = Step(rawValue: word) ?? notDrawnYet(key).flatMap(Step.init(rawValue:))
        assert(step != nil, "Design system: \(id).\(key) is \"\(word)\", which is not a \(Step.self)")
        return step
    }

    /// The default of a setting whose word the catalogue has. A word can be there before this library draws it, and is then drawn as the default.
    /// Nil for a word that the catalogue does not have, which is a mistake.
    private func notDrawnYet(_ key: String) -> String? {
        guard let resolved = resolve(key), resolved.setting.options?.contains(resolved.value) == true else { return nil }
        return resolved.setting.default
    }

    /// The resolution order of the spec: the look, style override, the parent's override, default, the parent's default. A setting that
    /// does not work with the others it needs counts as its default.
    private func resolve(_ key: String) -> DSResolvedSetting? {
        guard let setting = lineage.lazy.compactMap({ $0.settings[key] }).first else {
            assertionFailure("Design system: \(id) has no setting \"\(key)\" in the catalogue")
            return nil
        }
        let works = (setting.needs ?? [:]).allSatisfy { key, values in resolve(key).map { values.contains($0.value) } ?? false }
        if works, let look {
            for entry in lineage {
                if let value = theme.style.looks[entry.id]?[look]?[key] { return DSResolvedSetting(key: key, value: value, setting: setting, source: .look) }
            }
        }
        for entry in lineage where works {
            if let value = theme.style.components[entry.id]?[key] {
                return DSResolvedSetting(key: key, value: value, setting: setting, source: entry.id == id ? .style : .parentStyle)
            }
        }
        let source: DSResolvedSetting.Source = lineage[0].settings[key] == nil ? .parentDefault : .default
        return DSResolvedSetting(key: key, value: setting.default, setting: setting, source: source)
    }
}

/// A setting with the word it has in the current style, and where that word came from.
public struct DSResolvedSetting: Sendable, Identifiable {
    public enum Source: Sendable { case look, style, parentStyle, `default`, parentDefault }

    public let key: String
    public let value: String
    public let setting: DSSetting
    public let source: Source
    public var id: String { key }
}

enum DSTrack: String {
    case slim, regular, chunky

    var thickness: CGFloat {
        switch self {
        case .slim: 4
        case .regular: 8
        case .chunky: 14
        }
    }
}
