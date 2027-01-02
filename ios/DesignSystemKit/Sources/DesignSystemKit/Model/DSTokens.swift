import CoreGraphics

/// A named step of a token scale. Raw values are the names used in the style files.
public protocol DSToken: RawRepresentable, CaseIterable, Hashable, Sendable where RawValue == String {}

public enum DSColorRole: String, DSToken {
    case bg, bgSubtle, bgDeep
    case surface, surfaceQuiet, surfaceRaised, surfaceSunken, surfaceInverse, surfacePressed, surfaceFloating
    case text, textStrong, textSoft, textMuted, textSubtle, textFaint, textDisabled, textInverse
    case glyphMuted, glyphFaint
    case border, borderSoft, borderStrong, borderControl
    case primary, onPrimary
    case accent, onAccent, accentSoft, onAccentSoft, accentText
    case link, selection, onSelection
    case success, onSuccess, successSoft
    case warning, onWarning, warningSoft
    case danger, onDanger, dangerSoft, dangerText
    case info, onInfo, infoSoft
    case focus, scrim, shadow, overlay
}

public enum DSTextRole: String, DSToken {
    case display, title, heading, body, bodyStrong, label, labelSmall, caption, overline, code
    case displayLarge, figure, bodyTight, micro, supporting

    var isTitle: Bool { [.displayLarge, .display, .figure, .title, .heading].contains(self) }
}

public enum DSRadiusStep: String, DSToken { case none, xs, sm, md, lg, xl, full }
public enum DSSpaceStep: String, DSToken { case none, xxs, xs, sm, md, lg, xl, xxl, screen }
public enum DSSizeStep: String, DSToken { case controlSm, controlMd, controlLg, touch, row, iconSm, iconMd, iconLg }
public enum DSStrokeStep: String, DSToken { case none, hairline, thin, thick }
public enum DSElevationLevel: String, DSToken { case none, low, mid, high }

struct DSCodingKey: CodingKey {
    let stringValue: String
    var intValue: Int? { nil }
    init(stringValue: String) { self.stringValue = stringValue }
    init?(intValue: Int) { nil }
}

extension CodingUserInfoKey {
    /// The catalogue's `colorFallback`: which role a theme's value comes from when it leaves one out.
    static let colorFallback = CodingUserInfoKey(rawValue: "colorFallback")!
    /// The same for a typography role: the catalogue's `textFallback`.
    static let textFallback = CodingUserInfoKey(rawValue: "textFallback")!
}

/// One value for every step of a scale. Decoding ignores unknown steps and fails on a missing one, unless the catalogue names
/// another role for it.
public struct DSScale<Step: DSToken, Value: Sendable>: Sendable {
    private let values: [Step: Value]

    private init(values: [Step: Value]) { self.values = values }

    public subscript(step: Step) -> Value { values[step]! }

    func mapSteps(_ transform: (Step, Value) -> Value) -> DSScale { DSScale(values: Dictionary(uniqueKeysWithValues: values.map { ($0, transform($0, $1)) })) }

    func replacing(_ changes: [Step: Value]) -> DSScale { DSScale(values: values.merging(changes) { $1 }) }

    func mapValues<T: Sendable>(_ transform: (Value) -> T) -> DSScale<Step, T> {
        DSScale<Step, T>(values: values.mapValues(transform))
    }
}

extension DSScale: Decodable where Value: Decodable {
    public init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: DSCodingKey.self)
        var values: [Step: Value] = [:]
        let names: CodingUserInfoKey? = Step.self == DSColorRole.self ? .colorFallback : Step.self == DSTextRole.self ? .textFallback : nil
        let fallback = names.flatMap { decoder.userInfo[$0] as? [String: String] } ?? [:]
        for step in Step.allCases {
            let key = DSCodingKey(stringValue: step.rawValue), other = fallback[step.rawValue].map(DSCodingKey.init(stringValue:))
            values[step] = try container.decode(Value.self, forKey: container.contains(key) ? key : other ?? key)
        }
        self.values = values
    }
}

public extension DSScale where Step == DSColorRole {
    var bg: Value { self[.bg] }
    var bgSubtle: Value { self[.bgSubtle] }
    /// A ground darker than the page: a band between posts, a field in a dark bar.
    var bgDeep: Value { self[.bgDeep] }
    var surface: Value { self[.surface] }
    var surfaceRaised: Value { self[.surfaceRaised] }
    var surfaceSunken: Value { self[.surfaceSunken] }
    var surfaceInverse: Value { self[.surfaceInverse] }
    var text: Value { self[.text] }
    /// Titles, in an app whose titles are stronger than its text. A title takes it by itself.
    var textStrong: Value { self[.textStrong] }
    /// Long reading text, a little softer than a title.
    var textSoft: Value { self[.textSoft] }
    var textMuted: Value { self[.textMuted] }
    /// Only for what is not content: a placeholder, a mark beside something stronger.
    var textFaint: Value { self[.textFaint] }
    var textSubtle: Value { self[.textSubtle] }
    var textDisabled: Value { self[.textDisabled] }
    var textInverse: Value { self[.textInverse] }
    var border: Value { self[.border] }
    var borderStrong: Value { self[.borderStrong] }
    /// The line of a control that is nothing but its line while it is off or empty.
    var borderControl: Value { self[.borderControl] }
    var primary: Value { self[.primary] }
    var onPrimary: Value { self[.onPrimary] }
    var accent: Value { self[.accent] }
    var onAccent: Value { self[.onAccent] }
    var accentSoft: Value { self[.accentSoft] }
    var onAccentSoft: Value { self[.onAccentSoft] }
    /// Accent text and icons on `bg` or a surface. `accent` itself is a fill colour.
    var accentText: Value { self[.accentText] }
    /// Words that lead somewhere, in an app whose accent is no colour.
    var link: Value { self[.link] }
    /// The solid fill of what is chosen.
    var selection: Value { self[.selection] }
    var onSelection: Value { self[.onSelection] }
    var success: Value { self[.success] }
    var onSuccess: Value { self[.onSuccess] }
    var successSoft: Value { self[.successSoft] }
    var warning: Value { self[.warning] }
    var onWarning: Value { self[.onWarning] }
    var warningSoft: Value { self[.warningSoft] }
    /// For what is painted. Words and glyphs are `dangerText`.
    var danger: Value { self[.danger] }
    var dangerText: Value { self[.dangerText] }
    var onDanger: Value { self[.onDanger] }
    var dangerSoft: Value { self[.dangerSoft] }
    var info: Value { self[.info] }
    var onInfo: Value { self[.onInfo] }
    var infoSoft: Value { self[.infoSoft] }
    var focus: Value { self[.focus] }
    var scrim: Value { self[.scrim] }
    var shadow: Value { self[.shadow] }
    var overlay: Value { self[.overlay] }
}

public extension DSScale where Step == DSTextRole {
    var display: Value { self[.display] }
    var title: Value { self[.title] }
    var heading: Value { self[.heading] }
    var body: Value { self[.body] }
    var bodyStrong: Value { self[.bodyStrong] }
    var label: Value { self[.label] }
    var labelSmall: Value { self[.labelSmall] }
    var displayLarge: Value { self[.displayLarge] }
    var figure: Value { self[.figure] }
    var bodyTight: Value { self[.bodyTight] }
    var micro: Value { self[.micro] }
    /// The small line under a title, and the few words beside it.
    var supporting: Value { self[.supporting] }
    var caption: Value { self[.caption] }
    var overline: Value { self[.overline] }
    var code: Value { self[.code] }
}

public extension DSScale where Step == DSRadiusStep {
    var none: Value { self[.none] }
    var xs: Value { self[.xs] }
    var sm: Value { self[.sm] }
    var md: Value { self[.md] }
    var lg: Value { self[.lg] }
    var xl: Value { self[.xl] }
    var full: Value { self[.full] }
}

public extension DSScale where Step == DSSpaceStep {
    var none: Value { self[.none] }
    var xxs: Value { self[.xxs] }
    var xs: Value { self[.xs] }
    var sm: Value { self[.sm] }
    var md: Value { self[.md] }
    var lg: Value { self[.lg] }
    var xl: Value { self[.xl] }
    var xxl: Value { self[.xxl] }
    var screen: Value { self[.screen] }
}

public extension DSScale where Step == DSSizeStep {
    var controlSm: Value { self[.controlSm] }
    var controlMd: Value { self[.controlMd] }
    var controlLg: Value { self[.controlLg] }
    var touch: Value { self[.touch] }
    var row: Value { self[.row] }
    var iconSm: Value { self[.iconSm] }
    var iconMd: Value { self[.iconMd] }
    var iconLg: Value { self[.iconLg] }
}

public extension DSScale where Step == DSStrokeStep {
    var none: Value { self[.none] }
    var hairline: Value { self[.hairline] }
    var thin: Value { self[.thin] }
    var thick: Value { self[.thick] }
}

public extension DSScale where Step == DSElevationLevel {
    var none: Value { self[.none] }
    var low: Value { self[.low] }
    var mid: Value { self[.mid] }
    var high: Value { self[.high] }
}
