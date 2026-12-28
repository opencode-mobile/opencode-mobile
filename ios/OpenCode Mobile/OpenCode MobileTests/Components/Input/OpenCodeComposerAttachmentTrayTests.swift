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

    /// The composer's height with `count` attachments when the screen offers `height`.
    private func composerHeight(count: Int, offered height: CGFloat) -> CGFloat {
        let attachments = (0 ..< count).map {
            OpenCodeAttachmentPresentation(id: "\($0)", filename: "shot-\($0).png", variant: .image)
        }
        let composer = OpenCodeSessionComposer(
            state: .prompt(.init(
                text: "",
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
        return UIHostingController(rootView: composer.ignoresSafeArea())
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

    @Test func manyAttachments_scrollAndFollowANewOne() async throws {
        let model = TrayModel(count: 14)
        // Without a scene SwiftUI never runs the scroll animation.
        let scene = try #require(UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first)
        let window = UIWindow(windowScene: scene)
        window.frame = CGRect(x: 0, y: 0, width: 390, height: 800)
        window.rootViewController = UIHostingController(rootView: TrayHost(model: model))
        window.isHidden = false
        defer { window.isHidden = true }
        window.layoutIfNeeded()

        let scrollView = try #require(Self.scrollView(in: window))
        #expect(scrollView.isScrollEnabled)
        #expect(scrollView.contentSize.height > scrollView.bounds.height * 3)
        #expect(scrollView.contentOffset.y < 1)

        model.count = 15
        let clock = ContinuousClock()
        let deadline = clock.now + .seconds(5)
        while !Self.isAtEnd(scrollView), clock.now < deadline {
            try await Task.sleep(for: .milliseconds(20))
        }
        #expect(
            Self.isAtEnd(scrollView),
            "offset \(scrollView.contentOffset.y), height \(scrollView.bounds.height), content \(scrollView.contentSize.height)"
        )
    }

    private static func isAtEnd(_ scrollView: UIScrollView) -> Bool {
        scrollView.contentOffset.y > 0
            && abs(scrollView.contentOffset.y + scrollView.bounds.height - scrollView.contentSize.height) < 1
    }

    private static func scrollView(in view: UIView) -> UIScrollView? {
        if let scrollView = view as? UIScrollView { return scrollView }
        for subview in view.subviews {
            if let found = scrollView(in: subview) { return found }
        }
        return nil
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
