import Foundation

/// How often one failure ended a run in a row, and when the first and the last of them
/// happened. The caption shows it as a second line ("5 times · 15:30 – 15:40").
nonisolated struct SessionChatFailureRepeat: Equatable, Sendable {
    let count: Int
    let firstAtEpochMs: Int64?
    let lastAtEpochMs: Int64?
}

/// What a failure caption knows beyond its text: whether a model ran out of its usage
/// allowance, and whether the failure repeated.
nonisolated struct SessionChatFailureInfo: Equatable, Sendable {
    var isUsageLimit = false
    var repeatInfo: SessionChatFailureRepeat? = nil

    static let plain = SessionChatFailureInfo()
}

/// Shows a failure that repeats once (#1389). A session that cannot run (its model is out of
/// usage, say) fails again each time a finished background command wakes it, with nothing new
/// to say. Runs that fail the same way one after another become the first one's row with a
/// `SessionChatFailureRepeat`; a different failure, a reply or a user message starts over.
/// "Instructions updated" notices between failed runs are dropped: they describe a run that
/// produced nothing.
nonisolated enum SessionChatFailureRuns {
    static func fold(_ bodies: [DisplayMessageBody]) -> [DisplayMessageBody] {
        guard bodies.contains(where: isFailureOnly) else { return bodies }
        var folded: [DisplayMessageBody] = []
        folded.reserveCapacity(bodies.count)
        var index = 0
        while index < bodies.count {
            let first = bodies[index]
            guard let key = key(first) else {
                folded.append(first)
                index += 1
                continue
            }
            var count = 1
            var latest = first
            // Notices seen since the last failed run; they stay only if no failed run follows them.
            var notices: [DisplayMessageBody] = []
            var next = index + 1
            while next < bodies.count {
                let body = bodies[next]
                if isInstructionsNotice(body) {
                    notices.append(body)
                } else if isFailureOnly(body), Self.key(body) == key {
                    count += 1
                    latest = body
                    notices.removeAll()
                } else {
                    break
                }
                next += 1
            }
            folded.append(count == 1 ? first : repeated(first, latest: latest, count: count))
            if next >= bodies.count || !isFailureOnly(bodies[next]) {
                folded.append(contentsOf: notices)
            }
            index = next
        }
        return folded
    }

    /// When `body`'s failure happened.
    static func failedAt(_ body: DisplayMessageBody) -> Int64? {
        body.failedAtEpochMs ?? body.message.completedAtEpochMs ?? body.message.sentAtEpochMs
    }

    /// The first run's row, counting every run and carrying what the newest one reported.
    private static func repeated(_ first: DisplayMessageBody, latest: DisplayMessageBody, count: Int) -> DisplayMessageBody {
        var newestBody: String?
        var newestRetryAt: Int64?
        if case let .failureLine(_, _, body, _, _, _, _, retryAt, _) = latest.blocks.last {
            newestBody = body
            newestRetryAt = retryAt
        }
        let blocks = first.blocks.map { block -> SessionChatTimelineBlock in
            guard case let .failureLine(id, text, body, isNeutral, action, actionLabel, covered, _, info) = block else {
                return block
            }
            var repeatedInfo = info
            repeatedInfo.repeatInfo = SessionChatFailureRepeat(
                count: count,
                firstAtEpochMs: failedAt(first),
                lastAtEpochMs: failedAt(latest)
            )
            return .failureLine(
                blockID: id,
                text: text,
                providerBody: newestBody ?? body,
                isNeutral: isNeutral,
                action: action,
                actionLabel: actionLabel,
                coveredByLiveRetry: covered,
                retryAtEpochMs: newestRetryAt,
                info: repeatedInfo
            )
        }
        return DisplayMessageBody(
            message: first.message,
            isStreaming: first.isStreaming,
            blocks: blocks,
            renderedMarkdown: first.renderedMarkdown,
            failedAtEpochMs: first.failedAtEpochMs
        )
    }

    /// What makes two failures the same: the server's type and what the caption says.
    private struct Key: Equatable {
        let type: String?
        let line: String
    }

    private static func key(_ body: DisplayMessageBody) -> Key? {
        guard let failure = body.message.failure, endsWithFailureLine(body) else { return nil }
        return Key(
            type: failure.type?.trimmingCharacters(in: .whitespacesAndNewlines).lowercased(),
            line: failure.line()
        )
    }

    private static func endsWithFailureLine(_ body: DisplayMessageBody) -> Bool {
        if case .failureLine = body.blocks.last { return true }
        return false
    }

    /// A run that produced nothing but its failure. A live thought paints nothing, so it does not count.
    private static func isFailureOnly(_ body: DisplayMessageBody) -> Bool {
        body.message.role == .assistant
            && body.message.failure != nil
            && body.blocks.count(where: \.paintsInTimeline) == 1
            && endsWithFailureLine(body)
    }

    private static func isInstructionsNotice(_ body: DisplayMessageBody) -> Bool {
        guard body.message.role == .notice, !body.message.parts.isEmpty else { return false }
        return body.message.parts.allSatisfy { part in
            if case let .notice(notice) = part, case .instructionsUpdated = notice.kind { return true }
            return false
        }
    }
}

extension Array where Element == DisplayMessageBody {
    /// `SessionChatFailureRuns.fold` as the last step of the body pipeline.
    nonisolated func foldingRepeatedFailures() -> [DisplayMessageBody] {
        SessionChatFailureRuns.fold(self)
    }
}
