import Foundation

enum SseDiagnosticLogging {
    static func droppedMessage(type: String) -> String {
        "SSE event dropped type=\(type)"
    }

    static func parseFailedMessage(_ dataLine: String) -> String {
        let trimmed = dataLine.trimmingCharacters(in: .whitespacesAndNewlines)
        let type = extractType(trimmed) ?? "-"
        return "SSE event parse failed type=\(type) chars=\(trimmed.count)"
    }

    private static func extractType(_ line: String) -> String? {
        guard let typeKey = line.range(of: "\"type\""),
              let colon = line[typeKey.upperBound...].firstIndex(of: ":"),
              let startQuote = line[line.index(after: colon)...].firstIndex(of: "\""),
              let endQuote = line[line.index(after: startQuote)...].firstIndex(of: "\"")
        else { return nil }
        return String(line[line.index(after: startQuote)..<endQuote])
    }

    /// The error's name or type and HTTP status. Its message can quote a prompt, a path or a URL.
    private static func errorCause(_ event: OpencodeEvent) -> String {
        let error = event.rawProperties?["error"]?.dictionaryValue
        let data = error?["data"]?.dictionaryValue
        let name = [error?["name"]?.stringValue, error?["type"]?.stringValue]
            .compactMap(\.self)
            .first(where: isErrorName)
        let status = integer(data?["statusCode"]) ?? integer(error?["status"])
        return (name ?? "-") + (status.map { " status=\($0)" } ?? "")
    }

    private static func integer(_ value: AnySendable?) -> Int? {
        guard case let .int(number)? = value else { return nil }
        return number
    }

    /// An identifier from the server's code, such as `ProviderAuthError` or `provider.rate_limit`.
    private static func isErrorName(_ text: String) -> Bool {
        (1...60).contains(text.count)
            && text.allSatisfy { $0.isASCII && ($0.isLetter || $0.isNumber || "._-".contains($0)) }
    }

    static func bufferMessage(for event: OpencodeEvent) -> String? {
        switch event.type {
        case "server.heartbeat",
             "message.part.delta",
             "message.part.updated",
             "file.watcher.updated",
             "file.edited",
             "session.diff",
             "session.updated":
            return nil
        case "message.updated":
            // A user message is the server's echo of a prompt: proof it was admitted (#1002).
            // Assistant updates stream constantly, so they stay out of the log.
            let info = event.rawProperties?["info"]?.dictionaryValue
            guard info?["role"]?.stringValue == "user" else { return nil }
            let message = info?["id"]?.stringValue ?? "-"
            return "SSE event type=message.updated role=user session=\(event.sessionID ?? "-") message=\(message)"
        case "session.status":
            let status =
                event.rawProperties?["status"]?.dictionaryValue?["type"]?.stringValue ?? "-"
            return "SSE event type=session.status session=\(event.sessionID ?? "-") status=\(status)"
        case "session.error":
            return "SSE event type=session.error session=\(event.sessionID ?? "-") error=\(errorCause(event))"
        default:
            return "SSE event type=\(event.type) session=\(event.sessionID ?? "-")"
        }
    }
}
