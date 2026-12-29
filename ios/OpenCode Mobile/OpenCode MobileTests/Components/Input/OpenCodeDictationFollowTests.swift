import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor
@Suite(.serialized)
struct OpenCodeDictationFollowTests {
    // MARK: - Rule

    @Test func growingText_scrollsToTheNewestWords() {
        var follow = OpenCodeDictationFollow()
        let scrolls1 = follow.update(offset: 0, contentHeight: 100, viewportHeight: 200, liveEnd: 100)
        #expect(!scrolls1)
        let scrolls2 = follow.update(offset: 0, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        #expect(scrolls2)
        let scrolls3 = follow.update(offset: 60, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        #expect(!scrolls3)
        let scrolls4 = follow.update(offset: 60, contentHeight: 400, viewportHeight: 200, liveEnd: 400)
        #expect(scrolls4)
        #expect(follow.isFollowing)
    }

    @Test func scrollingBack_stopsFollowingUntilTheUserReturns() {
        var follow = OpenCodeDictationFollow()
        _ = follow.update(offset: 100, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        _ = follow.update(offset: 60, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        #expect(!follow.isFollowing)
        let scrolls5 = follow.update(offset: 60, contentHeight: 400, viewportHeight: 200, liveEnd: 400)
        #expect(!scrolls5)

        _ = follow.update(offset: 196, contentHeight: 400, viewportHeight: 200, liveEnd: 400)
        #expect(follow.isFollowing)
        let scrolls6 = follow.update(offset: 196, contentHeight: 430, viewportHeight: 200, liveEnd: 430)
        #expect(scrolls6)
    }

    @Test func bouncingPastTheEnd_keepsFollowing() {
        var follow = OpenCodeDictationFollow()
        _ = follow.update(offset: 100, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        _ = follow.update(offset: 140, contentHeight: 300, viewportHeight: 200, liveEnd: 300)
        #expect(follow.isFollowing)
    }

    @Test func rerecordingInTheMiddle_followsThatTake() {
        var follow = OpenCodeDictationFollow()
        let scrolls7 = follow.update(offset: 400, contentHeight: 600, viewportHeight: 200, liveEnd: 300)
        #expect(scrolls7)
        let scrolls8 = follow.update(offset: 100, contentHeight: 600, viewportHeight: 200, liveEnd: 300)
        #expect(!scrolls8)
        _ = follow.update(offset: 180, contentHeight: 600, viewportHeight: 200, liveEnd: 300)
        #expect(!follow.isFollowing)
    }

    // MARK: - In a real scroll view

    @Test func recording_staysAtTheEndUnlessTheUserScrollsBack() async throws {
        let host = try TranscriptHost()
        defer { host.close() }
        for count in [10, 30, 60, 90, 120] {
            host.show(words: count)
            try await host.waitUntilAtEnd()
        }

        let scrollView = try #require(host.scrollView)
        scrollView.contentOffset.y = 20
        try await host.settle()
        host.show(words: 160)
        try await host.settle()
        #expect(abs(scrollView.contentOffset.y - 20) < 1)

        scrollView.contentOffset.y = host.end
        try await host.settle()
        host.show(words: 200)
        try await host.waitUntilAtEnd()
    }

    @Test func recordingThatIsAlreadyLong_opensAtTheEnd() async throws {
        let host = try TranscriptHost()
        defer { host.close() }
        host.show(words: 120)
        try await host.waitUntilAtEnd()
    }

    @Test func rerecording_keepsThatTakeInView() async throws {
        let host = try TranscriptHost()
        defer { host.close() }
        host.recordings = (1 ... 3).map {
            OpenCodeDictationCardRecording(id: $0, text: TranscriptHost.text(words: 60), durationSeconds: 1)
        }
        host.showReview()
        try await host.settle()
        host.show(words: 60, replacing: 2)
        try await host.waitUntil("the middle take's end is at the bottom") {
            guard let y = host.scrollView?.contentOffset.y else { return false }
            return y > 100 && y < host.end - 100
        }
    }

    @Test func finishedTake_isInViewInReview() async throws {
        let host = try TranscriptHost()
        defer { host.close() }
        host.recordings = (1 ... 6).map {
            OpenCodeDictationCardRecording(id: $0, text: TranscriptHost.text(words: 40), durationSeconds: 1)
        }
        host.showReview()
        try await host.settle()
        host.recordings.append(OpenCodeDictationCardRecording(id: 7, text: "The last one", durationSeconds: 1))
        host.showReview()
        try await host.waitUntilAtEnd(maxHeight: 286)
    }
}

/// Highlights and taps find a recording by its characters, also when the draft around it has line breaks.
@MainActor
struct OpenCodeDictationTranscriptLayoutTests {
    @Test func paragraphStarts_countBlankLinesAndWindowsLineEnds() {
        #expect(OpenCodeDictationTranscriptLayout.paragraphStarts("") == [0])
        #expect(OpenCodeDictationTranscriptLayout.paragraphStarts("a b") == [0])
        #expect(OpenCodeDictationTranscriptLayout.paragraphStarts("a\n\n👋\r\nb\n") == [0, 2, 3, 7, 9])
    }

    @Test(arguments: ["Hi there ", "Before you start:\n", "One\n\nTwo\n", "\nHé 👋\n"])
    func recordingRects_coverTheRecordingAfterADraft(draft: String) async throws {
        let recording = "Run it"
        let start = draft.utf16.count
        let text = draft + recording + " end"
        var rects: [Int: [CGRect]] = [:]
        let view = Text(verbatim: text)
            .fixedSize()
            .overlayPreferenceValue(Text.LayoutKey.self) { layouts in
                GeometryReader { geometry in
                    let found = OpenCodeDictationTranscriptLayout.rects(
                        layouts, geometry: geometry, text: text,
                        ranges: [(id: 1, range: start ..< start + recording.utf16.count)]
                    )
                    Color.clear.onAppear { rects = found }
                }
            }
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.rootViewController = UIHostingController(rootView: view)
        window.isHidden = false
        defer {
            window.isHidden = true
            window.rootViewController = nil
        }
        let deadline = ContinuousClock.now + TestWait.backstop
        while rects.isEmpty, ContinuousClock.now < deadline { try await Task.sleep(for: .milliseconds(20)) }

        let font = UIFont.preferredFont(forTextStyle: .body)
        func width(_ text: String) -> CGFloat { (text as NSString).size(withAttributes: [.font: font]).width }
        let box = try #require(rects[1]?.first)
        #expect(rects[1]?.count == 1)
        #expect(abs(box.minX - (draft.hasSuffix("\n") ? 0 : width(draft))) < 2)
        #expect(abs(box.width - width(recording)) < 2)
    }
}

@MainActor
@Observable
private final class TranscriptModel {
    var recordings: [OpenCodeDictationCardRecording] = []
    var live: OpenCodeDictationTranscript.Live?
}

private struct TranscriptHostView: View {
    let model: TranscriptModel

    var body: some View {
        OpenCodeDictationTranscript(
            recordings: model.recordings,
            live: model.live,
            interactive: model.live == nil,
            maxHeight: model.live == nil ? 286 : 215
        )
        .openCodeTheme()
    }
}

/// The transcript in a window of the app's scene, updated in place as the card updates it.
@MainActor
private final class TranscriptHost {
    var recordings: [OpenCodeDictationCardRecording] = []
    private let model = TranscriptModel()
    private let window: UIWindow
    private var controller: UIViewController?

    init() throws {
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        window = UIWindow(windowScene: scene)
    }

    /// Shown on the first update, so a test can start with any content.
    private func present() {
        if controller == nil {
            let controller = UIHostingController(rootView: TranscriptHostView(model: model))
            self.controller = controller
            window.rootViewController = controller
            window.isHidden = false
        }
        window.layoutIfNeeded()
    }

    func close() {
        window.isHidden = true
        window.rootViewController = nil
    }

    static func text(words: Int) -> String {
        (1 ... words).map { "word\($0)" }.joined(separator: " ")
    }

    func show(words: Int, replacing: Int? = nil) {
        model.recordings = recordings
        model.live = .init(replacesID: replacing, committed: Self.text(words: words), volatile: "", listening: true)
        present()
    }

    func showReview() {
        model.recordings = recordings
        model.live = nil
        present()
    }

    var scrollView: UIScrollView? {
        func find(_ view: UIView) -> UIScrollView? {
            (view as? UIScrollView) ?? view.subviews.lazy.compactMap(find).first
        }
        return controller.flatMap { find($0.view) }
    }

    var end: CGFloat {
        guard let scrollView else { return 0 }
        return max(scrollView.contentSize.height - scrollView.bounds.height, 0)
    }

    /// Longer than the follow animation, for checking that nothing moves.
    func settle() async throws {
        try await Task.sleep(for: .milliseconds(400))
    }

    func waitUntilAtEnd(maxHeight: CGFloat = 215) async throws {
        try await waitUntil("the newest words are in view") {
            guard let scrollView = self.scrollView else { return false }
            return scrollView.bounds.height <= maxHeight + 0.5 && abs(scrollView.contentOffset.y - self.end) <= 2
        }
        // Still there once everything has settled, not just passing by.
        try await settle()
        #expect(abs((scrollView?.contentOffset.y ?? -1) - end) <= 2)
    }

    func waitUntil(_ what: Comment, _ condition: () -> Bool) async throws {
        let deadline = ContinuousClock.now + TestWait.backstop
        while ContinuousClock.now < deadline {
            if condition() { return }
            try await Task.sleep(for: .milliseconds(20))
        }
        Issue.record("Timed out waiting until \(what): offset \(scrollView?.contentOffset.y ?? -1), end \(end)")
    }
}
