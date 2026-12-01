import Foundation
import Testing
@testable import OpenCode_Mobile

struct FeedbackGitHubLinksTests {
    private static let metadata = FeedbackMetadata(
        version: "1.5.0",
        build: "52",
        osVersion: "iOS 26.1",
        device: "iPhone17,1",
        locale: "en-US",
        screen: .settings,
        serverProtocol: .v2,
        serverVersion: "2.3.2"
    )

    private func query(_ url: URL) throws -> [String: String] {
        let components = try #require(URLComponents(url: url, resolvingAgainstBaseURL: false))
        return Dictionary(uniqueKeysWithValues: (components.queryItems ?? []).map { ($0.name, $0.value ?? "") })
    }

    @Test func bugForm_isPrefilledWithTheDraftAndVersions() throws {
        let url = FeedbackGitHubLinks.newIssue(
            kind: .bug,
            message: "Approval card missing\nafter unlock",
            metadata: Self.metadata
        )
        #expect(url.absoluteString.hasPrefix("https://github.com/opencode-mobile/opencode-mobile/issues/new?"))
        let items = try query(url)
        #expect(items["template"] == "bug_report.yml")
        #expect(items["title"] == "Approval card missing")
        #expect(items["platform"] == "iOS")
        #expect(items["version"] == "1.5.0 (52)")
        #expect(items["what-happened"] == "Approval card missing\nafter unlock\n\nApp 1.5.0 (52) · iOS 26.1 · iPhone17,1 · server 2.3.2 v2")
    }

    @Test func ideaForm_usesTheFeatureTemplate() throws {
        let items = try query(FeedbackGitHubLinks.newIssue(kind: .feedback, message: "Dark icon", metadata: Self.metadata))
        #expect(items["template"] == "feature_request.yml")
        #expect(items["title"] == "Dark icon")
        #expect(items["problem"]?.hasPrefix("Dark icon\n\nApp 1.5.0 (52)") == true)
        #expect(items["what-happened"] == nil)
    }

    @Test func emptyDraft_leavesTheTitleEmptyAndKeepsVersions() throws {
        var metadata = Self.metadata
        metadata.serverVersion = nil
        let items = try query(FeedbackGitHubLinks.newIssue(kind: .bug, message: "  \n ", metadata: metadata))
        #expect(items["title"] == "")
        #expect(items["what-happened"] == "App 1.5.0 (52) · iOS 26.1 · iPhone17,1 · server v2")
    }

    @Test func versions_leaveOutAnUnknownServer() {
        var metadata = Self.metadata
        metadata.serverVersion = nil
        metadata.serverProtocol = nil
        #expect(FeedbackGitHubLinks.versionsLine(metadata) == "App 1.5.0 (52) · iOS 26.1 · iPhone17,1")
    }

    @Test func body_shortensANonLatinMessageToFitTheURL() {
        let body = FeedbackGitHubLinks.issueBody(message: String(repeating: "ж", count: 1_500), metadata: Self.metadata)
        #expect(FeedbackGitHubLinks.encoded(body).count <= FeedbackGitHubLinks.maxEncodedBody)
        #expect(body.hasPrefix("жжж"))
        #expect(body.hasSuffix("\n\nApp 1.5.0 (52) · iOS 26.1 · iPhone17,1 · server 2.3.2 v2"))
    }

    @Test func title_isOneLineCutAtSixtyWithAnEllipsis() {
        let title = FeedbackGitHubLinks.issueTitle("  word   " + String(repeating: "x", count: 80) + "\nsecond line")
        #expect(title.count == 60)
        #expect(title.hasPrefix("word xxx"))
        #expect(title.hasSuffix("…"))
        #expect(FeedbackGitHubLinks.issueTitle("Short") == "Short")
    }

    @Test func body_capsTheMessage() {
        let body = FeedbackGitHubLinks.issueBody(message: String(repeating: "a", count: 4_000), metadata: Self.metadata)
        #expect(body.hasPrefix(String(repeating: "a", count: 1_500) + "\n\nApp "))
    }

    @Test func values_arePercentEncoded() {
        let url = FeedbackGitHubLinks.newIssue(kind: .bug, message: "a&b=c #1 /x?", metadata: Self.metadata)
        #expect(url.absoluteString.contains("title=a%26b%3Dc%20%231%20%2Fx%3F"))
    }

    @Test func search_quotesTheFullReportID() throws {
        let url = FeedbackGitHubLinks.search(reportID: "1f0de9c2-7a41-4b8e-9d3f-0c5e6a7b8c9d")
        #expect(url.absoluteString.hasPrefix("https://github.com/opencode-mobile/opencode-mobile/issues?q="))
        #expect(try query(url)["q"] == "\"1f0de9c2-7a41-4b8e-9d3f-0c5e6a7b8c9d\" in:body")
    }

    @Test func chooser_opensTheFormPicker() {
        #expect(FeedbackGitHubLinks.chooser.absoluteString == "https://github.com/opencode-mobile/opencode-mobile/issues/new/choose")
    }

    @Test func issueURL_mustBeHTTPSGitHub() {
        #expect(FeedbackGitHubLinks.isIssueURL(URL(string: "https://github.com/opencode-mobile/opencode-mobile/issues/1")!))
        #expect(!FeedbackGitHubLinks.isIssueURL(URL(string: "http://github.com/x/y/issues/1")!))
        #expect(!FeedbackGitHubLinks.isIssueURL(URL(string: "https://example.com/issues/1")!))
    }
}
