import Foundation
import OpenCodeKit
import SwiftUI
import Testing
@testable import Hex_Code

/// Records what it was asked to open and opens nothing.
@MainActor
private final class RecordingOpener: ExternalOpening {
    let (asked, signal) = AsyncStream<ExternalTarget>.makeStream()

    func open(_ target: ExternalTarget, quiet: Bool, offersCopy: Bool) async -> ExternalOpenResult {
        signal.yield(target)
        return .opened
    }
}

/// A link that fails to open shows a notice; the in-app browser hands its links to the opener.
@MainActor
struct ExternalOpenerTests {
    private let page = URL(string: "https://example.com/docs")!

    @Test func aLinkNothingOpensShowsANoticeWithCopyLink() {
        let toast = ExternalOpenFeedback(id: 1, message: .linkUnavailable, copyable: page.absoluteString).toast
        #expect(toast.title == "No app can open this link")
        #expect(toast.action?.title == "Copy link")
        #expect(toast.tone == .info)
    }

    @Test func settingsThatDoNotOpenShowANoticeWithNoAction() {
        let toast = ExternalOpenFeedback(id: 2, message: .settingsUnavailable, copyable: nil).toast
        #expect(toast.title == "Couldn't open Settings")
        #expect(toast.action == nil)
    }

    @Test func openInSafariGoesThroughTheOpener() async {
        let opener = RecordingOpener()
        let destination = CardLinks.Destination(url: page, shownHost: "example.com", inApp: false, label: "Docs")
        let model = BrowserModel(destination: destination, serverName: "example")
        model.opener = opener

        model.openInSystemBrowser()

        var asked = opener.asked.makeAsyncIterator()
        #expect(await asked.next() == .systemLink(page))
    }

    @Test func theRootOpenURLActionRoutesAWebLinkThroughTheOpener() async {
        let (handedOver, signal) = AsyncStream<URL>.makeStream()
        let opener = ExternalOpener(
            systemOpen: { signal.yield($0); return true },
            settings: ExternalSettingsLinks(app: "app-settings:", notifications: "app-settings:notifications"),
            copy: { _ in },
            onFailure: { _ in }
        )

        opener.openURLAction(page)

        var handed = handedOver.makeAsyncIterator()
        #expect(await handed.next() == page)
    }
}
