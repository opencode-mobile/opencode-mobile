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
}
