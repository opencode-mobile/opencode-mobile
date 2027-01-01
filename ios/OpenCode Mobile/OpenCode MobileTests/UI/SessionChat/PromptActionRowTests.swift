import DesignSystemKit
@testable import OpenCode_Mobile
import SwiftUI
import Testing
import UIKit

/// The permission prompt's row: Deny with its menu, Always and Allow once.
@MainActor
struct PromptActionRowTests {
    private final class Seen {
        var sizes: [CGSize] = Array(repeating: .zero, count: 3)
        var made = 0
    }

    /// Counts how often the buttons are made anew.
    private struct Kept<Content: View>: View {
        let seen: Seen
        @ViewBuilder let content: Content
        @State private var isNew = true

        var body: some View { content.onAppear { if isNew { seen.made += 1; isNew = false } } }
    }

    private struct Row: View {
        let words: [String]
        var loading: Int?
        let seen: Seen

        var body: some View {
            DSActionRow {
                Kept(seen: seen) {
                    OpenCodeSplitButton(
                        title: .verbatim(words[0]), menuAccessibilityLabel: "More", enabled: loading == nil, contrast: .low, isLoading: loading == 0, action: {}, menuAction: {}
                    )
                }
                .onGeometryChange(for: CGSize.self) { $0.size } action: { seen.sizes[0] = $0 }
                button(1, contrast: .low)
                button(2, contrast: .high)
            }
        }

        private func button(_ index: Int, contrast: OpenCodeButtonContrast) -> some View {
            Kept(seen: seen) {
                OpenCodeButton(variant: .compactText(title: .verbatim(words[index])), enabled: loading == nil, contrast: contrast, isLoading: loading == index, action: {})
            }
            .onGeometryChange(for: CGSize.self) { $0.size } action: { seen.sizes[index] = $0 }
        }
    }

    private struct Resized: View {
        let row: Row
        let room: CGFloat
        var body: some View { row.frame(width: room).openCodeTheme() }
    }

    /// The row at each width in turn, in one window: its height and the sizes of the buttons.
    private func measured(_ words: [String], loading: Int? = nil, rooms: [CGFloat]) -> (rows: [(height: CGFloat, sizes: [CGSize])], made: Int) {
        let seen = Seen(), row = Row(words: words, loading: loading, seen: seen)
        let host = UIHostingController(rootView: Resized(row: row, room: rooms[0])), window = UIWindow(frame: CGRect(x: 0, y: 0, width: 1000, height: 400))
        window.rootViewController = host
        window.isHidden = false
        defer { window.isHidden = true }
        let rows = rooms.map { room in
            host.rootView = Resized(row: row, room: room)
            window.layoutIfNeeded()
            return (host.sizeThatFits(in: CGSize(width: 1000, height: 1000)).height, seen.sizes)
        }
        return (rows, seen.made)
    }

    private static let keys = ["component.composer.deny", "component.composer.always", "component.composer.allow_once"]

    private static func words(_ language: String) -> [String]? {
        guard let path = Bundle.main.path(forResource: language, ofType: "lproj"), let bundle = Bundle(path: path) else { return nil }
        let words = keys.map { bundle.localizedString(forKey: $0, value: nil, table: nil) }
        return words == keys ? nil : words
    }

    private static let languages = Bundle.main.localizations.filter { $0 != "Base" && words($0) != nil }.sorted()

    /// 327 and 354 are what the prompt offers on iPhones 375 and 402 wide.
    @Test(arguments: [CGFloat(327), 354]) func englishStaysOnOneLineAtItsUsualSize(room: CGFloat) throws {
        let (rows, _) = try measured(#require(Self.words("en")), rooms: [900, room])
        #expect(rows[1].height == rows[0].height && rows[1].sizes == rows[0].sizes)
    }

    @Test func noLanguageNeedsALineForEachButtonOrCutsAWord() throws {
        #expect(Self.languages.count > 50)
        var wrapped: [Int: [String]] = [:]
        for language in Self.languages {
            let rooms: [CGFloat] = [900, 327, 345, 354, 392], (rows, _) = try measured(#require(Self.words(language)), rooms: rooms), usual = rows[0]
            for (room, row) in zip(rooms, rows).dropFirst() {
                let lines = Int((row.height / usual.height).rounded())
                #expect(lines <= 2, "\(language) at \(room)")
                if lines > 1 { wrapped[Int(room), default: []].append(language) }
                // Side room from 16 to 10, and the menu half from 44 to 36.
                for (index, least) in [(0, usual.sizes[0].width - 20), (1, usual.sizes[1].width - 12), (2, usual.sizes[2].width - 12)] {
                    #expect(row.sizes[index].width >= least - 0.01, "\(language) at \(room)")
                }
            }
        }
        print("PROMPTROW \(Self.languages.count) languages, on two lines:", wrapped.sorted { $0.key < $1.key }.map { "\($0.key): \($0.value.count) \($0.value.joined(separator: " "))" })
    }

    @Test func theSpinnerMovesNothing() throws {
        for language in ["en", "de"] {
            let words = try #require(Self.words(language)), rooms: [CGFloat] = [354, 327]
            let still = measured(words, rooms: rooms).rows
            for index in 0 ..< 3 {
                let sending = measured(words, loading: index, rooms: rooms).rows
                #expect(sending.map(\.sizes) == still.map(\.sizes) && sending.map(\.height) == still.map(\.height), "\(language) \(index)")
            }
        }
    }

    /// An open menu and the focus belong to the views.
    @Test func theButtonsAreTheSameOnesAtEveryWidth() throws {
        let (rows, made) = try measured(#require(Self.words("de")), rooms: [900, 345, 327, 240, 900])
        #expect(Set(rows.map(\.height)).count == 2)
        #expect(made == 3)
    }

    @Test func onlyTheButtonThatSentTheAnswerShowsTheSpinner() {
        let rest = OpenCodeSentAnswer.Step(place: "one", isSending: false), sending = OpenCodeSentAnswer.Step(place: "one", isSending: true)
        var sent = OpenCodeSentAnswer()
        #expect(!sent.shows(.deny, in: sending), "sent from elsewhere")
        sent.send(.deny)
        #expect(!sent.shows(.deny, in: rest))
        sent.move(from: rest, to: sending)
        #expect(sent.shows(.deny, in: sending) && !sent.shows(.once, in: sending))
        sent.move(from: sending, to: rest)
        sent.move(from: rest, to: sending)
        #expect(!sent.shows(.deny, in: sending), "the next one was sent from elsewhere")
        sent.send(.always)
        sent.move(from: sending, to: OpenCodeSentAnswer.Step(place: "two", isSending: true))
        #expect(!sent.shows(.always, in: sending))
    }
}
