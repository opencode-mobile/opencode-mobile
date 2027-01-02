import Foundation
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Time and curve of what moves. No picture shows them: captures are taken at rest.
@MainActor
struct MoveTests {
    /// A style's own time and curve reach the part that moves.
    @Test(arguments: [
        ("segmentedControl", "thumb", 180, "out", Animation.easeOut(duration: 0.18)), ("pageIndicator", "mark", 200, "inOut", .easeInOut(duration: 0.2)),
        ("progressBar", "fill", 250, "out", .easeOut(duration: 0.25)), ("slider", "thumb", 120, "out", .easeOut(duration: 0.12)),
    ])
    func aStyleSaysHowAPartMoves(id: String, part: String, ms: Int, curve: String, drawn: Animation) throws {
        let style = try testStyle(["moves": [id: [part: ["ms": ms, "curve": curve] as [String: Any]]]])
        #expect(DSTheme(style: style).component(id).animation(part, or: nil) == drawn)
    }

    @Test func aStyleThatSaysNothingKeepsItsOwnTimes() {
        for style in DSLibrary.shared.styles where style.id != "opencode" {
            #expect(style.moves.isEmpty, "\(style.id)")
            #expect(DSTheme(style: style).component("progressBar").animation("fill", or: .linear(duration: 9)) == .linear(duration: 9))
        }
    }

    @Test func aMovementIsATimeASpringOrAtOnce() throws {
        func move(_ json: String) throws -> DSMove { try JSONDecoder().decode(DSMove.self, from: Data(json.utf8)) }
        #expect(try move(#"{ "ms": 200, "curve": "inOut" }"#).animation == .easeInOut(duration: 0.2))
        #expect(try move(#"{ "ms": 200, "curve": "standard" }"#).animation == .timingCurve(0.4, 0, 0.2, 1, duration: 0.2))
        #expect(try move(#"{ "ms": 200, "curve": "accelerate" }"#).animation == .timingCurve(0.4, 0, 1, 1, duration: 0.2))
        #expect(try move(#"{ "ms": 0 }"#).animation == nil)
        let spring = try move(#"{ "spring": 340, "damping": 0.72, "after": 90 }"#)
        #expect(spring.animation == .spring(response: 0.34, dampingFraction: 0.72) && spring.after == 0.09)
    }

    @Test func aPlatformMovesAPartItsOwnWay() throws {
        let style = try testStyle([
            "moves": ["button": ["press": ["ms": 100, "curve": "out"], "enable": ["ms": 0]]], "platforms": ["ios": ["moves": ["button": ["press": ["ms": 120, "curve": "out"]]]]],
        ])
        #expect(style.moves["button"]?["press"]?.animation == .easeOut(duration: 0.12) && style.moves["button"]?["enable"] != nil)
    }
}
