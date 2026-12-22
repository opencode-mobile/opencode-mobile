import Foundation

/// Links into the public app repo for reports (#1151). Shared with Android: same URLs, same
/// pre-filled form fields, same limits.
nonisolated enum FeedbackGitHubLinks {
    static let repository = "opencode-mobile/opencode-mobile"
    /// Shown under an issue or search row; the full URL is what Open and Copy use.
    static let repositoryLabel = "github.com/\(repository)"
    static let titleLimit = 60
    static let messageLimit = 1_500
    /// GitHub rejects very long URLs; a non-Latin message encodes to several characters each.
    static let maxEncodedBody = 6_000

    /// The form picker, for Settings where there is no draft yet.
    static var chooser: URL {
        URL(string: "https://github.com/\(repository)/issues/new/choose")!
    }

    /// A GitHub search that finds the public issue once it is filed: its body holds the full report ID.
    static func search(reportID: String) -> URL {
        url(path: "issues", query: [("q", "\"\(reportID)\" in:body")])
    }

    /// The bug or feature form, pre-filled with the draft and app versions. Never the server
    /// address, profile name, logs or screenshot: the user posts this under their own account.
    static func newIssue(kind: FeedbackKind, message: String, metadata: FeedbackMetadata) -> URL {
        let body = issueBody(message: message, metadata: metadata)
        let title = issueTitle(message)
        switch kind {
        case .bug:
            return url(path: "issues/new", query: [
                ("template", "bug_report.yml"),
                ("title", title),
                ("platform", "iOS"),
                ("version", "\(metadata.version) (\(metadata.build))"),
                ("what-happened", body),
            ])
        case .feedback:
            return url(path: "issues/new", query: [
                ("template", "feature_request.yml"),
                ("title", title),
                ("problem", body),
            ])
        }
    }

    /// First line of the message, whitespace collapsed, cut to `titleLimit` with an ellipsis.
    static func issueTitle(_ message: String) -> String {
        let firstLine = message
            .trimmingCharacters(in: .whitespacesAndNewlines)
            .split(whereSeparator: \.isNewline)
            .first
            .map(String.init) ?? ""
        let collapsed = firstLine.split(whereSeparator: \.isWhitespace).joined(separator: " ")
        guard collapsed.count > titleLimit else { return collapsed }
        return String(collapsed.prefix(titleLimit - 1)).trimmingCharacters(in: .whitespaces) + "…"
    }

    /// The message (capped, then shortened until it encodes within `maxEncodedBody`) and the
    /// versions line, which is never cut.
    static func issueBody(message: String, metadata: FeedbackMetadata) -> String {
        let versions = versionsLine(metadata)
        var text = String(message.trimmingCharacters(in: .whitespacesAndNewlines).prefix(messageLimit))
        func body() -> String { text.isEmpty ? versions : "\(text)\n\n\(versions)" }
        while !text.isEmpty, encoded(body()).count > maxEncodedBody {
            text.removeLast()
        }
        return body()
    }

    static func versionsLine(_ metadata: FeedbackMetadata) -> String {
        var line = "App \(metadata.version) (\(metadata.build)) · \(metadata.osVersion) · \(metadata.device)"
        let serverVersion = metadata.serverVersion?.trimmingCharacters(in: .whitespacesAndNewlines) ?? ""
        let server = [serverVersion, metadata.serverProtocol?.wireValue ?? ""].filter { !$0.isEmpty }
        if !server.isEmpty {
            line += " · server \(server.joined(separator: " "))"
        }
        return line
    }

    /// Whether a link from the backend may be opened as the report's issue.
    static func isIssueURL(_ url: URL) -> Bool {
        url.scheme == "https" && url.host == "github.com"
    }

    private static let unreserved = CharacterSet(
        charactersIn: "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"
    )

    static func encoded(_ value: String) -> String {
        value.addingPercentEncoding(withAllowedCharacters: unreserved) ?? value
    }

    private static func url(path: String, query: [(String, String)]) -> URL {
        let pairs = query.map { name, value in "\(name)=\(encoded(value))" }.joined(separator: "&")
        return URL(string: "https://github.com/\(repository)/\(path)?\(pairs)")!
    }
}
