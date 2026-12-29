import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A Chat Thread that changes while it shows: what a screen reader is told, and what keeps the keyboard's focus.
@MainActor struct ChatLiveTests {
    /// A thread in a window. It hears each announcement as it goes to the system.
    @MainActor private final class Live {
        private(set) var heard: [AttributedString] = []
        private let window = NSWindow(contentRect: CGRect(x: -4000, y: -4000, width: 320, height: 400), styleMask: .borderless, backing: .buffered, defer: false)
        private let host = NSHostingView(rootView: AnyView(EmptyView()))
        private let start: DSChatThreadStart
        /// One in the window that is no part of the thread. It has heard of a change after the thread has.
        private var rounds = 0
        private var seen = 0

        init(_ start: DSChatThreadStart) {
            self.start = start
            window.isReleasedWhenClosed = false
            window.contentView = host
        }

        /// Shows `items` and gives the words that were announced for them.
        func show(_ items: [DSChatThreadItem], isLoading: Bool = false) async throws -> [String] {
            let before = heard.count
            rounds += 1
            host.rootView = AnyView(VStack {
                DSChatThread(items, start: start, isLoadingEarlier: isLoading, accessibilityLabel: "Messages")
                    .environment(\.dsSpeaker, DSSpeaker { [weak self] in self?.heard.append($0) })
                Color.clear.frame(height: 1).onChange(of: rounds, initial: true) { [weak self] _, new in self?.seen = new }
            }.environment(\.dsTheme, DSTheme(style: DSLibrary.shared.defaultStyle)))
            for _ in 0 ..< 500 where seen < rounds {
                host.layoutSubtreeIfNeeded()
                await Task.yield()
            }
            try #require(seen == rounds, "the window did not update")
            // Whatever an update sets off in the views has come with the next one.
            for _ in 0 ..< 20 {
                host.layoutSubtreeIfNeeded()
                await Task.yield()
            }
            return heard[before...].map { String($0.characters) }
        }

        /// The one to type in. Words that can be selected are one as well.
        var field: NSTextField? {
            func find(_ view: NSView) -> NSTextField? { (view as? NSTextField).flatMap { $0.isEditable ? $0 : nil } ?? view.subviews.lazy.compactMap(find).first }
            return find(host)
        }

        func state(_ field: NSTextField) -> String { "in window \(field.window === window), editor \(field.currentEditor() != nil), first \(String(describing: window.firstResponder))" }
        func focus(_ field: NSTextField) -> Bool { window.makeFirstResponder(field) }
        /// Typing goes to an editor that the window lends to the field.
        func hasFocus(_ field: NSTextField) -> Bool { field.window === window && field.currentEditor() != nil && window.firstResponder === field.currentEditor() }
    }

    private func whole(_ id: String, _ kind: DSChatMessageKind = .received) -> DSChatThreadItem { .message(id, DSChatMessage(kind, text: "Words of \(id)")) }
    private func working(_ id: String) -> DSChatThreadItem { .message(id, DSChatMessage(.reply, state: .working, status: "Working on \(id)")) }
    private let today = DSChatThreadItem.date("day", "Today")

    @Test(arguments: DSChatThreadStart.allCases) func theFirstMessageOfAnEmptyThreadIsAnnounced(start: DSChatThreadStart) async throws {
        let live = Live(start)
        #expect(try await live.show([]) == [])
        #expect(try await live.show([today, whole("a")]) == ["Words of a"])
        #expect(try await live.show([today, whole("a")]) == [], "once")
    }

    @Test(arguments: DSChatThreadStart.allCases) func allOfAnUpdateAreAnnouncedInOrder(start: DSChatThreadStart) async throws {
        let live = Live(start)
        #expect(try await live.show([whole("a")]) == [], "what is there when it opens is not new")
        // One announcement: the system may drop the first of two that come together.
        #expect(try await live.show([whole("a"), whole("b"), whole("mine", .sent), whole("c", .reply)]) == ["Words of b\nWords of c"])
        #expect(live.heard.allSatisfy { $0.accessibilitySpeechAnnouncementPriority == .low })
    }

    @Test(arguments: DSChatThreadStart.allCases) func aWholeOneBeforeAWorkingOneIsAnnounced(start: DSChatThreadStart) async throws {
        let live = Live(start)
        _ = try await live.show([whole("a")])
        #expect(try await live.show([whole("a"), whole("b"), working("c")]) == ["Words of b\nWorking on c"])
        // It comes in before the one that is still working.
        #expect(try await live.show([whole("a"), whole("b"), whole("d"), working("c")]) == ["Words of d"])
        #expect(try await live.show([whole("a"), whole("b"), whole("d"), whole("c", .reply)]) == ["Words of c"])
    }

    @Test(arguments: DSChatThreadStart.allCases) func eachOfTwoAnswersSaysWhenItIsWhole(start: DSChatThreadStart) async throws {
        let live = Live(start)
        #expect(try await live.show([whole("a"), working("b"), working("c")]) == ["Working on b\nWorking on c"], "also when it opens")
        #expect(try await live.show([whole("a"), working("b"), whole("c", .reply)]) == ["Words of c"])
        #expect(try await live.show([whole("a"), working("b"), whole("c", .reply), whole("d")]) == ["Words of d"])
        #expect(try await live.show([whole("a"), whole("b", .reply), whole("c", .reply), whole("d")]) == ["Words of b"])
    }

    @Test(arguments: DSChatThreadStart.allCases) func earlierMessagesAreNoNews(start: DSChatThreadStart) async throws {
        let live = Live(start)
        #expect(try await live.show([], isLoading: true) == [])
        #expect(try await live.show([today, whole("c")]) == [], "the conversation that was being loaded")
        #expect(try await live.show([today, whole("a"), whole("b"), whole("c")]) == [], "under the date of their day")
        #expect(try await live.show([today, whole("0"), whole("a"), whole("b"), whole("c"), whole("d")]) == ["Words of d"], "and a new one with them")
        // A list that is emptied and filled again.
        #expect(try await live.show([]) == [])
        #expect(try await live.show([today, whole("c"), whole("d"), whole("e")]) == ["Words of e"])
    }

    @Test func aMessageByItselfStillSaysWhenItIsWhole() async throws {
        let live = Live(.top)
        func alone(_ message: DSChatMessage) -> [DSChatThreadItem] { [.content("alone") { message }] }
        #expect(try await live.show(alone(DSChatMessage(.reply, state: .working, status: "Reading"))) == ["Reading"])
        #expect(try await live.show(alone(DSChatMessage(.reply, text: "Done"))) == ["Done"])
    }

    /// One after the other: SwiftUI has one focused field in the whole app, so two windows would take it from each other.
    @Test(.serialized, arguments: DSChatThreadStart.allCases) func aFieldInAMessageKeepsFocusWhenEarlierOnesCome(start: DSChatThreadStart) async throws {
        let live = Live(start)
        let asks = DSChatThreadItem.message("asks", DSChatMessage(.reply, text: "Which pier?") { TextField("Pier", text: .constant("West")) })
        _ = try await live.show([whole("b"), asks])
        let field = try #require(live.field)
        #expect(live.focus(field) && live.hasFocus(field))
        _ = try await live.show([today, whole("0"), whole("a"), whole("b"), asks, whole("c")])
        #expect(live.field === field, "the same view")
        #expect(live.hasFocus(field), "\(live.state(field))")
    }
}
