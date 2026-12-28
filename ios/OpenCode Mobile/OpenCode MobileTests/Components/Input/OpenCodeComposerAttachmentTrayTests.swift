import Combine
import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor
struct OpenCodeComposerAttachmentTrayTests {
    private func visible(_ count: Int) -> CGFloat {
        let content = CGFloat(48 * count + 8 * (count - 1))
        return ComposerAttachmentTrayRules.visibleHeight(contentHeight: content, count: count, spacing: 8)
    }

    @Test func upToTwoAttachments_showInFull() {
        #expect(visible(1) == 48)
        #expect(visible(2) == 104)
    }

    @Test func moreAttachments_stopAtTwoAndAHalfRows() {
        #expect(visible(3) == 136)
        #expect(visible(14) == 136)
        #expect(visible(100) == 136)
    }

    private func composer(count: Int, text: String = "") -> some View {
        let attachments = (0 ..< count).map {
            OpenCodeAttachmentPresentation(id: "\($0)", filename: "shot-\($0).png", variant: .image)
        }
        return OpenCodeSessionComposer(
            state: .prompt(.init(
                text: text,
                attachments: attachments,
                selectedModelLabel: .verbatim("Model"),
                selectedModeLabel: "Build",
                selectedVariantLabel: .verbatim("Default"),
                showVariant: false,
                sendEnabled: true,
                showStop: false,
                stopEnabled: false
            )),
            onAction: { _ in }
        )
        .ignoresSafeArea()
    }

    /// The composer's height with `count` attachments when the screen offers `height`.
    private func composerHeight(count: Int, text: String = "", offered height: CGFloat) -> CGFloat {
        UIHostingController(rootView: composer(count: count, text: text))
            .sizeThatFits(in: CGSize(width: 390, height: height)).height
    }

    @Test func manyAttachments_doNotGrowTheComposer() {
        let three = composerHeight(count: 3, offered: 800)
        #expect(three > composerHeight(count: 2, offered: 800))
        #expect(abs(composerHeight(count: 30, offered: 800) - three) < 1)
    }

    @Test func shortScreen_shrinksTheAttachmentsFirst() {
        let offered = composerHeight(count: 0, offered: 800) + 60
        #expect(composerHeight(count: 14, offered: offered) <= offered + 0.5)
    }

    /// The text field keeps its full height, for one line and at its five-line limit.
    @Test(arguments: ["", "1\n2\n3\n4\n5\n6\n7"])
    func shortScreen_leavesTheTextFieldItsHeight(text: String) throws {
        let withoutAttachments = composerHeight(count: 0, text: text, offered: 800)
        let roomy = try measured(count: 14, text: text, offered: 800)
        let tight = try measured(count: 14, text: text, offered: withoutAttachments + 60)
        #expect(roomy.field > 0)
        #expect(abs(tight.field - roomy.field) < 1, "field \(tight.field), was \(roomy.field)")
        #expect(tight.tray < roomy.tray - 1, "tray \(tight.tray), was \(roomy.tray)")
    }

    private func measured(count: Int, text: String, offered height: CGFloat) throws -> (field: CGFloat, tray: CGFloat) {
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: height))
        window.rootViewController = UIHostingController(rootView: composer(count: count, text: text))
        window.isHidden = false
        defer { window.isHidden = true }
        window.layoutIfNeeded()
        let scrollViews = Self.scrollViews(in: window)
        let field = try #require(scrollViews.first { $0 is UITextView })
        // The model chips scroll too, but sideways.
        let tray = try #require(scrollViews.first { !($0 is UITextView) && $0.contentSize.height > 500 })
        return (field.bounds.height, tray.bounds.height)
    }

    /// Follows the scroll itself: how long the animation takes depends on how busy the machine is.
    @Test(.timeLimit(.minutes(1))) func manyAttachments_scrollAndFollowANewOne() async throws {
        let model = TrayModel(count: 14)
        // Without a scene SwiftUI never runs the scroll animation.
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.frame = CGRect(x: 0, y: 0, width: 390, height: 800)
        window.rootViewController = UIHostingController(rootView: TrayHost(model: model))
        window.isHidden = false
        defer { window.isHidden = true }
        window.layoutIfNeeded()

        let scrollView = try #require(Self.scrollViews(in: window).first)
        #expect(scrollView.isScrollEnabled)
        #expect(scrollView.contentSize.height > scrollView.bounds.height * 3)
        #expect(scrollView.contentOffset.y < 1)

        model.count = 15
        // Buffered: the publisher's own `values` drops a change that lands between two reads, and
        // the last one is the one that matters.
        let (offsets, continuation) = AsyncStream.makeStream(of: CGPoint.self)
        let observation = scrollView.publisher(for: \.contentOffset).sink { continuation.yield($0) }
        defer { observation.cancel() }
        for await _ in offsets where Self.isAtEnd(scrollView) {
            break
        }
        #expect(Self.isAtEnd(scrollView))
    }

    private static func isAtEnd(_ scrollView: UIScrollView) -> Bool {
        scrollView.contentOffset.y > 0
            && abs(scrollView.contentOffset.y + scrollView.bounds.height - scrollView.contentSize.height) < 1
    }

    private static func scrollViews(in view: UIView) -> [UIScrollView] {
        (view as? UIScrollView).map { [$0] } ?? view.subviews.flatMap(scrollViews(in:))
    }
}

@Observable @MainActor
private final class TrayModel {
    var count: Int

    init(count: Int) {
        self.count = count
    }
}

private struct TrayHost: View {
    let model: TrayModel

    var body: some View {
        OpenCodeComposerAttachmentTray(
            attachments: (0 ..< model.count).map {
                OpenCodeAttachmentPresentation(id: "\($0)", filename: "shot-\($0).png", variant: .image)
            },
            onRemove: { _ in }
        )
    }
}
