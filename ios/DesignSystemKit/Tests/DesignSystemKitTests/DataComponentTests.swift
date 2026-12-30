import Foundation
import Testing
@testable import DesignSystemKit

@MainActor
struct DataComponentTests {
    private let catalog = DSLibrary.shared.catalog
    private let english = Locale(identifier: "en_US")

    @Test func variantsMatchTheCatalogue() throws {
        func values(_ id: String, _ axis: String) throws -> [String] {
            let component = try #require(catalog.component(id))
            return try CatalogPending.drawn(#require(component.variants.first { $0.id == axis }).values, of: "\(id).\(axis)")
        }
        #expect(try values("card", "emphasis") == DSCardEmphasis.allCases.map(\.rawValue))
        #expect(try values("card", "media") == DSCardMedia.allCases.map(\.rawValue))
        #expect(try values("tag", "tone") == DSTag.Tone.allCases.map(\.rawValue))
        #expect(try values("badge", "kind") == DSBadge.Kind.allCases.map(\.rawValue))
        #expect(try values("badge", "tone") == DSBadge.Tone.allCases.map(\.rawValue))
        #expect(try values("statTile", "trend") == DSStatTile.Trend.allCases.map(\.rawValue))
        #expect(try values("meter", "kind") == DSMeter.Kind.allCases.map(\.rawValue))
        #expect(try values("meter", "tone") == DSMeter.Tone.allCases.map(\.rawValue))
        #expect(try values("codeSnippet", "kind") == DSCodeSnippet.Kind.allCases.map(\.rawValue))
    }

    @Test func badgeStopsCountingAt99() {
        #expect(DSBadge.text(7, locale: english) == "7")
        #expect(DSBadge.text(99, locale: english) == "99")
        #expect(DSBadge.text(100, locale: english) == "99+")
    }

    @Test func meterRoundsToSegmentsAndStaysInRange() {
        #expect(DSMeter.litSegments(0, of: 8) == 0)
        #expect(DSMeter.litSegments(0.6, of: 8) == 5)
        #expect(DSMeter.litSegments(1, of: 8) == 8)
        #expect(DSMeter.litSegments(4, of: 8) == 8)
        #expect(DSMeter.litSegments(0.75, of: 4) == 3)
        #expect(DSMeter.litSegments(0.5, of: 1) == 1)
        #expect(DSMeter.clamped(-1) == 0)
        #expect(DSMeter.clamped(.nan) == 0)
    }
}
