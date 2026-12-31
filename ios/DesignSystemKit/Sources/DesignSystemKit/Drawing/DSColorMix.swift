import SwiftUI

extension Color {
    /// This colour with `share` of another in it, mixed in Oklab as `Color.mix` does by itself, which iOS 17 does not have. Both are opaque.
    func dsMixed(with other: Color, by share: Double) -> Color {
        let environment = EnvironmentValues(), own = DSOklab(resolve(in: environment)), more = DSOklab(other.resolve(in: environment))
        return DSOklab(value: own.value + (more.value - own.value) * share).color
    }
}

/// Lightness and two axes of colour, evenly spaced to the eye.
private struct DSOklab {
    let value: SIMD3<Double>

    init(value: SIMD3<Double>) { self.value = value }

    init(_ color: Color.Resolved) {
        let red = Double(color.linearRed), green = Double(color.linearGreen), blue = Double(color.linearBlue)
        let long = cbrt(0.4122214708 * red + 0.5363325363 * green + 0.0514459929 * blue)
        let medium = cbrt(0.2119034982 * red + 0.6806995451 * green + 0.1073969566 * blue)
        let short = cbrt(0.0883024619 * red + 0.2817188376 * green + 0.6299787005 * blue)
        value = SIMD3(
            0.2104542553 * long + 0.7936177850 * medium - 0.0040720468 * short,
            1.9779984951 * long - 2.4285922050 * medium + 0.4505937099 * short,
            0.0259040371 * long + 0.7827717662 * medium - 0.8086757660 * short
        )
    }

    var color: Color {
        func cube(_ root: Double) -> Double { root * root * root }
        let long = cube(value.x + 0.3963377774 * value.y + 0.2158037573 * value.z)
        let medium = cube(value.x - 0.1055613458 * value.y - 0.0638541728 * value.z)
        let short = cube(value.x - 0.0894841775 * value.y - 1.2914855480 * value.z)
        return Color(
            .sRGBLinear,
            red: 4.0767416621 * long - 3.3077115913 * medium + 0.2309699292 * short,
            green: -1.2684380046 * long + 2.6097574011 * medium - 0.3413193965 * short,
            blue: -0.0041960863 * long - 0.7034186147 * medium + 1.7076147010 * short
        )
    }
}
