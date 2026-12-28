import SwiftUI

/// "A tint from a picture" in the spec: a colour that the caller takes from a picture, as the ground of words.
extension DSTheme {
    /// Something drawn in a colour of the theme, and the contrast it needs.
    struct Ink {
        let role: DSColorRole
        var opacity = 1.0
        var least = 4.5
    }

    /// `tint` as a ground, taken towards `bg` in steps of a tenth until every one of `inks` can be read on it, and every one of
    /// `shaded` on 80% of it over any picture. When no step does, it is `bg`.
    func tinted(_ tint: DSColorValue, inks: [Ink], shaded: [Ink] = []) -> DSColorValue {
        let values = isDark ? colorTheme.dark : colorTheme.light, white = DSColorValue(red: 1, green: 1, blue: 1), black = DSColorValue(red: 0, green: 0, blue: 0)
        let page = values.bg.mixed(over: white)
        func reads(_ inks: [Ink], on ground: DSColorValue) -> Bool {
            inks.allSatisfy { values[$0.role].mixed($0.opacity, over: ground).contrast(with: ground) >= $0.least }
        }
        for step in stride(from: 10, to: 0, by: -1) {
            let ground = tint.mixed(Double(step) / 10, over: page)
            if reads(inks, on: ground), [white, black].allSatisfy({ reads(shaded, on: ground.mixed(Self.shadeStrength, over: $0)) }) { return ground }
        }
        return page
    }

    /// How strong the shade under words on a picture is.
    static let shadeStrength = 0.8
}

extension DSColorValue {
    init(red: Double, green: Double, blue: Double) {
        func byte(_ part: Double) -> Int { Int((min(1, max(0, part)) * 255).rounded()) }
        self.init(hex: String(format: "#%02X%02X%02X", byte(red), byte(green), byte(blue)))!
    }

    /// This much of it over an opaque colour.
    func mixed(_ strength: Double = 1, over base: DSColorValue) -> DSColorValue {
        let part = alpha * strength
        func mix(_ top: Double, _ under: Double) -> Double { top * part + under * (1 - part) }
        return DSColorValue(red: mix(red, base.red), green: mix(green, base.green), blue: mix(blue, base.blue))
    }

    /// The contrast ratio of WCAG 2 with another opaque colour, from 1 to 21.
    public func contrast(with other: DSColorValue) -> Double {
        let lights = [luminance, other.luminance].sorted()
        return (lights[1] + 0.05) / (lights[0] + 0.05)
    }

    private var luminance: Double {
        func linear(_ part: Double) -> Double { part <= 0.04045 ? part / 12.92 : pow((part + 0.055) / 1.055, 2.4) }
        return 0.2126 * linear(red) + 0.7152 * linear(green) + 0.0722 * linear(blue)
    }
}
