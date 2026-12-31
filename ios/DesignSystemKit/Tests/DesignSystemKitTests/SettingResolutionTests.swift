import Foundation
import Testing
@testable import DesignSystemKit

/// `child` extends `parent`; the style under test overrides both in different ways.
struct SettingResolutionTests {
    private static let catalog = """
    { "version": 9, "futureField": true, "groups": [], "colorFallback": { "surfaceQuiet": "surface", "borderSoft": "border", "borderControl": "borderStrong", "dangerText": "danger",
      "bgDeep": "bgSubtle", "textSoft": "text", "textStrong": "text", "textFaint": "textMuted", "link": "accentText", "glyphMuted": "textMuted", "glyphFaint": "borderStrong", "surfacePressed": "surfaceSunken",
      "surfaceFloating": "surfaceRaised", "selection": "accent", "onSelection": "onAccent" },
      "textFallback": { "displayLarge": "display", "figure": "title", "bodyTight": "body", "micro": "labelSmall", "supporting": "caption" }, "components": [
      { "id": "parent", "title": "Parent", "group": "g", "wave": 1, "summary": "",
        "style": { "radius": { "type": "radius", "default": "md" }, "gap": { "type": "space", "default": "lg" },
                   "stroke": { "type": "stroke", "default": "thin" }, "fill": { "options": ["solid", "outline"], "default": "solid" } } },
      { "id": "child", "title": "Child", "group": "g", "wave": 1, "summary": "", "extends": "parent",
        "style": { "radius": { "type": "radius", "default": "xs" }, "stroke": { "type": "stroke", "default": "none" } } }
    ] }
    """

    private func theme(_ components: [String: [String: String]]) throws -> DSTheme {
        let folder = FileManager.default.temporaryDirectory.appending(path: "ds-\(UUID().uuidString)")
        defer { try? FileManager.default.removeItem(at: folder) }
        let bundled = try #require(Bundle.designSystem.url(forResource: "design-system", withExtension: nil))
        try FileManager.default.copyItem(at: bundled, to: folder)
        try Data(Self.catalog.utf8).write(to: folder.appending(path: "catalog.json"))
        var theme = try DSTheme(style: DSLibrary.shared.defaultStyle, library: DSLibrary(folder: folder))
        for (id, settings) in components { theme = theme.overriding(id, settings) }
        return theme
    }

    private func value(_ key: String, in theme: DSTheme) -> (String, DSResolvedSetting.Source)? {
        theme.component("child").settings.first { $0.key == key }.map { ($0.value, $0.source) }
    }

    @Test func ownOverrideWins() throws {
        let theme = try theme(["child": ["radius": "lg"], "parent": ["radius": "xl"]])
        #expect(try #require(value("radius", in: theme)) == ("lg", .style))
        #expect(theme.component("child").radius("radius") == theme.shape.lg)
        #expect(theme.component("parent").radius("radius") == theme.shape.xl)
    }

    @Test func parentOverrideBeatsTheOwnDefault() throws {
        let theme = try theme(["parent": ["stroke": "thick"]])
        #expect(try #require(value("stroke", in: theme)) == ("thick", .parentStyle))
        #expect(theme.component("child").stroke("stroke") == theme.stroke.thick)
    }

    @Test func ownDefaultBeatsTheParentDefault() throws {
        #expect(try #require(value("radius", in: theme([:]))) == ("xs", .default))
    }

    @Test func parentDefaultIsLast() throws {
        let theme = try theme([:])
        #expect(try #require(value("gap", in: theme)) == ("lg", .parentDefault))
        #expect(theme.component("child").space("gap") == theme.space.lg)
        #expect(theme.component("child").fill("fill") == .solid)
        #expect(theme.component("child").settings.map(\.key) == ["radius", "stroke", "gap", "fill"])
    }

    @Test func rendererIsNotInherited() throws {
        let theme = try theme(["parent": ["renderer": "test.parent"]])
        #expect(theme.component("parent").renderer == "test.parent")
        #expect(theme.component("child").renderer == nil)
    }

    /// Every setting of every component resolves to a value its scale has, in every shipped style.
    @Test func everyShippedSettingResolves() {
        for style in DSLibrary.shared.styles {
            let theme = DSTheme(style: style)
            for entry in DSLibrary.shared.catalog.components {
                for resolved in theme.component(entry.id).settings {
                    let allowed: [String] = switch resolved.setting.type {
                    case "radius": DSRadiusStep.allCases.map(\.rawValue)
                    case "stroke": DSStrokeStep.allCases.map(\.rawValue)
                    case "material": DSMaterial.allCases.map(\.rawValue)
                    case "elevation": DSElevationLevel.allCases.map(\.rawValue)
                    case "space": DSSpaceStep.allCases.map(\.rawValue)
                    case "size": DSSizeStep.allCases.map(\.rawValue)
                    case "text": DSTextRole.allCases.map(\.rawValue)
                    case "color": DSColorRole.allCases.map(\.rawValue)
                    default: resolved.setting.options ?? []
                    }
                    #expect(allowed.contains(resolved.value), "\(style.id) \(entry.id).\(resolved.key) = \(resolved.value)")
                }
            }
        }
    }
}
