import SwiftUI
import Testing
@testable import DesignSystemKit

/// What was added for an app's own look stays out of the styles that do not ask for it.
@MainActor struct OtherStyleTests {
    @Test func theWordOfAStatusLabelHasTheColourOfItsPlace() throws {
        let theme = try DSTheme(style: testStyle(["components": ["statusLabel": ["marker": "dot"]]]))
        let label = DSStatusLabel("Harbour").foregroundStyle(Color(red: 1, green: 0, blue: 0))
        #expect(try !red(picture(label, width: 200, theme: theme)).isNull)
        #expect(try red(picture(label, width: 200, theme: theme.overriding("statusLabel", ["color": "textMuted"]))).isNull)
    }

    @Test func onlyABoxWithTheSystemsCornersIsNotMirrored() {
        var box = dsShape(8)
        #expect(box.layoutDirectionBehavior == .mirrors)
        box.isSystem = true
        #expect(box.layoutDirectionBehavior == .fixed)
        box.squareEdges = .leading
        #expect(box.layoutDirectionBehavior == .mirrors)
    }
}
