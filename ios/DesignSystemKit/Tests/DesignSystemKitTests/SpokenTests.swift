import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// SwiftUI makes the elements only for a screen reader. Every test that reads them calls this, so that none depends on another.
@MainActor func startsScreenReader() {
    let setter = "accessibilitySetValue:forAttribute:"
    NSApplication.shared.perform(Selector(setter), with: true, with: "AXEnhancedUserInterface")
}

/// What a screen reader finds in a view, from the system's own elements.
@MainActor struct SpokenTests {
    private struct Element: Hashable {
        let role: NSAccessibility.Role
        let words: String
        var value = ""
    }

    private func elements(_ view: some View) -> [Element] { reader(view)() }

    /// Reads the elements as they are at each call.
    private func reader(_ view: some View) -> () -> [Element] {
        startsScreenReader()
        let host = NSHostingView(rootView: view.frame(width: 600).drawnStill(in: DSTheme(style: DSLibrary.shared.defaultStyle)))
        let window = NSWindow(contentRect: CGRect(x: 0, y: 0, width: 600, height: 800), styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        host.layoutSubtreeIfNeeded()
        func walk(_ object: Any) -> [Element] {
            guard let item = object as? NSObject else { return [] }
            func ask(_ name: String) -> Any? { item.responds(to: Selector((name))) ? item.perform(Selector((name)))?.takeUnretainedValue() : nil }
            let label = ask("accessibilityLabel") as? String ?? "", value = ask("accessibilityValue") as? String ?? ""
            // A text is its own value.
            let own = (ask("accessibilityRole") as? NSAccessibility.Role).map { Element(role: $0, words: label.isEmpty ? value : label, value: label.isEmpty || label == value ? "" : value) }
            return (own.map { [$0] } ?? []) + (ask("accessibilityChildren") as? [Any] ?? []).flatMap(walk)
        }
        return {
            window.contentView?.layoutSubtreeIfNeeded()
            return walk(host)
        }
    }

    /// Waits until the elements are as they should be, for as long as a layout and a transition can take.
    private func waits(for read: () -> [Element], until isRight: ([Element]) -> Bool) async throws -> Bool {
        for _ in 0 ..< 200 {
            if isRight(read()) { return true }
            try await Task.sleep(for: .milliseconds(20))
        }
        return false
    }

    @Test func aRowIsOneStopOrOneForEveryPart() {
        func read(_ partsAreStops: Bool) -> [String] {
            let row = DSListItem("Harbour", subtitle: "acme", lines: .two, look: .own("opencode.compact"), caption: "2m", longPress: DSLongPress {}, partsAreStops: partsAreStops, action: {})
            return elements(row).map(\.words).filter { !$0.isEmpty }
        }
        #expect(read(false).count == 1)
        #expect(Set(read(true)) == ["Harbour", "2m", "acme"])
    }

    @Test func theTitleOfAnEmptyStateIsAHeadingUnlessTheCallerSaysNo() {
        func isHeading(_ state: DSEmptyState) -> Bool { elements(state).contains { $0.words == "Harbour" && $0.role.rawValue == "AXHeading" } }
        #expect(isHeading(DSEmptyState(title: "Harbour")))
        #expect(!isHeading(DSEmptyState(title: "Harbour", titleIsHeading: false)))
        #expect(elements(DSEmptyState(title: "Harbour", titleIsHeading: false)).contains { $0.words == "Harbour" })
    }

    @Test func aDisabledDateAndTimePickerIsOneElementWithItsValue() {
        let day = DSDay(year: 2025, month: 6, day: 14), last = DSDay(year: 2025, month: 6, day: 19), time = DSTime(hour: 9, minute: 30), locale = Locale(identifier: "en-GB")
        // AppKit leaves out the value of an element without a role, so its words are asked for by themselves.
        func read(_ picker: DSDateAndTimePicker) -> [String] { elements(picker.disabled(true)).map(\.words).filter { !$0.isEmpty } }
        for (kind, value) in [(DSDateAndTimePicker.Kind.date, "14 June 2025"), (.time, "9:30"), (.dateTime, "14 June 2025, 9:30")] {
            let picker = DSDateAndTimePicker(value: .constant(day), time: .constant(time), kind: kind, locale: locale, accessibilityLabel: "Day")
            #expect(read(picker) == ["Day"])
            #expect(picker.spoken(locale) == value)
        }
        let words = DSDateAndTimePickerWords(previousMonth: "Previous", nextMonth: "Next", month: "Month", year: "Year", today: "today", expanded: "open", collapsed: "closed")
        let picker = DSDateAndTimePicker(value: .constant(day), end: .constant(last), locale: locale, accessibilityLabel: "Days", words: words)
        #expect(read(picker) == ["Days"])
        #expect(picker.spoken(locale).contains("14") && picker.spoken(locale).contains("19 June 2025"))
    }

    /// Words that are no control and no heading are plain text, also when several are read as one element.
    @Test func wordsReadAsOneArePlainText() {
        func texts(_ view: some View) -> [String] { elements(view).filter { $0.role == .staticText }.map(\.words) }
        #expect(texts(DSTag("Easy")) == ["Easy"] && texts(DSTag(icon: .pin, accessibilityLabel: "Near")) == ["Near"])
        #expect(texts(DSBadge(kind: .count, count: 3)) == ["3"] && texts(DSBadge(accessibilityLabel: "New")) == ["New"])
        #expect(texts(DSKeyValueRow("Length", value: "4.2 km")) == ["Length"])
        #expect(texts(DSStatTile(value: "42 min", label: "Time")) == ["Time"])
        let steps = [DSStep("Old bridge", state: .done), DSStep("Boathouse", state: .upcoming)]
        #expect(texts(DSStepList(steps) { $0.rawValue }) == ["Old bridge", "Boathouse"])
        #expect(texts(DSStepList(steps, axis: .horizontal) { $0.rawValue }) == ["Old bridge", "Boathouse"])
    }

    @Observable final class Keyboard { var top: CGFloat? }

    private struct FloatingPage: View {
        let keyboard: Keyboard
        let messages: DSSnackbarHostState

        var body: some View {
            DSScreenScaffold { DSText("Page") } floating: {
                VStack(alignment: .trailing) {
                    DSSnackbarHost(messages)
                    DSButton("Plain") {}
                    Button("Own") {}
                }
            }
            .frame(height: 800)
            .environment(\.dsKeyboardTop, keyboard.top)
        }
    }

    @Test func aLongMessageHasAllOfItsHeightInTheSlot() async throws {
        let messages = DSSnackbarHostState(), text = "The path by the river is closed until the water has gone down again, which may take a day or two"
        func height(_ text: String) async throws -> CGFloat {
            let shown = Task { await messages.show(text) }
            defer { shown.cancel() }
            let read = reader(FloatingPage(keyboard: Keyboard(), messages: messages).frame(width: 240))
            #expect(try await waits(for: read) { $0.contains { $0.words == text } && messages.height > 0 })
            // Settled when two readings are the same.
            var last: CGFloat = -1
            _ = try await waits(for: read) { _ in
                defer { last = messages.height }
                return last == messages.height
            }
            return messages.height
        }
        let short = try await height("Saved")
        #expect(try await waits(for: { [] }) { _ in messages.queue.isEmpty })
        #expect(try await height(text) > short + 30)
    }

    @Test func theKeyboardCoversAnyControlThatFloatsButNoMessage() async throws {
        let keyboard = Keyboard(), messages = DSSnackbarHostState()
        let read = reader(FloatingPage(keyboard: keyboard, messages: messages))
        let shown = Task { await messages.show("Saved", actionLabel: "Undo") }
        func buttons(_ found: [Element]) -> Set<String> { Set(found.filter { $0.role == .button }.map(\.words)) }

        #expect(try await waits(for: read) { buttons($0) == ["Plain", "Own", "Undo"] })
        keyboard.top = 400
        #expect(try await waits(for: read) { buttons($0) == ["Undo"] })
        keyboard.top = nil
        #expect(try await waits(for: read) { buttons($0) == ["Plain", "Own", "Undo"] })
        shown.cancel()
        #expect(try await waits(for: read) { buttons($0) == ["Plain", "Own"] })
    }

    @Test func everyValueOfATableIsReadWithItsRowAndItsColumn() {
        let found = elements(DSTable(
            columns: [DSTableColumn("Walk"), DSTableColumn("Distance", align: .number), DSTableColumn("Climb", align: .number)],
            rows: [["Hill path", "5.1 km", "90 m"], ["Lake shore", "5.1 km", "12 m"]], accessibilityLabel: "Walks"
        ))
        #expect(found.contains(Element(role: .group, words: "Walks")))
        #expect(Set(found.filter { $0.role == .staticText }.map(\.words)) == [
            "Walk, Hill path", "Hill path, Distance, 5.1 km", "Hill path, Climb, 90 m",
            "Walk, Lake shore", "Lake shore, Distance, 5.1 km", "Lake shore, Climb, 12 m",
        ])
    }

    @Test func aHeaderThatSortsSaysWhetherItDoes() {
        let found = elements(DSTable(
            columns: [DSTableColumn("Walk"), DSTableColumn("Distance", align: .number, isSortable: true), DSTableColumn("Time", isSortable: true)],
            rows: [["Hill path", "5.1 km", "1 h"]], sort: DSTableSort(column: 1), accessibilityLabel: "Walks",
            ascendingLabel: "Sorted, lowest first", unsortedLabel: "Not sorted"
        ))
        #expect(Set(found.filter { $0.role == .button }) == [
            Element(role: .button, words: "Distance", value: "Sorted, lowest first"), Element(role: .button, words: "Time", value: "Not sorted"),
        ])
    }

    @Test func aCellOfItsOwnIsReadWithItsPlaceAndKeepsItsControls() {
        let row = [
            DSTableCell("Hill path") { HStack { DSIcon(.pin); Text("Hill"); Text("path") } },
            DSTableCell("Open", hasControls: true) { DSButton("Open the map") {} },
        ]
        let found = elements(DSTable(columns: [DSTableColumn("Walk"), DSTableColumn("Map")], rows: [row], accessibilityLabel: "Walks"))
        #expect(Set(found.filter { $0.role == .staticText }.map(\.words)) == ["Walk, Hill path", "Hill path, Map, Open"])
        #expect(found.contains(Element(role: .button, words: "Open the map")))
    }

    @Test func aTableInMarkdownIsReadTheSameAndItsLinksStayApart() {
        let table = DSMarkdownBlock.table(
            header: [[.text("Walk")], [.strong([.text("Map")])]],
            rows: [[[.emphasis([.text("Hill path")])], [.text("See "), .link(destination: "https://example.com", [.text("the map")])]]]
        )
        let words = DSMarkdownWords(list: { "\($0)" }, quote: "Quote", table: "Table", copy: "Copy", copied: "Copied")
        let found = elements(DSRenderedMarkdown(DSMarkdownDocument([table]), imageLabel: "Picture", words: words) { _ in })
        #expect(Set(found.filter { $0.role == .staticText }.map(\.words)) == ["Walk, Hill path", "Hill path, Map, See the map"])
        #expect(found.contains(Element(role: .link, words: "the map")))
    }
}

struct KeyboardRoomTests {
    private func room(bar: CGFloat = 60, strip: CGFloat = 0, covered: CGFloat, isBarRaised: Bool = false, fade: CGFloat = 0) -> CGFloat {
        DSBottomParts.room(bar: bar + (isBarRaised ? covered : 0), strip: strip, gap: strip > 0 ? 8 : 0, covered: covered, isBarRaised: isBarRaised, fade: fade)
    }

    /// The end of the page comes clear of the fade behind a floating bar. A strip in the fade is taller than it.
    @Test func aFadeKeepsItsRoomWhileTheBarIsThere() {
        #expect(room(covered: 0, fade: 32) == 92)
        #expect(room(strip: 50, covered: 0, fade: 32) == 118)
        #expect(room(covered: 20, fade: 32) == 92)
        #expect(room(covered: 300, fade: 32) == 300)
    }

    @Test func thePageEndsAtTheKeyboardWhenItCoversTheBars() {
        #expect(room(covered: 0) == 60)
        #expect(room(strip: 50, covered: 0) == 118)
        #expect(room(covered: 300) == 300)
        #expect(room(strip: 50, covered: 300) == 300)
    }

    @Test func aBarThatStandsOnTheKeyboardIsTheEndOfThePage() {
        #expect(room(covered: 300, isBarRaised: true) == 360)
        #expect(room(strip: 50, covered: 300, isBarRaised: true) == 360)
    }

    /// The row of shortcuts a hardware keyboard brings is lower than the bars.
    @Test func whatALowKeyboardLeavesInSightKeepsItsRoom() {
        #expect(room(covered: 20) == 60)
        #expect(room(covered: 40) == 40)
        #expect(room(strip: 50, covered: 40) == 118)
        #expect(room(strip: 50, covered: 100) == 100)
    }
}
