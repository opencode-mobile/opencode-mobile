import DesignSystemKit
import Foundation

/// What a swatch says about a colour.
public enum ColorFacts {
    /// `#RRGGBB`, with the opacity after it when the colour is see-through.
    public static func hex(_ color: DSColorValue) -> String {
        func byte(_ part: Double) -> Int { Int((part * 255).rounded()) }
        let text = String(format: "#%02X%02X%02X", byte(color.red), byte(color.green), byte(color.blue))
        return color.alpha < 1 ? "\(text) \(Int((color.alpha * 100).rounded()))%" : text
    }

    /// The contrast ratio of WCAG 2 as "4.6 : 1". Cut, not rounded, so 4.46 never reads as a pass.
    public static func contrast(_ first: DSColorValue, _ second: DSColorValue) -> String {
        let ratio = (ratio(first, second) * 10 + 1e-9).rounded(.down) / 10
        return "\(String(format: "%.1f", ratio)) : 1"
    }

    static func ratio(_ first: DSColorValue, _ second: DSColorValue) -> Double {
        let lights = [luminance(first), luminance(second)].sorted()
        return (lights[1] + 0.05) / (lights[0] + 0.05)
    }

    private static func luminance(_ color: DSColorValue) -> Double {
        func linear(_ part: Double) -> Double { part <= 0.04045 ? part / 12.92 : pow((part + 0.055) / 1.055, 2.4) }
        return 0.2126 * linear(color.red) + 0.7152 * linear(color.green) + 0.0722 * linear(color.blue)
    }
}
