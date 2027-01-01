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

/// "`primary` as ink" in the spec: a brand colour made for a fill can be too light for a word or a glyph.
extension DSTheme {
    /// `accent` as ink is `accentText`. `primary` is itself where it reads on all of `grounds`, and else `accentText`.
    func ink(_ tone: DSTone, _ mark: DSMark, on grounds: [DSColorValue]) -> DSColorRole {
        guard tone == .primary || tone == .neutral else { return tone.textRole }
        return grounds.allSatisfy { values.primary.contrast(with: $0) >= (mark == .word ? 4.5 : 3) } ? .primary : .accentText
    }

    /// Whether `role` can be seen as a mark on `strength` of the text's colour over `track`, wherever a control can stand.
    func isSeen(_ role: DSColorRole, onText strength: Double, over track: DSColorRole?) -> Bool {
        [DSColorRole.bg, .surface, .surfaceRaised].allSatisfy { base in
            let under = track.map { ground($0, on: base) } ?? ground(base), plate = values.text.mixed(strength, over: under)
            return values[role].mixed(over: plate).contrast(with: plate) >= 3
        }
    }

    /// The tint of the system's calendar, which has one for three things: today's number and the arrows on the ground, and the disc of
    /// today when it is chosen. It is the picker's own colour or `accentText`, whichever is easier to read where it is hardest. Nil where
    /// neither reads in all of them: the library draws the month there.
    func calendarTint(_ tone: DSTone) -> DSColorRole? {
        let own: DSColorRole = tone == .accent ? .accent : .primary
        let best = calendarContrast(.accentText).least > calendarContrast(own).least ? .accentText : own
        return calendarContrast(best).least >= Self.leastCalendarContrast ? best : nil
    }

    /// Of a number. The arrows are in the same colour on the same ground, and need less.
    static let leastCalendarContrast = 4.5

    /// How well the number reads on a disc of `role`, and `role` on everything a calendar can stand on.
    func calendarContrast(_ role: DSColorRole) -> (chosen: Double, ink: Double, least: Double) {
        let tint = ground(role), chosen = tint.systemNumber.contrast(with: tint)
        let ink = everyGround.map { tint.contrast(with: $0) }.min() ?? 1
        return (chosen, ink, min(chosen, ink))
    }

    private var values: DSScale<DSColorRole, DSColorValue> { isDark ? colorTheme.dark : colorTheme.light }

    /// A role as it comes out on the page, or on another one.
    func ground(_ role: DSColorRole, on base: DSColorRole = .bg) -> DSColorValue {
        let page = values.bg.mixed(over: DSColorValue(red: 1, green: 1, blue: 1)), under = base == .bg ? page : values[base].mixed(over: page)
        return values[role].mixed(over: under)
    }

    /// Everything that Tabs and a calendar can stand on.
    var everyGround: [DSColorValue] { [DSColorRole.bg, .bgSubtle, .bgDeep, .surface, .surfaceRaised, .surfaceSunken].map { ground($0) } }

    /// The same with a neutral fill on each, such as a pill or the band of a range.
    func withNeutralFill(_ grounds: [DSColorValue]) -> [DSColorValue] { grounds + grounds.map { values.surfaceSunken.mixed(over: $0) } }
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

    /// What the system's calendar writes on a disc of this colour: black where it is very light, and else white, also where black would
    /// read better. Measured on iOS 27.2 in both modes: the lightest with white is at 0.79, the darkest with black at 0.80.
    var systemNumber: DSColorValue {
        let isVeryLight = 0.2126 * red + 0.7152 * green + 0.0722 * blue >= 0.797, part = isVeryLight ? 0.0 : 1
        return DSColorValue(red: part, green: part, blue: part)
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
