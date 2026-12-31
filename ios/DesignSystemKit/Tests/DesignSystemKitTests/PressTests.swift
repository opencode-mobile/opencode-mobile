import SwiftUI
import Testing
@testable import DesignSystemKit

/// How a press and a pointer look and move. That the tint is drawn like this is seen on a simulator.
@MainActor struct PressTests {
    @Test func aTintIsThereAtOnceAndLeavesOverQuick() {
        for style in DSLibrary.shared.styles {
            let motion = DSTheme(style: style).motion
            #expect(DSPressMotion.tint(isPressed: true, motion, reducesMotion: false) == nil, "\(style.id)")
            #expect(DSPressMotion.tint(isPressed: false, motion, reducesMotion: false) == motion.animation(.quick), "\(style.id)")
            #expect(DSPressMotion.move(motion, reducesMotion: false) == motion.animation(.quick), "\(style.id)")
        }
    }

    @Test func withLessMotionNothingFades() {
        let motion = DSTheme(style: DSLibrary.shared.defaultStyle).motion
        #expect([true, false].allSatisfy { DSPressMotion.tint(isPressed: $0, motion, reducesMotion: true) == nil })
        #expect(DSPressMotion.move(motion, reducesMotion: true) == nil)
    }

    /// A quick tap in a scroll view is over in a frame. The tint no longer needs time to fade in, so this holds for the slowest style too.
    @Test func aPressShowsForAFifthOfASecond() {
        var state = DSLibrary.shared.defaultStyle.state
        #expect(DSPressMotion.least(state) == .milliseconds(200))
        state.pressLeast = 0
        #expect(DSPressMotion.least(state) == .zero)
    }

    /// SwiftUI adds what is left of the last press as it leaves, which was twice the tint in the first frame of a quick tap.
    @Test func noFrameIsStrongerThanThePress() {
        var tint = DSTintStrength(strength: 0.12, limit: 0.12)
        tint.animatableData = 0.24
        #expect(tint.drawn == 0.12)
        tint.animatableData = 0.05
        #expect(tint.drawn == 0.05)
        tint.animatableData = -0.01
        #expect(tint.drawn == 0)
    }

    // MARK: On glass

    @Test func aPointerIsHalfWayToAPressOnGlass() throws {
        let theme = DSTheme(style: DSLibrary.shared.defaultStyle), glass = theme.onGlass
        let plain = glass.inside(DSBox(glass.fill(.tonal), radius: 0)), most = glass.inside(DSBox(glass.selected(glass.fill(.tonal)), radius: 0))
        #expect(theme.hoverStrength == 0, "the system's highlight is there")
        #expect(abs(glass.hoverStrength - 0.06) < 1e-9)
        #expect(abs(1 - (1 - 0.06) * (1 - plain.hoverStrength) - 0.09) < 1e-9)
        #expect(most.hoverStrength == 0)
    }

    /// All washes over each other, with a pointer or a finger on any of the boxes.
    @Test func noWashesTogetherAreStrongerThanAPress() {
        let glass = DSTheme(style: DSLibrary.shared.defaultStyle).onGlass
        func fills(_ theme: DSTheme) -> [DSFillStyle] { [.plain(.black), theme.fill(.tonal), theme.selected(theme.fill(.tonal))] }
        /// What a box adds, and the theme for what stands in it.
        func drawn(_ fill: DSFillStyle, in theme: DSTheme, _ isHovered: Bool, _ isPressed: Bool) -> (light: Double, theme: DSTheme) {
            let box = theme.settled(DSBox(fill, radius: 0)), rest = theme.inside(box)
            let own = box.fill.background.map { Double($0.resolve(in: EnvironmentValues()).opacity) } ?? 0
            return ((1 - own) * (1 - (isPressed ? rest.pressStrength : isHovered ? rest.hoverStrength : 0)), theme.inside(box, isPressed: isPressed, isHovered: isHovered))
        }
        for outer in fills(glass) {
            for (hovered, pressed) in [(false, false), (true, false), (true, true)] {
                let first = drawn(outer, in: glass, hovered, pressed)
                for inner in fills(first.theme) {
                    for (hovered, pressed) in [(false, false), (true, false), (true, true)] {
                        let second = drawn(inner, in: first.theme, hovered, pressed)
                        #expect(1 - first.light * second.light <= 0.12 + 1e-6)
                    }
                }
            }
        }
    }
}
