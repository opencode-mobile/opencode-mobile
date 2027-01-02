import DesignSystemKit
@testable import OpenCode_Mobile
import SwiftUI
import Testing
import UIKit

/// The permission prompt's row: Deny with its menu, Always and Allow once.
/// One after another, and off the main thread after every row: tests that wait for something share that thread.
@Suite(.serialized)
@MainActor
struct PromptActionRowTests {
    private final class Seen {
        var sizes: [CGSize] = Array(repeating: .zero, count: 3)
        var tops: [CGFloat] = [0, 0, 0]
        var made = 0
    }

    /// Counts how often the buttons are made anew.
    private struct Kept<Content: View>: View {
        let seen: Seen
        @ViewBuilder let content: Content
        @State private var isNew = true

        var body: some View { content.onAppear { if isNew { seen.made += 1; isNew = false } } }
    }

    /// Writes down how wide a button is placed. `onGeometryChange` leaves out changes when there are many in one frame.
    private struct Watched: Layout {
        let index: Int
        nonisolated(unsafe) let seen: Seen

        func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { subviews[0].sizeThatFits(proposal) }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
            MainActor.assumeIsolated { (seen.sizes[index], seen.tops[index]) = (bounds.size, bounds.minY) }
            subviews[0].place(at: bounds.origin, proposal: proposal)
        }
    }

    private struct Row: View {
        let words: [String]
        var loading: Int?
        let seen: Seen

        var body: some View {
            DSActionRow {
                Watched(index: 0, seen: seen) {
                    Kept(seen: seen) {
                        OpenCodeSplitButton(
                            title: .verbatim(words[0]), menuAccessibilityLabel: "More", enabled: loading == nil, contrast: .low, isLoading: loading == 0, action: {}, menuAction: {}
                        )
                    }
                }
                button(1, contrast: .low)
                button(2, contrast: .high)
            }
        }

        private func button(_ index: Int, contrast: OpenCodeButtonContrast) -> some View {
            Watched(index: index, seen: seen) {
                Kept(seen: seen) {
                    OpenCodeButton(variant: .compactText(title: .verbatim(words[index])), enabled: loading == nil, contrast: contrast, isLoading: loading == index, action: {})
                }
            }
        }
    }

    private struct Resized: View {
        let row: Row
        let room: CGFloat
        var body: some View { row.frame(width: room).openCodeTheme() }
    }

    /// The window alone does not lay out a view whose content is new: the buttons would keep their old widths.
    private func layOut(_ host: UIViewController) {
        host.view.setNeedsLayout()
        host.view.layoutIfNeeded()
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
            layOut(host)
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

    // MARK: Widths that are no whole points

    /// The widths by the rule in the spec, from those on a line with room to spare. Nil where one line is not enough.
    private func expected(_ usual: [CGFloat], _ room: CGFloat) -> [CGFloat]? {
        let word = usual[0] - 44 - 32
        for (pad, menu) in [(16, 44), (12, 44), (10, 44), (10, 36)] as [(CGFloat, CGFloat)] {
            let sizes = [max(44, word + 2 * pad) + menu, usual[1] - 2 * (16 - pad), usual[2] - 2 * (16 - pad)]
            if sizes.reduce(16, +) <= room { return sizes }
        }
        return nil
    }

    /// The row at the top left corner of a window on the screen of `scale`.
    private struct Cornered: View {
        let row: Row
        let room: CGFloat
        var body: some View { row.frame(width: room).frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .topLeading).ignoresSafeArea().openCodeTheme() }
    }

    /// Calls `check` for every language with a way to lay the row out at a width, which says how wide the buttons are and whether they share a line.
    /// What it returns is handed to `after`, which has time away from the main thread.
    private func inEveryLanguage<Found>(
        scale: CGFloat, _ check: (String, UIView, (CGFloat) async -> (sizes: [CGFloat], isOneLine: Bool)) async throws -> Found,
        after: (String, Found) async -> Void = { _, _ in }
    ) async throws {
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        for language in Self.languages {
            try await after(language, inOneLanguage(language, scene: scene, scale: scale, check))
            // Lets go of the views: those of all languages together are more than SwiftUI can hold.
            try await Task.sleep(for: .milliseconds(1))
        }
    }

    private func inOneLanguage<Found>(
        _ language: String, scene: UIWindowScene, scale: CGFloat,
        _ check: (String, UIView, (CGFloat) async -> (sizes: [CGFloat], isOneLine: Bool)) async throws -> Found
    ) async throws -> Found {
        let seen = Seen(), row = try Row(words: #require(Self.words(language)), seen: seen)
        let host = UIHostingController(rootView: Cornered(row: row, room: 900)), window = UIWindow(windowScene: scene)
        window.frame = CGRect(x: 0, y: 0, width: 1000, height: 140)
        host.traitOverrides.displayScale = scale
        window.rootViewController = host
        window.isHidden = false
        defer { window.isHidden = true; window.rootViewController = nil }
        return try await check(language, host.view) { room in
            await Task.yield()
            host.rootView = Cornered(row: row, room: room)
            layOut(host)
            return (seen.sizes.map(\.width), Set(seen.tops).count == 1)
        }
    }

    /// All pixels in between take half a minute on the main thread, in which tests that wait for something run out of time.
    private static let isWhole = ProcessInfo.processInfo.environment["EVERY_PIXEL"] != nil

    /// Every language from 320, or from where the row starts to tighten, down to the break: the pixels round each step, and a hair under each.
    /// With `TEST_RUNNER_EVERY_PIXEL=1` it is every pixel.
    @Test(arguments: [CGFloat(2), 3]) func everyPixelHasItsStepInEveryLanguage(scale: CGFloat) async throws {
        var count = 0, wrong: [String: [String]] = [:]
        try await inEveryLanguage(scale: scale) { language, _, drawn in
            let usual = await drawn(900).sizes
            #expect(usual.allSatisfy { $0 == $0.rounded() && $0 > 32 }, "\(language)")
            var step = max(320, usual.reduce(18, +)) * scale
            while true {
                let whole = step / scale, rule = expected(usual, (whole + 0.05).rounded(.down))
                guard Self.isWhole || expected(usual, (whole + 1.05).rounded(.down)) != rule || expected(usual, (whole - 0.95).rounded(.down)) != rule else {
                    step -= 1
                    continue
                }
                for hair in [0, 0.1] as [CGFloat] {
                    let (sizes, isOneLine) = await drawn(whole - hair), place = "\(language) at \(whole) less \(hair): \(sizes)"
                    count += 1
                    if let rule {
                        if !isOneLine || zip(sizes, rule).contains(where: { abs($0 - $1) > 0.001 }) { wrong["another step, less \(hair)", default: []].append(place + ", not \(rule)") }
                    } else if isOneLine { wrong["no break", default: []].append(place) }
                }
                if rule == nil { break }
                step -= 1
            }
        }
        print("PROMPTWIDTHS \(count) in \(Self.languages.count) languages at \(scale)x")
        for (fault, places) in wrong { Issue.record("\(fault): \(places.count), such as \(places.prefix(3))") }
    }

    /// The first line of a row as it is drawn.
    private struct Picture: Sendable {
        let room: CGFloat
        let bytes: [UInt8]
        let width, height: Int
        /// Where the words are, in pixels: without the arrow half, and inside the line round each button.
        let words: [Range<Int>]
    }

    private func picture(_ view: UIView, _ sizes: [CGFloat], word: CGFloat, room: CGFloat, scale: CGFloat) throws -> Picture {
        let width = Int((room * scale).rounded(.up)), height = Int(40 * scale)
        var bytes = [UInt8](repeating: 0, count: width * height * 4)
        try bytes.withUnsafeMutableBytes { bytes in
            let context = try #require(CGContext(
                data: bytes.baseAddress, width: width, height: height, bitsPerComponent: 8, bytesPerRow: width * 4,
                space: CGColorSpace(name: CGColorSpace.sRGB)!, bitmapInfo: CGImageAlphaInfo.premultipliedLast.rawValue
            ))
            context.translateBy(x: 0, y: CGFloat(height))
            context.scaleBy(x: scale, y: -scale)
            view.layer.render(in: context)
        }
        let last = room - sizes[2], middle = last - 8 - sizes[1], menu = min(44, sizes[0] - max(44, word + 20))
        let words = [(0, sizes[0] - menu), (middle, sizes[1]), (last, sizes[2])].map { start, length in
            Int(((start + 4) * scale).rounded()) ..< Int(((start + length - 4) * scale).rounded())
        }
        return Picture(room: room, bytes: bytes, width: width, height: height, words: words)
    }

    /// How far the letters of each button reach and how much ink they have, in pixels. It takes its time, and so not that of the main thread.
    @concurrent private nonisolated static func ink(_ pictures: [Picture], scale: CGFloat) async -> [[(reach: Int, ink: Int)]] {
        pictures.map { picture in
            picture.words.map { place in
                func red(_ x: Int, _ y: Int) -> Int { Int(picture.bytes[(y * picture.width + x) * 4]) }
                let ground = red(place.lowerBound, picture.height / 2), edge = Int(5 * scale)
                var reach: (Int, Int)?, ink = 0
                for x in place {
                    var dark = 0
                    for y in edge ..< picture.height - edge { dark += abs(red(x, y) - ground) }
                    if dark > 120 { reach = (reach?.0 ?? x, x) }
                    ink += dark
                }
                return (reach.map { $0.1 - $0.0 + 1 } ?? 0, ink)
            }
        }
    }

    /// A hair under the last width of every step, where a word has no more room than it needs.
    @Test(arguments: [CGFloat(2), 3]) func noLetterIsLostAtTheEdgeOfAStep(scale: CGFloat) async throws {
        var count = 0, wrong: [String] = []
        try await inEveryLanguage(scale: scale) { _, view, drawn in
            let usual = await drawn(900).sizes, word = usual[0] - 76, widest = usual.reduce(16, +)
            var edges: [CGFloat] = [], last = expected(usual, widest)
            for room in stride(from: widest, to: 0, by: -1) {
                let next = expected(usual, room - 1)
                if next != last { edges.append(room) }
                guard next != nil else { break }
                last = next
            }
            // The first one has room to spare, and the others are compared with it.
            var pictures: [Picture] = []
            for room in [widest + 20] + edges.flatMap({ Self.isWhole ? [$0, $0 - 0.1] : [$0 - 0.1] }) {
                let sizes = await drawn(room).sizes
                try pictures.append(picture(view, sizes, word: word, room: room, scale: scale))
            }
            return pictures
        } after: { language, pictures in
            let found = await Self.ink(pictures, scale: scale), whole = found[0]
            #expect(whole.allSatisfy { $0.reach > Int(8 * scale) && $0.ink > 2000 }, "\(language): \(whole)")
            for (picture, words) in zip(pictures, found).dropFirst() {
                count += 1
                for (index, (now, then)) in zip(words, whole).enumerated() where abs(now.reach - then.reach) > 2 || abs(now.ink - then.ink) * 12 > then.ink {
                    wrong.append("\(language) \(index) at \(picture.room): \(now), not \(then)")
                }
            }
        }
        print("PROMPTINK \(count) pictures in \(Self.languages.count) languages at \(scale)x")
        #expect(wrong.isEmpty, "\(wrong.count), such as \(wrong.prefix(4))")
    }

    /// The words round the row keep theirs too.
    @Test func theButtonsKeepTheirSizeAtEveryTextSize() throws {
        func sizes(_ isLargest: Bool) throws -> [CGSize] {
            let seen = Seen(), row = try Row(words: #require(Self.words("en")), seen: seen).frame(width: 600)
            let view = isLargest ? AnyView(row.openCodeTextScale(.extraLarge).dynamicTypeSize(.accessibility5).openCodeTheme()) : AnyView(row.openCodeTheme())
            let host = UIHostingController(rootView: view), window = UIWindow(frame: CGRect(x: 0, y: 0, width: 600, height: 400))
            window.rootViewController = host
            window.isHidden = false
            defer { window.isHidden = true }
            window.layoutIfNeeded()
            return seen.sizes
        }
        let usual = try sizes(false)
        #expect(usual.allSatisfy { $0.width > 44 })
        #expect(try sizes(true) == usual)
    }

    @Test func theSpinnerMovesNothing() throws {
        for language in ["en", "de"] {
            let words = try #require(Self.words(language)), rooms: [CGFloat] = [354, 327]
            let still = measured(words, rooms: rooms).rows
            // The last one is an answer sent from elsewhere: all are disabled, and no spinner shows.
            for index in 0 ..< 4 {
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

    // MARK: A keyboard shortcut answers from outside the component

    private func spinners(in view: UIView) -> Int { (view is UIActivityIndicatorView ? 1 : 0) + view.subviews.reduce(0) { $0 + spinners(in: $1) } }

    /// The app takes only an enabled control on screen as the next Tab stop.
    private func isEnabled(_ target: OpenCodePromptFocusTarget) -> Bool {
        let focus = OpenCodeKeyboardFocusState.shared
        focus.setNextTabTarget(target)
        defer { focus.clearNextTabTarget() }
        return focus.nextTabTarget == AnyHashable(target)
    }

    private func waitUntil(_ predicate: @MainActor () -> Bool) async -> Bool {
        let deadline = Date().addingTimeInterval(TimeInterval(TestWait.backstopMs) / 1_000)
        while Date() < deadline {
            if predicate() { return true }
            try? await Task.sleep(for: .milliseconds(10))
        }
        return predicate()
    }

    @Test(arguments: [CGFloat(375), 402]) func anAnswerFromAShortcutShowsNoSpinnerAndDisablesAll(width: CGFloat) async throws {
        func permission(submitting: Bool) -> OpenCodeSessionComposerState {
            .permission(.init(requestID: "one", sessionID: "s", permission: "bash", patterns: ["git status"], alwaysPatterns: ["git *"], submitting: submitting))
        }
        func composer(_ state: OpenCodeSessionComposerState) -> some View {
            OpenCodeSessionComposer(state: state, onAction: { _ in Issue.record("the component sent it") }).frame(width: width).openCodeTheme()
        }
        let rest = permission(submitting: false), sending = permission(submitting: true)
        let targets: [OpenCodePromptFocusTarget] = [.action(0), .action(1), .primaryAction], room = CGSize(width: width, height: 1000)
        // In a window without a scene a spinner that comes later is never made.
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        func window(_ host: UIViewController) -> UIWindow {
            let window = UIWindow(windowScene: scene)
            window.frame = CGRect(origin: .zero, size: room)
            window.rootViewController = host
            window.isHidden = false
            window.layoutIfNeeded()
            return window
        }
        for shortcut in [OpenCodeKeyboardShortcut.promptPrimary, .promptAlwaysAllow, .promptReject] {
            let host = UIHostingController(rootView: composer(rest)), window = window(host)
            defer { window.isHidden = true }
            let height = host.sizeThatFits(in: room).height
            #expect(targets.map(isEnabled) == [true, true, true] && spinners(in: host.view) == 0)
            // As the screen does it: the shortcut's action goes to the screen model, which then says that it is being sent.
            let outcome = try #require(OpenCodePromptChordRule.outcome(shortcut, state: rest.promptChordState))
            #expect(rest.action(for: outcome) != nil)
            host.rootView = composer(sending)
            window.layoutIfNeeded()
            // A button gives up being a Tab stop after the layout that disabled it.
            try #require(await waitUntil { targets.map(isEnabled) == [false, false, false] })
            #expect(spinners(in: host.view) == 0)
            #expect(host.sizeThatFits(in: room).height == height)
        }
        // A spinner that comes to a button would have been found.
        func row(loading: Int?) -> some View { Row(words: ["Deny", "Always", "Allow once"], loading: loading, seen: Seen()).frame(width: 354).openCodeTheme() }
        let busy = UIHostingController(rootView: row(loading: nil)), window = window(busy)
        defer { window.isHidden = true }
        #expect(spinners(in: busy.view) == 0)
        busy.rootView = row(loading: 2)
        window.layoutIfNeeded()
        #expect(spinners(in: busy.view) == 1)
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
