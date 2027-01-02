import SwiftUI
import Testing
@testable import DesignSystemKit

/// The chosen part of a Segmented Control stands out from its track, and never looks sunken.
@MainActor
struct RaisedSegmentTests {
    private func luminance(_ color: DSColorValue) -> Double {
        func linear(_ value: Double) -> Double { value <= 0.04045 ? value / 12.92 : pow((value + 0.055) / 1.055, 2.4) }
        return 0.2126 * linear(Double(color.red)) + 0.7152 * linear(Double(color.green)) + 0.0722 * linear(Double(color.blue))
    }

    /// The chosen first segment and the third one, both above their words.
    private func drawn(_ theme: DSTheme, on ground: Color) throws -> (plate: Double, track: Double) {
        let options = ["a", "b", "c"].map { DSInputOption($0, label: $0) }
        let control = DSSegmentedControl(options, selection: .constant("a"), width: .fill, accessibilityLabel: "Test").frame(width: 300)
        let pixel = try sRGB(picture(control.background(ground), theme: theme))
        return (luminance(pixel(50, 7)), luminance(pixel(250, 7)))
    }

    private static let raised = DSLibrary.shared.styles.filter {
        let style = DSTheme(style: $0).component("segmentedControl")
        return style.option("indicator") == "raised" && style.fill("thumbFill") == .raised
    }

    @Test func itIsLighterThanItsTrackInDark() throws {
        #expect(Self.raised.contains { $0.id == "opencode" })
        for style in Self.raised {
            for colors in style.themes {
                let theme = DSTheme(style: style, themeID: colors.id, dark: true)
                for (name, ground) in [("page", theme.colors.bg), ("card", theme.colors.surface)] {
                    let (plate, track) = try drawn(theme, on: ground), contrast = (plate + 0.05) / (track + 0.05)
                    #expect(contrast > 1.25, "\(style.id) \(colors.id) on a \(name): \(contrast)")
                }
            }
        }
    }

    /// The quiet colour of a count is made for a darker ground. The dot keeps its own colour where it can be seen.
    @Test func whatStandsOnItCanBeRead() throws {
        var ownDots: Set<String> = [], otherDots: Set<String> = []
        for style in Self.raised {
            for colors in style.themes {
                let theme = DSTheme(style: style, themeID: colors.id, dark: true), look = DSSegmentLook(theme, line: 20)
                #expect(look.selectedCount == look.selected.fill.content, "\(style.id) \(colors.id)")
                if look.selectedDot == theme.colors.accent { ownDots.insert(style.id) } else { otherDots.insert(style.id) }
            }
        }
        #expect(ownDots.contains("opencode") && !otherDots.contains("opencode"))
        #expect(otherDots.isSuperset(of: ["reddit", "bolt", "linear"]), "\(otherDots.sorted())")
    }

    @Test func inLightItIsTheRaisedGroundWithItsShadow() throws {
        for style in Self.raised {
            let theme = DSTheme(style: style, dark: false), look = DSSegmentLook(theme, line: 20)
            #expect(look.selected.fill.background == theme.fill(.raised, tone: .primary).background, "\(style.id)")
            #expect(look.selectedCount == look.countColor && look.selectedDot == theme.colors.accent, "\(style.id)")
            #expect(look.selected.elevation == theme.elevation.low, "\(style.id)")
        }
    }
}
