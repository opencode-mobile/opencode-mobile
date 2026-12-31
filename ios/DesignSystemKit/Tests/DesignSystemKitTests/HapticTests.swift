import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Which feedback a control asks the system for, and when. A test hears that it is asked for, and cannot feel it.
@MainActor struct HapticTests {
    /// A control in a window, used as a screen reader does.
    @MainActor private final class Live<Value: Equatable> {
        private(set) var heard: [DSHaptic] = []
        private(set) var value: Value
        private let window = NSWindow(contentRect: CGRect(x: -4000, y: -4000, width: 340, height: 400), styleMask: .borderless, backing: .buffered, defer: false)
        private let host = NSHostingView(rootView: AnyView(EmptyView()))
        private let content: (Binding<Value>) -> AnyView
        /// One that says nothing about haptics, so everything ticks.
        private let theme: DSTheme

        init(_ value: Value, style: DSStyle? = nil, @ViewBuilder _ content: @escaping (Binding<Value>) -> some View) async {
            self.value = value
            theme = DSTheme(style: style ?? DSLibrary.shared.style("hex") ?? DSLibrary.shared.defaultStyle)
            self.content = { AnyView(content($0)) }
            window.isReleasedWhenClosed = false
            window.contentView = host
            await update()
        }

        /// The app sets it.
        func set(_ new: Value) async {
            value = new
            await update()
        }

        private func update() async {
            show()
            await rest()
        }

        private func show() {
            host.rootView = AnyView(content(Binding { self.value } set: { self.value = $0; self.show() }).environment(\.dsTheme, theme).environment(\.dsHapticHeard) { [weak self] in self?.heard.append($0) })
        }

        /// Until what a change sets off has come.
        private func rest() async {
            for _ in 0 ..< 40 {
                host.layoutSubtreeIfNeeded()
                await Task.yield()
            }
        }

        private func all(_ element: NSObject) -> [NSObject] {
            [element] + (element.value(forKey: "accessibilityChildren") as? [NSObject] ?? []).flatMap(all)
        }

        /// The one with this label that does `action`.
        private func act(_ label: String, _ action: String, works: Bool = true) async throws {
            startsScreenReader()
            await rest()
            let found = all(host).filter { $0.value(forKey: "accessibilityLabel") as? String == label }
            #expect(!found.isEmpty)
            #expect(found.contains { $0.perform(NSSelectorFromString(action)) != nil } == works, "\(label)")
            await rest()
        }

        func press(_ label: String, works: Bool = true) async throws { try await act(label, "accessibilityPerformPress", works: works) }
        func adjust(_ label: String, up: Bool) async throws { try await act(label, up ? "accessibilityPerformIncrement" : "accessibilityPerformDecrement") }
    }

    private let options = [DSInputOption("Pier"), DSInputOption("Harbour")]

    /// OpenCode on iOS: its switch ticks and nothing else does.
    @Test func aStyleSaysWhatTicks() async throws {
        let style = try #require(DSLibrary.shared.style("opencode"))
        #expect(style.state.haptics == ["switch"])
        let toggle = await Live(false, style: style) { DSSwitch(isOn: $0, accessibilityLabel: "Ferries") }
        try await toggle.press("Ferries")
        #expect(toggle.value && toggle.heard == [.changed])
        let box = await Live(false, style: style) { DSCheckbox("Ferries", isChecked: $0) }
        try await box.press("Ferries")
        #expect(box.value && box.heard.isEmpty)
    }

    @Test func turningSomethingOnOrOffIsFelt() async throws {
        let toggle = await Live(false) { DSSwitch(isOn: $0, accessibilityLabel: "Ferries") }
        try await toggle.press("Ferries")
        #expect(toggle.value && toggle.heard == [.changed])
        await toggle.set(false)
        #expect(toggle.heard == [.changed], "the app turned it off")

        let box = await Live(false) { DSCheckbox("Ferries", isChecked: $0) }
        try await box.press("Ferries")
        #expect(box.value && box.heard == [.changed])
        await box.set(false)
        #expect(box.heard == [.changed])
    }

    @Test func choosingOneOfASetIsFeltAndChoosingItAgainIsNot() async throws {
        let options = options
        let radio = await Live(String?.some("Pier")) { DSRadioGroup(options, selection: $0, accessibilityLabel: "Stop") }
        let segments = await Live(String?.some("Pier")) { value in DSSegmentedControl(options, selection: Binding { value.wrappedValue! } set: { value.wrappedValue = $0 }, accessibilityLabel: "Stop") }
        let chips = await Live(String?.some("Pier")) { DSChips(options, selection: $0, layout: .wrap, accessibilityLabel: "Stop") }
        for (name, live) in [("radio", radio), ("segments", segments), ("chips", chips)] {
            try await live.press("Pier")
            #expect(live.heard.isEmpty, "\(name): it was chosen already")
            try await live.press("Harbour")
            #expect(live.value == "Harbour" && live.heard == [.changed], "\(name)")
            await live.set("Pier")
            #expect(live.heard == [.changed], "\(name): the app chose")
        }
    }

    @Test func chipsOfSeveralAreFeltBothWaysAndActionsNever() async throws {
        let options = options
        let several = await Live(Set<String>()) { DSChips(options, selection: $0, layout: .wrap, accessibilityLabel: "Stops") }
        try await several.press("Pier")
        try await several.press("Pier")
        #expect(several.value.isEmpty && several.heard == [.changed, .changed])
        let actions = await Live(0) { count in DSChips(options, layout: .wrap, accessibilityLabel: "Stops") { _ in count.wrappedValue += 1 } }
        try await actions.press("Pier")
        #expect(actions.value == 1 && actions.heard.isEmpty)
    }

    @Test func aCardIsFeltWhenItsTapChoosesIt() async throws {
        let card = await Live(false) { isOn in DSSelectableCard("Pier", isSelected: isOn.wrappedValue) { isOn.wrappedValue = true } }
        try await card.press("Pier")
        #expect(card.value && card.heard == [.changed])
        try await card.press("Pier")
        #expect(card.heard == [.changed], "it was chosen already")
        let other = await Live(false) { isOn in DSSelectableCard("Pier", isSelected: isOn.wrappedValue) {} }
        await other.set(true)
        #expect(other.heard.isEmpty, "the app chose")
    }

    @Test func aStepIsFeltAndTheEndIsNot() async throws {
        let stepper = await Live(1) { DSStepper(value: $0, in: 0 ... 2, accessibilityLabel: "Seats") }
        try await stepper.adjust("Seats", up: true)
        try await stepper.adjust("Seats", up: true)
        #expect(stepper.value == 2 && stepper.heard == [.changed])
        await stepper.set(0)
        #expect(stepper.heard == [.changed])

        let steps = await Live(0.5) { DSSlider(value: $0, kind: .stepped, steps: 5, accessibilityLabel: "Speed") }
        try await steps.adjust("Speed", up: true)
        #expect(steps.value == 0.75 && steps.heard == [.changed])
        let smooth = await Live(0.5) { DSSlider(value: $0, accessibilityLabel: "Speed") }
        try await smooth.adjust("Speed", up: true)
        #expect(smooth.value > 0.5 && smooth.heard.isEmpty)
    }

    @Test func aWheelIsFeltWhenAPersonTurnsIt() async throws {
        let wheel = await Live(Int?.some(2)) { DSPicker(options: (1 ... 5).map { DSPickerOption($0, label: "\($0)") }, selection: $0, kind: .wheel, accessibilityLabel: "Boats") }
        #expect(wheel.heard.isEmpty, "it was put in place")
        try await wheel.adjust("Boats", up: true)
        #expect(wheel.value == 3 && wheel.heard == [.changed])
        await wheel.set(5)
        #expect(wheel.heard == [.changed], "the app turned it")
    }

    @Test func whatIsDisabledGivesNone() async throws {
        let live = await Live(false) { DSCheckbox("Ferries", isChecked: $0).disabled(true) }
        try await live.press("Ferries", works: false)
        #expect(!live.value && live.heard.isEmpty)
    }

    /// Porcelain dark is a theme whose single date the library draws.
    @Test func aDayOfTheLibrarysMonthIsChosenAndFelt() async throws {
        func june(_ day: Int) -> DSDay { DSDay(year: 2025, month: 6, day: day) }
        let locale = Locale(identifier: "en-GB"), style = try openCodeWithItsLines(ticks: true), theme = DSTheme(style: style, themeID: "porcelain", dark: true)
        func name(_ day: DSDay) -> String { day.formatted(locale) { $0.weekday(.wide).day().month(.wide).year() } }
        let live = await Live(june(14)) { DSDateAndTimePicker(value: $0, locale: locale, accessibilityLabel: "Day").environment(\.dsTheme, theme) }
        try await live.press(name(june(19)))
        #expect(live.value == june(19) && live.heard == [.changed])
        try await live.press(name(june(16)))
        #expect(live.value == june(16) && live.heard == [.changed, .changed], "a day before it is as good")
        try await live.press(name(june(16)))
        #expect(live.heard.count == 2, "it was chosen already")
        // Without words of the app a month button has the name of its month.
        try await live.press("July 2025")
        try await live.press(name(DSDay(year: 2025, month: 7, day: 1)))
        #expect(live.value == DSDay(year: 2025, month: 7, day: 1))
        await live.set(DSDay(year: 2026, month: 2, day: 3))
        #expect(live.heard.count == 3, "the app chose")
        try await live.press(name(DSDay(year: 2026, month: 2, day: 4)))
        #expect(live.value.day == 4, "its month is shown")
    }

    @Test func aWrongCodeIsFeltAndAFullOneIsNot() async {
        let code = await Live("12345") { DSCodeInput(value: $0, isError: $0.wrappedValue == "000000", accessibilityLabel: "Code") }
        await code.set("123456")
        #expect(code.heard.isEmpty)
        await code.set("000000")
        #expect(code.heard == [.rejected])
        let wrong = await Live("000000") { DSCodeInput(value: $0, isError: true, accessibilityLabel: "Code") }
        #expect(wrong.heard.isEmpty, "it was wrong when it came")
    }

    @Test func aButtonARowAndATabGiveNone() async throws {
        let live = await Live(0) { count in
            VStack {
                DSButton("Go") { count.wrappedValue += 1 }
                DSListItem("Harbour", action: { count.wrappedValue += 1 })
                DSTabs([DSTabsItem(id: 0, label: "Walks"), DSTabsItem(id: 9, label: "Boats")], selection: count, width: .fill)
            }
        }
        try await live.press("Go")
        try await live.press("Harbour")
        try await live.press("Boats")
        #expect(live.value == 9 && live.heard.isEmpty)
    }

    /// The system's own kinds, as the table in the spec has them.
    @Test func eachIsTheSystemsOwnFeedback() {
        var state = DSLibrary.shared.defaultStyle.state
        #expect(DSHaptic.allCases.map { $0.feedback(state) } == [.selection, .impact(weight: .medium), .impact, .impact(weight: .light), .error])
        state.holdHaptic = .soft
        #expect(DSHaptic.held.feedback(state) == .impact(flexibility: .soft, intensity: 0.9))
    }
}
