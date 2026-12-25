import Foundation
import Testing
@testable import DesignSystemKit

/// A style for tests that need a certain look: Hex with `changes` merged into its file, so the values a
/// test is about stand in the test. Nested objects merge key by key.
func testStyle(_ changes: [String: Any]) throws -> DSStyle {
    let url = try #require(Bundle.designSystem.url(forResource: "design-system/styles/hex", withExtension: "json"))
    let file = try #require(try JSONSerialization.jsonObject(with: Data(contentsOf: url)) as? [String: Any])
    return try JSONDecoder().decode(DSStyle.self, from: JSONSerialization.data(withJSONObject: merged(file, changes)))
}

private func merged(_ base: [String: Any], _ changes: [String: Any]) -> [String: Any] {
    base.merging(changes) { old, new in
        guard let old = old as? [String: Any], let new = new as? [String: Any] else { return new }
        return merged(old, new)
    }
}
