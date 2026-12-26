import Testing
@testable import DesignSystemKit

@MainActor
struct PressTests {
    /// A quick tap in a scroll view is over in a frame, so the pressed look has to outlast its own fade.
    @Test func everyStyleShowsAPressLongEnoughToSee() {
        for style in DSLibrary.shared.styles {
            let motion = DSTheme(style: style).motion
            let shortest = DSPressPhase<Never>.shortest(motion)
            #expect(shortest >= .milliseconds(200))
            #expect(shortest >= .seconds(2 * motion.seconds(.quick)))
        }
    }
}
