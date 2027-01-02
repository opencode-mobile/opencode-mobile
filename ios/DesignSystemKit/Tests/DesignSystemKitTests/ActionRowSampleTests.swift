import SwiftUI
import Testing
@testable import DesignSystemKit

/// The cases in widths that every platform is tested against.
@MainActor
struct ActionRowSampleTests {
    private struct File: Decodable { let defaults: Numbers, cases: [Case] }

    private struct Numbers: Decodable {
        let gap, padX, padStep, padLeast, menuLeast: CGFloat
        /// The least width of the first half of a Split Button whose halves are joined.
        let touch: CGFloat?
        let fit, overflow: String
    }

    private struct Action: Decodable { let word: CGFloat, extra: CGFloat?, halfGap: CGFloat?, menu: CGFloat? }

    private struct Case: Decodable {
        let name: String, room: CGFloat, actions: [Action], lines: [[CGFloat]], menus: [CGFloat]
        let gap, padX, padStep, padLeast, menuLeast: CGFloat?
        let fit, overflow: String?
    }

    @Test func everyCaseHolds() throws {
        let file = try JSONDecoder().decode(File.self, from: DSLibrary.sample("actionRow")), usual = file.defaults
        #expect(file.cases.count >= 34)
        for one in file.cases {
            let sides = DSActionRowSides(padStep: one.padStep ?? usual.padStep, padLeast: one.padLeast ?? usual.padLeast, menuLeast: one.menuLeast ?? usual.menuLeast)
            let padX = one.padX ?? usual.padX, gap = one.gap ?? usual.gap, pad = min(padX, sides.padLeast), whole = DSActionRowPlan.whole
            func main(_ action: Action, _ pad: CGFloat) -> CGFloat {
                max(action.menu != nil && action.halfGap == nil ? usual.touch ?? 0 : 0, whole(action.word) + whole(action.extra ?? 0) + 2 * pad)
            }
            func width(_ action: Action, _ pad: CGFloat, menu: CGFloat) -> CGFloat { main(action, pad) + whole(action.halfGap ?? 0) + min(action.menu ?? 0, menu) }
            let steps = DSActionRowLayout.steps(
                usual: one.actions.map { width($0, padX, menu: .infinity) }, tight: one.actions.map { width($0, pad, menu: .infinity) },
                least: one.actions.map { width($0, pad, menu: sides.menuLeast) }, padX: padX, sides: sides
            )
            let fit = try #require(DSActionRowPlan.Fit(rawValue: one.fit ?? usual.fit)), overflow = try #require(DSActionRowPlan.Overflow(rawValue: one.overflow ?? usual.overflow))
            let plan = DSActionRowPlan(steps: steps, room: one.room, gap: gap, fit: fit, overflow: overflow)
            #expect(plan.lines.map { Array(plan.widths[$0]) } == one.lines, "\(one.name)")
            let menus = zip(one.actions, plan.widths).compactMap { action, offered in
                action.menu.map { DSElasticHalves.menu($0, least: min($0, sides.menuLeast), main: main(action, pad), gap: whole(action.halfGap ?? 0), offered: offered) }
            }
            #expect(menus == one.menus, "\(one.name)")
        }
    }

    // MARK: The settings of a style

    private func height(_ room: CGFloat, _ theme: DSTheme) throws -> Int {
        try picture(DSActionRow { ForEach(["Ablehnen", "Immer", "Erlauben"], id: \.self) { DSButton($0, size: .medium, maxLines: 1) {} } }, width: room, theme: theme).height
    }

    @Test func theRowDoesWhatTheStyleSays() throws {
        let theme = try DSTheme(style: #require(DSLibrary.shared.style("opencode")))
        func set(_ settings: [String: String]) -> DSTheme { theme.overriding("actionRow", settings) }
        /// The least room in which all stand on one line.
        func needed(_ theme: DSTheme) throws -> Int { try #require((100 ... 600).first { try height(CGFloat($0), theme) == 40 }) }
        let usual = try needed(theme)
        #expect(try needed(set(["fit": "wrap"])) == usual + 36, "three buttons that keep 6 more at each side")
        #expect(try needed(set(["gap": "md"])) == usual + 2 * Int(theme.space.md - theme.space.sm))
        #expect(try height(CGFloat(usual - 1), theme) == 40 * 2 + Int(theme.space.sm))
        #expect(try height(CGFloat(usual - 1), set(["overflow": "stack"])) == 40 * 3 + 2 * Int(theme.space.sm))
    }

    @Test func theStepsAreThoseOfTheSpecUnlessTheStyleSaysOtherwise() throws {
        for style in DSLibrary.shared.styles where style.between["actionRow"] == nil {
            #expect(DSActionRowSides(DSTheme(style: style).component("actionRow")) == DSActionRowSides(padStep: 12, padLeast: 10, menuLeast: 36), "\(style.id)")
        }
        let own = try DSTheme(style: openCodeOver(["between": ["actionRow": ["padStep": 14, "padLeast": 9, "menuLeast": 40]]]))
        #expect(DSActionRowSides(own.component("actionRow")) == DSActionRowSides(padStep: 14, padLeast: 9, menuLeast: 40))
    }
}
