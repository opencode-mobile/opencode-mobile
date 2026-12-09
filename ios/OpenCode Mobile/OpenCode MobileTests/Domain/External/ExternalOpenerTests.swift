import Foundation
import SwiftUI
import Testing
@testable import OpenCode_Mobile

/// What a test opener was asked to do.
@MainActor
private final class Recorder {
    var opened: [URL] = []
    var copied: [String] = []
    var failures: [ExternalOpenFailure] = []
    /// Answers for each system open, in order; the last one repeats.
    var answers: [Bool]
    /// Yields each URL handed to the system, for a test that cannot await the open itself.
    let (handedOver, signal) = AsyncStream<URL>.makeStream()

    init(answers: [Bool]) {
        self.answers = answers
    }

    func opener(settings: ExternalSettingsLinks = ExternalSettingsLinks(app: "app-settings:", notifications: "app-settings:notifications")) -> ExternalOpener {
        ExternalOpener(
            systemOpen: { [self] url in
                opened.append(url)
                signal.yield(url)
                return answers.count > 1 ? answers.removeFirst() : answers[0]
            },
            settings: settings,
            copy: { [self] in copied.append($0) },
            onFailure: { [self] in failures.append($0) }
        )
    }
}

@MainActor
struct ExternalOpenerTests {
    private let page = URL(string: "https://example.com/docs?q=1")!

    @Test func aLinkTheSystemOpensLeavesNoMessage() async {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener()

        let result = await opener.open(.web(page))

        #expect(result == .opened)
        #expect(recorder.opened == [page])
        #expect(opener.feedback == nil)
        #expect(recorder.failures.isEmpty)
    }

    @Test func aLinkNothingOpensIsReportedWithTheLinkToCopy() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()

        let result = await opener.open(.web(page))

        #expect(result == .noHandler(copyable: page.absoluteString))
        let feedback = try #require(opener.feedback)
        #expect(feedback.message == .linkUnavailable)
        #expect(feedback.copyable == page.absoluteString)
        #expect(recorder.failures == [ExternalOpenFailure(kind: .web, reason: .noHandler)])
    }

    @Test(arguments: ["tel:5551234", "file:///etc/hosts", "example-app://open", "mailto:someone@example.com"])
    func aWebTargetThatIsNotAWebPageIsRejectedSilently(_ raw: String) async throws {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener()

        let result = await opener.open(.web(try #require(URL(string: raw))))

        #expect(result == .rejected)
        #expect(recorder.opened.isEmpty)
        #expect(opener.feedback == nil)
        #expect(recorder.failures == [ExternalOpenFailure(kind: .web, reason: .rejected)])
    }

    @Test func aSystemLinkAllowsMailAndPhoneButNoOtherScheme() async throws {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener()
        let mail = try #require(URL(string: "mailto:someone@example.com"))
        let phone = try #require(URL(string: "tel:5551234"))

        #expect(await opener.open(.systemLink(mail)) == .opened)
        #expect(await opener.open(.systemLink(phone)) == .opened)
        #expect(await opener.open(.systemLink(try #require(URL(string: "sms:5551234")))) == .rejected)
        #expect(recorder.opened == [mail, phone])
    }

    @Test func settingsThatDoNotOpenSaySoWithNothingToCopy() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()

        let result = await opener.open(.appSettings)

        #expect(result == .noHandler(copyable: nil))
        let feedback = try #require(opener.feedback)
        #expect(feedback.message == .settingsUnavailable)
        #expect(feedback.copyable == nil)
        #expect(recorder.failures == [ExternalOpenFailure(kind: .appSettings, reason: .noHandler)])
    }

    @Test func aSettingsLinkTheSystemDidNotGiveFailsWithoutACrash() async {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener(settings: ExternalSettingsLinks(app: "", notifications: ""))

        #expect(await opener.open(.appSettings) == .noHandler(copyable: nil))
        #expect(await opener.open(.notificationSettings) == .noHandler(copyable: nil))
        #expect(recorder.opened.isEmpty)
        #expect(opener.feedback?.message == .settingsUnavailable)
    }

    @Test func notificationSettingsFallBackToTheAppsSettingsPage() async {
        let recorder = Recorder(answers: [false, true])
        let opener = recorder.opener()

        let result = await opener.open(.notificationSettings)

        #expect(result == .opened)
        #expect(recorder.opened.map(\.absoluteString) == ["app-settings:notifications", "app-settings:"])
        #expect(opener.feedback == nil)
        #expect(recorder.failures.isEmpty)
    }

    @Test func aQuietOpenIsLoggedButShowsNothing() async {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()

        let result = await opener.open(.web(page), quiet: true, offersCopy: true)

        #expect(result == .noHandler(copyable: page.absoluteString))
        #expect(opener.feedback == nil)
        #expect(recorder.failures.count == 1)
    }

    @Test func aScreenWithItsOwnCopyButtonGetsTheMessageWithoutCopyLink() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()

        let result = await opener.open(.web(page), quiet: false, offersCopy: false)

        #expect(result == .noHandler(copyable: page.absoluteString))
        let feedback = try #require(opener.feedback)
        #expect(feedback.message == .linkUnavailable)
        #expect(feedback.copyable == nil)
        #expect(feedback.snackbarMessage.actionLabel == nil)
    }

    @Test func copyLinkCopiesTheLinkOfTheMessageOnScreen() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()
        await opener.open(.web(page))
        let feedback = try #require(opener.feedback)

        opener.copyFeedbackLink(feedback.id &+ 1)
        #expect(recorder.copied.isEmpty)
        opener.copyFeedbackLink(feedback.id)
        #expect(recorder.copied == [page.absoluteString])
    }

    @Test func dismissingAnOlderMessageKeepsTheNewerOne() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()
        await opener.open(.web(page))
        let first = try #require(opener.feedback)
        await opener.open(.appSettings)
        let second = try #require(opener.feedback)
        #expect(first.id != second.id)

        opener.dismissFeedback(first.id)
        #expect(opener.feedback == second)
        opener.dismissFeedback(second.id)
        #expect(opener.feedback == nil)
    }

    @Test func theFailureRecordNeverCarriesTheLink() async throws {
        let recorder = Recorder(answers: [false])
        let opener = recorder.opener()
        let privateLink = try #require(URL(string: "https://private.example.com/path?q=private"))

        await opener.open(.web(privateLink))
        await opener.open(.systemLink(try #require(URL(string: "sms:5551234"))))

        #expect(recorder.failures.map(\.logLine) == [
            "external_open_failed kind=web reason=no_handler",
            "external_open_failed kind=system_link reason=rejected",
        ])
        for kind in ExternalOpenFailure.Kind.allCases {
            for reason in ExternalOpenFailure.Reason.allCases {
                let line = ExternalOpenFailure(kind: kind, reason: reason).logLine
                #expect(line.wholeMatch(of: /external_open_failed kind=[a-z_]+ reason=[a-z_]+/) != nil)
            }
        }
    }

    @Test func theMessagesMapToTheSnackbar() {
        let link = ExternalOpenFeedback(id: 7, message: .linkUnavailable, copyable: page.absoluteString).snackbarMessage
        #expect(link.id == 7)
        #expect(link.text == String(localized: "external_open.no_handler_link"))
        #expect(link.actionLabel == String(localized: "external_open.copy_link"))
        // The catalog has the text: the key itself is never shown.
        #expect(link.text != "external_open.no_handler_link")
        #expect(link.actionLabel != "external_open.copy_link")

        let settings = ExternalOpenFeedback(id: 8, message: .settingsUnavailable, copyable: nil).snackbarMessage
        #expect(settings.text == String(localized: "external_open.settings_failed"))
        #expect(settings.text != "external_open.settings_failed")
        #expect(settings.actionLabel == nil)
    }

    @Test func theRootOpenURLActionRoutesAWebLinkThroughTheOpener() async {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener()

        opener.openURLAction(page)

        var handed = recorder.handedOver.makeAsyncIterator()
        #expect(await handed.next() == page)
    }

    @Test func theRootOpenURLActionDropsALinkThatIsNotAWebPage() async throws {
        let recorder = Recorder(answers: [true])
        let opener = recorder.opener()

        let task = opener.request(.web(try #require(URL(string: "tel:5551234"))))

        #expect(await task.value == .rejected)
        #expect(recorder.opened.isEmpty)
    }

    @Test func theRootHostYieldsToAWindowOverlay() {
        #expect(ExternalOpenFeedbackPlacement.root.shows(overlayPresented: false))
        #expect(ExternalOpenFeedbackPlacement.root.shows(overlayPresented: true) == false)
        #expect(ExternalOpenFeedbackPlacement.overlay.shows(overlayPresented: true))
    }

    @Test func aFailedOpenIsSentToAnalyticsAsKindAndReasonOnly() {
        var sent: [(String, [String: String])] = []
        let previous = ProductAnalytics.sink
        ProductAnalytics.sink = { sent.append(($0, $1)) }
        defer { ProductAnalytics.sink = previous }

        ProductAnalytics.logExternalOpenFailed(ExternalOpenFailure(kind: .web, reason: .noHandler))

        #expect(sent.count == 1)
        #expect(sent.first?.0 == "external_open_failed")
        #expect(sent.first?.1 == ["kind": "web", "reason": "no_handler"])
    }
}
