import SwiftUI
import Testing
import UIKit
@testable import OpenCode_Mobile

@MainActor
struct OpenCodeComposerAttachmentTrayTests {
    private func visible(_ spans: [Int]) -> Int {
        ComposerAttachmentTileRules.visibleCount(spans: spans, columns: 5)
    }

    @Test func attachmentsThatFit_allShow() {
        #expect(visible([1]) == 1)
        #expect(visible([1, 1, 1, 1, 1]) == 5)
        #expect(visible([1, 2, 1, 1]) == 4)
    }

    @Test func moreAttachments_leaveRoomForShowAll() {
        #expect(visible([1, 1, 1, 1, 1, 1]) == 4)
        #expect(visible([1, 2, 1, 1, 1]) == 3)
        #expect(visible([2, 2, 2]) == 2)
        #expect(visible([1, 2, 2, 1]) == 2)
        #expect(visible(Array(repeating: 1, count: 100)) == 4)
    }

    @Test(arguments: [272, 342, 364, 700] as [CGFloat]) func tilesFillTheRow(width: CGFloat) {
        let columns = ComposerAttachmentTileRules.columns(width: width)
        let row = ComposerAttachmentTileRules.tileWidth(width, columns: columns) * CGFloat(columns)
            + ComposerAttachmentTileRules.spacing * CGFloat(columns - 1)
        #expect(abs(row - width) < 0.01)
    }

    @Test func wideComposers_showMoreColumns() {
        #expect(ComposerAttachmentTileRules.columns(width: 272) == 5)
        #expect(ComposerAttachmentTileRules.columns(width: 364) == 5)
        #expect(ComposerAttachmentTileRules.columns(width: 700) == 9)
    }

    @Test func removingTheViewedPicture_showsTheOneThatTakesItsPlace() {
        let ids = ["a", "b", "c"]
        #expect(ComposerAttachmentReviewState.viewedID(afterRemoving: "a", from: ids) == "b")
        #expect(ComposerAttachmentReviewState.viewedID(afterRemoving: "c", from: ids) == "b")
        #expect(ComposerAttachmentReviewState.viewedID(afterRemoving: "a", from: ["a"]) == nil)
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
        let one = composerHeight(count: 1, offered: 800)
        #expect(one > composerHeight(count: 0, offered: 800))
        #expect(abs(composerHeight(count: 30, offered: 800) - one) < 1)
    }

    @Test func shortScreen_shrinksTheAttachmentsFirst() {
        let offered = composerHeight(count: 0, offered: 800) + 40
        #expect(composerHeight(count: 14, offered: offered) <= offered + 0.5)
    }

    /// The text field keeps its full height, for one line and at its five-line limit.
    @Test(arguments: ["", "1\n2\n3\n4\n5\n6\n7"])
    func shortScreen_leavesTheTextFieldItsHeight(text: String) throws {
        let withoutAttachments = composerHeight(count: 0, text: text, offered: 800)
        let roomy = try fieldHeight(count: 14, text: text, offered: 800)
        let tight = try fieldHeight(count: 14, text: text, offered: withoutAttachments + 40)
        #expect(roomy > 0)
        #expect(abs(tight - roomy) < 1, "field \(tight), was \(roomy)")
    }

    private func fieldHeight(count: Int, text: String, offered height: CGFloat) throws -> CGFloat {
        let window = UIWindow(frame: CGRect(x: 0, y: 0, width: 390, height: height))
        window.rootViewController = UIHostingController(rootView: composer(count: count, text: text))
        window.isHidden = false
        defer { window.isHidden = true }
        window.layoutIfNeeded()
        return try #require(Self.scrollViews(in: window).first { $0 is UITextView }).bounds.height
    }

    private static func scrollViews(in view: UIView) -> [UIScrollView] {
        (view as? UIScrollView).map { [$0] } ?? view.subviews.flatMap(scrollViews(in:))
    }
}
