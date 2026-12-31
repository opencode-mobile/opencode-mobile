import SwiftUI

/// One style file: everything about how the components look.
public struct DSStyle: Decodable, Sendable, Identifiable {
    public let id: String
    public let name: String
    public let blurb: String
    public let themes: [DSColorTheme]
    public let typography: DSScale<DSTextRole, DSTextStyle>
    public let shape: DSScale<DSRadiusStep, CGFloat>
    public let spacing: DSScale<DSSpaceStep, CGFloat>
    public let size: DSScale<DSSizeStep, CGFloat>
    public let stroke: DSScale<DSStrokeStep, CGFloat>
    public let icon: DSIconMetrics
    public let elevation: DSScale<DSElevationLevel, DSElevation>
    public let motion: DSMotion
    public let state: DSStateStyle
    /// Setting overrides per component id, `renderer` included.
    public internal(set) var components: [String: [String: String]]
    /// The named looks per component id: the settings each changes.
    public internal(set) var looks: [String: [String: [String: String]]]
    /// Sizes between two steps, per component id: "Sizes between two steps" in the spec.
    var between: [String: DSBetweenSizes]
    /// Pills have the system's own round ends, as SwiftUI's `Capsule` draws them, and no true arcs.
    let hasSystemCorners: Bool
    /// What lies between two pixels is rounded as the platform's own views round it.
    let hasSystemPixels: Bool
    /// What stands on glass keeps the colours it has on a solid surface.
    let keepsColorsOnGlass: Bool
    /// How strong `fill: tint` is, per component id and tone.
    var tint: [String: [String: Double]]
    /// How a part moves where it does not take one of the times of `motion`, per component id and part.
    var moves: [String: [String: DSMove]]

    private enum CodingKeys: String, CodingKey {
        case id, name, blurb, themes, typography, shape, spacing, size, stroke, icon, elevation, motion, state, components, looks, between, tint, moves, alpha, platforms
    }

    /// What the style says for this platform alone: "Where an app differs between its platforms" in the spec.
    private struct Platform: Decodable {
        let lines: String?
        let haptics: [String]?
        let corners: String?
        let pixels: String?
        let glass: String?
        let between: [String: DSBetweenSizes]?
        let components: [String: DSOverrides]?
        let moves: [String: [String: DSMove]]?
        let looks: [String: [String: DSOverrides]]?
        let state: State?
    }

    /// What a press does here.
    private struct State: Decodable {
        let press: DSStateStyle.Press?
        let pressedOverlay: Double?
        let pressScale: CGFloat?
        let pressPlace: DSStateStyle.PressPlace?
        let pressLeast: Double?
        let holdHaptic: DSStateStyle.HoldHaptic?
    }

    public init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: CodingKeys.self)
        id = try container.decode(String.self, forKey: .id)
        name = try container.decode(String.self, forKey: .name)
        blurb = try container.decode(String.self, forKey: .blurb)
        // The exact share of a role, where the two digits of its colour only come near it.
        let alpha = try container.decodeIfPresent([String: Double].self, forKey: .alpha) ?? [:]
        themes = try container.decode([DSColorTheme].self, forKey: .themes).map { alpha.isEmpty ? $0 : $0.withAlpha(alpha) }
        guard !themes.isEmpty else {
            throw DecodingError.dataCorruptedError(forKey: .themes, in: container, debugDescription: "a style needs a theme")
        }
        let platform = try container.decodeIfPresent([String: Platform].self, forKey: .platforms)?["ios"]
        hasSystemCorners = platform?.corners == "system"
        hasSystemPixels = platform?.pixels == "system"
        keepsColorsOnGlass = platform?.glass == "system"
        let keepsLines = platform?.lines == "font"
        typography = try container.decode(DSScale<DSTextRole, DSTextStyle>.self, forKey: .typography).mapSteps { role, text in
            let own = keepsLines ? text.withFontLines : text
            return role.isTitle ? own.asTitle : own
        }
        shape = try container.decode(DSScale<DSRadiusStep, CGFloat>.self, forKey: .shape)
        spacing = try container.decode(DSScale<DSSpaceStep, CGFloat>.self, forKey: .spacing)
        size = try container.decode(DSScale<DSSizeStep, CGFloat>.self, forKey: .size)
        stroke = try container.decode(DSScale<DSStrokeStep, CGFloat>.self, forKey: .stroke)
        icon = try container.decode(DSIconMetrics.self, forKey: .icon)
        elevation = try container.decode(DSScale<DSElevationLevel, DSElevation>.self, forKey: .elevation)
        var motion = try container.decode(DSMotion.self, forKey: .motion)
        if let scale = platform?.state?.pressScale { motion.pressScale = scale }
        self.motion = motion
        var state = try container.decode(DSStateStyle.self, forKey: .state)
        if let press = platform?.state?.press { state.press = press }
        if let overlay = platform?.state?.pressedOverlay { state.pressedOverlay = overlay }
        if let place = platform?.state?.pressPlace { state.pressPlace = place }
        if let least = platform?.state?.pressLeast { state.pressLeast = least }
        if let haptic = platform?.state?.holdHaptic { state.holdHaptic = haptic }
        if let haptics = platform?.haptics { state.haptics = haptics }
        self.state = state
        components = try (container.decodeIfPresent([String: DSOverrides].self, forKey: .components)?.mapValues(\.values) ?? [:])
            .merging(platform?.components?.mapValues(\.values) ?? [:]) { $0.merging($1) { $1 } }
        looks = try (container.decodeIfPresent([String: [String: DSOverrides]].self, forKey: .looks)?.mapValues { $0.mapValues(\.values) } ?? [:])
            .merging(platform?.looks?.mapValues { $0.mapValues(\.values) } ?? [:]) { $0.merging($1) { $0.merging($1) { $1 } } }
        between = try (container.decodeIfPresent([String: DSBetweenSizes].self, forKey: .between) ?? [:])
            .merging(platform?.between ?? [:]) { $0.merging($1) }
        tint = try container.decodeIfPresent([String: [String: Double]].self, forKey: .tint) ?? [:]
        moves = try (container.decodeIfPresent([String: [String: DSMove]].self, forKey: .moves) ?? [:])
            .merging(platform?.moves ?? [:]) { $0.merging($1) { $1 } }
    }
}

/// Setting overrides of one component. Values that are not words belong to a newer spec and are skipped.
private struct DSOverrides: Decodable {
    let values: [String: String]

    init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: DSCodingKey.self)
        var values: [String: String] = [:]
        for key in container.allKeys {
            values[key.stringValue] = try? container.decode(String.self, forKey: key)
        }
        self.values = values
    }
}

/// The sizes a style gives the named controls of one component, for the default and for some of its looks.
struct DSBetweenSizes: Decodable, Sendable, Equatable {
    var sizes: [String: CGFloat] = [:]
    var looks: [String: [String: CGFloat]] = [:]

    init(_ sizes: [String: CGFloat] = [:], looks: [String: [String: CGFloat]] = [:]) {
        self.sizes = sizes
        self.looks = looks
    }

    /// These sizes, and those of `other` in their place where it has them.
    func merging(_ other: DSBetweenSizes) -> DSBetweenSizes {
        DSBetweenSizes(sizes.merging(other.sizes) { $1 }, looks: looks.merging(other.looks) { $0.merging($1) { $1 } })
    }

    init(from decoder: any Decoder) throws {
        let container = try decoder.container(keyedBy: DSCodingKey.self)
        for key in container.allKeys {
            if let units = try? container.decode(CGFloat.self, forKey: key) {
                sizes[key.stringValue] = units
            } else {
                looks[key.stringValue] = try container.decode([String: CGFloat].self, forKey: key)
            }
        }
    }
}

/// A colour set of a style, for light and for dark.
public struct DSColorTheme: Decodable, Sendable, Identifiable {
    public let id: String
    public let name: String
    public let light: DSScale<DSColorRole, DSColorValue>
    public let dark: DSScale<DSColorRole, DSColorValue>

    fileprivate func withAlpha(_ alpha: [String: Double]) -> DSColorTheme {
        func exact(_ colors: DSScale<DSColorRole, DSColorValue>) -> DSScale<DSColorRole, DSColorValue> {
            colors.mapSteps { role, color in alpha[role.rawValue].map(color.withAlpha) ?? color }
        }
        return DSColorTheme(id: id, name: name, light: exact(light), dark: exact(dark))
    }
}

/// A colour written as `#RRGGBB` or `#RRGGBBAA`.
public struct DSColorValue: Decodable, Sendable, Equatable {
    public let hex: String
    public let red, green, blue: Double
    public private(set) var alpha: Double

    public init?(hex: String) {
        let digits = hex.dropFirst()
        guard hex.hasPrefix("#"), digits.count == 6 || digits.count == 8, let value = UInt32(digits, radix: 16) else { return nil }
        let rgba = digits.count == 6 ? value << 8 | 0xFF : value
        self.hex = hex
        red = Double(rgba >> 24 & 0xFF) / 255
        green = Double(rgba >> 16 & 0xFF) / 255
        blue = Double(rgba >> 8 & 0xFF) / 255
        alpha = Double(rgba & 0xFF) / 255
    }

    func withAlpha(_ alpha: Double) -> DSColorValue {
        var copy = self
        copy.alpha = alpha
        return copy
    }

    public init(from decoder: any Decoder) throws {
        let container = try decoder.singleValueContainer()
        let hex = try container.decode(String.self)
        guard let value = Self(hex: hex) else {
            throw DecodingError.dataCorruptedError(in: container, debugDescription: "not a colour: \(hex)")
        }
        self = value
    }

    public var color: Color { Color(.sRGB, red: red, green: green, blue: blue, opacity: alpha) }

    /// What it comes to over an opaque colour.
    func over(_ base: DSColorValue) -> Color {
        func mix(_ top: Double, _ under: Double) -> Double { top * alpha + under * (1 - alpha) }
        return Color(.sRGB, red: mix(red, base.red), green: mix(green, base.green), blue: mix(blue, base.blue))
    }
}

/// One typography role. Draw text with it through `dsTextStyle(_:)`.
public struct DSTextStyle: Decodable, Sendable, Equatable {
    public enum Family: String, CaseIterable, Decodable, Sendable { case sans, serif, mono, rounded }
    public enum Case: String, Decodable, Sendable { case none, upper }

    public let family: Family
    public let size: CGFloat
    public let weight: Int
    /// Absolute, at the default text size.
    public let lineHeight: CGFloat
    /// In em.
    public let tracking: CGFloat
    public let `case`: Case
    /// Whether it is one of the large roles, whose words draw in `textStrong`.
    private(set) var isTitle = false

    private enum CodingKeys: String, CodingKey { case family, size, weight, lineHeight, tracking, `case` }

    var asTitle: DSTextStyle {
        var copy = self
        copy.isTitle = true
        return copy
    }

    /// The height and the tracking the font has by itself.
    var withFontLines: DSTextStyle {
        DSTextStyle(
            family: family, size: size, weight: weight, lineHeight: size * (family.metrics.ascent + family.metrics.descent), tracking: 0, case: `case`,
            isTitle: isTitle
        )
    }

    /// In capitals only where the words are.
    var asWritten: DSTextStyle {
        DSTextStyle(family: family, size: size, weight: weight, lineHeight: lineHeight, tracking: tracking, case: .none, isTitle: isTitle)
    }

    func weighing(_ weight: Int) -> DSTextStyle {
        DSTextStyle(family: family, size: size, weight: weight, lineHeight: lineHeight, tracking: tracking, case: `case`, isTitle: isTitle)
    }

    /// As far from this one to `other` as `size` lies between their sizes. Weight and family stay.
    func reaching(_ size: CGFloat, towards other: DSTextStyle) -> DSTextStyle {
        guard other.size != self.size else { return self }
        let part = (size - self.size) / (other.size - self.size)
        return DSTextStyle(
            family: family, size: size, weight: weight, lineHeight: lineHeight + (other.lineHeight - lineHeight) * part,
            tracking: tracking + (other.tracking - tracking) * part, case: `case`
        )
    }

    /// This one as large as another.
    func sized(as other: DSTextStyle) -> DSTextStyle {
        DSTextStyle(family: family, size: other.size, weight: weight, lineHeight: other.lineHeight, tracking: tracking, case: `case`)
    }

    /// The font at `size`, or at a size already scaled for Dynamic Type.
    public func font(size scaled: CGFloat? = nil) -> Font {
        .system(size: scaled ?? size, weight: fontWeight, design: design)
    }

    var design: Font.Design {
        switch family {
        case .sans: .default
        case .serif: .serif
        case .mono: .monospaced
        case .rounded: .rounded
        }
    }

    var fontWeight: Font.Weight { Self.weight(weight) }

    static func weight(_ weight: Int) -> Font.Weight {
        switch weight {
        case ..<150: .ultraLight
        case ..<250: .thin
        case ..<350: .light
        case ..<450: .regular
        case ..<550: .medium
        case ..<650: .semibold
        case ..<750: .bold
        case ..<850: .heavy
        default: .black
        }
    }
}

public struct DSIconMetrics: Decodable, Sendable {
    /// Line weight of every glyph, on the 24 unit grid.
    public let strokeWidth: CGFloat
}

/// A shadow in the theme's `shadow` colour. `blur` 0 is a hard copy of the shape.
public struct DSElevation: Decodable, Sendable, Equatable {
    public let x: CGFloat
    public let y: CGFloat
    public let blur: CGFloat
    public let opacity: Double

    /// Draws nothing.
    public static let none = DSElevation(x: 0, y: 0, blur: 0, opacity: 0)

    public var isNone: Bool { opacity == 0 || (x == 0 && y == 0 && blur == 0) }
}

public struct DSMotion: Decodable, Sendable {
    public enum Speed: Sendable { case quick, standard, slow }

    private let quick: Double
    private let standard: Double
    private let slow: Double
    private let easing: [Double]
    public fileprivate(set) var pressScale: CGFloat

    public func seconds(_ speed: Speed) -> Double {
        switch speed {
        case .quick: quick / 1000
        case .standard: standard / 1000
        case .slow: slow / 1000
        }
    }

    public func animation(_ speed: Speed) -> Animation { animation(seconds: seconds(speed)) }

    /// The style's easing over a time of a component's own.
    func animation(seconds: Double) -> Animation {
        guard easing.count == 4 else { return .linear(duration: seconds) }
        return .timingCurve(easing[0], easing[1], easing[2], easing[3], duration: seconds)
    }
}

public struct DSStateStyle: Decodable, Sendable {
    public enum Press: String, Decodable, Sendable { case overlay, scale, sink }
    /// The colour of a solid fill's border: the fill itself, or `borderStrong`.
    public enum SolidBorder: String, Decodable, Sendable { case fill, border }
    /// Whether the tint of a press lies under what a control holds, or over it.
    enum PressPlace: String, Decodable, Sendable { case under, over }
    /// What a long press feels like.
    enum HoldHaptic: String, Decodable, Sendable { case medium, soft }

    public fileprivate(set) var press: Press
    public fileprivate(set) var pressedOverlay: Double
    public let disabledOpacity: Double
    public let focusWidth: CGFloat
    public let focusOffset: CGFloat
    public let solidBorder: SolidBorder
    /// The components that tick when a person changes their value. Nil is all of them.
    var haptics: [String]?
    /// Nil is `under`.
    var pressPlace: PressPlace?
    /// How many milliseconds a press shows at least. Nil is `DSPressMotion.shortest`.
    var pressLeast: Double?
    /// Nil is `medium`.
    var holdHaptic: HoldHaptic?
}
