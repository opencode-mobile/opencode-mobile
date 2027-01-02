import Foundation
import Testing
@testable import DesignSystemKit

/// A style for tests that need a certain look: Hex with `changes` merged into its file, so the values a
/// test is about stand in the test. Nested objects merge key by key. Its accent is not its primary colour, as
/// Hex's own is, so the two can be told apart. `colors` are roles in both modes.
func testStyle(_ changes: [String: Any], colors: [String: String] = [:]) throws -> DSStyle {
    let url = try #require(Bundle.designSystem.url(forResource: "design-system/styles/hex", withExtension: "json"))
    var file = try #require(try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
    let accent = ["accent": "#5E6AD2", "onAccent": "#FFFFFF", "accentText": "#5E6AD2"]
    file["themes"] = try #require(file["themes"] as? [[String: Any]]).map {
        merged($0, ["light": accent.merging(colors) { $1 }, "dark": accent.merging(["accentText": "#B9C0F5"]) { $1 }.merging(colors) { $1 }])
    }
    let decoder = JSONDecoder()
    decoder.userInfo[.colorFallback] = DSLibrary.shared.catalog.colorFallback
    decoder.userInfo[.textFallback] = DSLibrary.shared.catalog.textFallback
    return try decoder.decode(DSStyle.self, from: JSONSerialization.data(withJSONObject: merged(file, changes)))
}

/// OpenCode with `changes`, a piece of a style file, laid over it: for what no shipped style says. `NSNull` takes a value out.
func openCodeOver(_ changes: [String: Any]) throws -> DSStyle {
    let url = try #require(Bundle.designSystem.url(forResource: "design-system/styles/opencode", withExtension: "json"))
    let file = try #require(try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
    let decoder = JSONDecoder()
    decoder.userInfo[.colorFallback] = DSLibrary.shared.catalog.colorFallback
    decoder.userInfo[.textFallback] = DSLibrary.shared.catalog.textFallback
    return try decoder.decode(DSStyle.self, from: JSONSerialization.data(withJSONObject: merged(file, changes)))
}

/// OpenCode with the line heights of its roles, which it leaves to the font on iOS. For tests that add up heights.
func openCodeWithItsLines() throws -> DSStyle {
    let url = try #require(Bundle.designSystem.url(forResource: "design-system/styles/opencode", withExtension: "json"))
    var file = try #require(try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
    file["platforms"] = nil
    let decoder = JSONDecoder()
    decoder.userInfo[.colorFallback] = DSLibrary.shared.catalog.colorFallback
    decoder.userInfo[.textFallback] = DSLibrary.shared.catalog.textFallback
    return try decoder.decode(DSStyle.self, from: JSONSerialization.data(withJSONObject: file))
}

private func merged(_ base: [String: Any], _ changes: [String: Any]) -> [String: Any] {
    base.merging(changes) { old, new in
        guard let old = old as? [String: Any], let new = new as? [String: Any] else { return new }
        return merged(old, new)
    }.filter { !($0.value is NSNull) }
}
