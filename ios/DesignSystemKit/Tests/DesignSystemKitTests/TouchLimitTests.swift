import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// Where a control takes a touch, and what a screen reader frames, when the host says so.
@MainActor struct TouchLimitTests {
    private var openCode: DSTheme { get throws { DSTheme(style: try #require(DSLibrary.shared.style("opencode"))) } }

    /// The heights of the areas in `view` that take a touch.
    private func heights(_ view: some View) throws -> [CGFloat] {
        nonisolated(unsafe) let heard = HeardAreas()
        let hook = DSFocusHook(id: "test") { control, _, _ in AnyView(AreaProbe(control: control, heard: heard)) }
        _ = try picture(view.environment(\.dsFocusHook, hook).padding(40), theme: openCode)
        return heard.areas.values.map(\.height)
    }

    @Test func aHostLimitsWhereATouchCounts() throws {
        let segments = DSSegmentedControl([DSInputOption(0, label: "One"), DSInputOption(1, label: "Two")], selection: .constant(0), accessibilityLabel: "")
        let wide = try heights(segments), limited = try heights(segments.dsTouchLimit(.zero))
        #expect(wide.count == 2 && wide.allSatisfy { $0 == 44 } && limited.count == 2 && limited.allSatisfy { $0 < 36 }, "\(wide) \(limited)")
    }

    /// What a screen reader is told of the elements called `words`: where each is, and whether it can be used.
    private func told(_ words: String, of view: some View) throws -> [(width: CGFloat, isEnabled: Bool)] {
        startsScreenReader()
        let host = NSHostingView(rootView: view.padding(40).drawnStill(in: try openCode))
        host.frame = CGRect(x: 0, y: 0, width: 400, height: 160)
        let window = NSWindow(contentRect: host.frame, styleMask: .borderless, backing: .buffered, defer: false)
        window.contentView = host
        host.layoutSubtreeIfNeeded()
        func walk(_ element: Any) -> [(width: CGFloat, isEnabled: Bool)] {
            guard let element = element as? NSObject else { return [] }
            func ask(_ name: String) -> Any? { element.responds(to: Selector((name))) ? element.value(forKey: name) : nil }
            let isIt = ask("accessibilityLabel") as? String == words || ask("accessibilityValue") as? String == words
            let own = isIt ? (ask("accessibilityFrame") as? NSValue).map { [($0.rectValue.width, (ask("isAccessibilityEnabled") as? Bool) ?? true)] } ?? [] : []
            return own + (ask("accessibilityChildren") as? [Any] ?? []).flatMap(walk)
        }
        let found = walk(host)
        #expect(!found.isEmpty)
        return found
    }

    @Test func aTagIsFramedByItselfOrByItsWords() throws {
        func width(_ isReadAsText: Bool) throws -> CGFloat { try #require(told("Harbour", of: DSTag("Harbour", isReadAsText: isReadAsText)).last).width }
        #expect(try width(false) > width(true) + 10)
    }

    @Test func aButtonIsFramedByItselfOrByItsWords() throws {
        func width(_ framesWords: Bool) throws -> CGFloat {
            try #require(told("Harbour", of: DSButton("Harbour", emphasis: .tertiary, width: .fill, framesWords: framesWords) {}).last).width
        }
        #expect(try width(false) == 320)
        #expect(try width(true) < 100)
    }

    @Test func aKeyWithoutAValueIsFramedByItselfOrByItsRow() throws {
        func width(_ framesWords: Bool) throws -> CGFloat { try #require(told("Harbour", of: DSKeyValueRow("Harbour", value: "", framesWords: framesWords)).last).width }
        #expect(try width(false) == 320)
        #expect(try width(true) < 100)
    }

    @Test func theWordsOfADisabledRowAreDimmedUnlessTheCallerSaysNo() throws {
        func isEnabled(_ staysEnabled: Bool) throws -> Bool {
            let row = DSListItem("Harbour", trailing: .control, look: .own("opencode.row"), controlIsSeparate: true, wordsStayEnabled: staysEnabled, trailingContent: { Toggle("Quay", isOn: .constant(false)) })
            return try #require(told("Harbour", of: row.disabled(true)).last).isEnabled
        }
        #expect(try !isEnabled(false))
        #expect(try isEnabled(true))
    }
}

private final class HeardAreas { var areas: [UUID: CGRect] = [:] }

/// Stands where a host wraps a control, and tells where that takes a touch.
private struct AreaProbe: View {
    let control: AnyView
    let heard: HeardAreas
    @State private var id = UUID()
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsTouchReach) private var reach
    @Environment(\.dsTouchLimit) private var limit

    var body: some View {
        control.background {
            GeometryReader { place in
                let _ = (heard.areas[id] = DSTouchTarget(minimum: theme.size.touch, reach: reach.within(limit)).path(in: CGRect(origin: .zero, size: place.size)).boundingRect)
                Color.clear
            }
        }
    }
}
