import Foundation

/// Content-addressed revision for a text block's plain source.
/// Matches Phase 4/5 decoration keying (`textHash` + `textLength`).
nonisolated struct ContentRevision: Hashable, Sendable, Equatable {
    let textHash: Int
    let textLength: Int

    nonisolated static func of(_ plain: String) -> ContentRevision {
        // UTF-8 length is O(1); a grapheme count walks the whole text, several times per frame.
        ContentRevision(
            textHash: stableMarkdownSourceHash(plain),
            textLength: plain.utf8.count
        )
    }
}

nonisolated extension ContentRevision {
    /// A row's revision. A cut user message (#1043) is neither hashed nor counted whole: it does
    /// not change once sent, so its shown parts and its whole UTF-8 length (O(1)) stand for it.
    static func of(_ text: String, blocks: [SessionChatTimelineBlock]) -> ContentRevision {
        var shown: [String] = []
        for case .limitedText(_, let part, _) in blocks {
            shown.append(part)
        }
        guard !shown.isEmpty else { return of(text) }
        return ContentRevision(
            textHash: stableMarkdownSourceHash(shown.joined(separator: "\u{0}")),
            textLength: text.utf8.count
        )
    }
}

/// One message inside an internal display frame, with presentation blocks.
nonisolated struct DisplayMessageBody: Sendable {
    let message: Message
    let isStreaming: Bool
    let blocks: [SessionChatTimelineBlock]
    /// Temporary bridge: message-scoped markdown while pipeline still publishes it.
    let renderedMarkdown: NativeMarkdownDocument?
    /// Set on a merged turn: when its failing step ended. Other bodies use the message's own times.
    var failedAtEpochMs: Int64? = nil

    var id: String { message.id }
}

/// Internal display handoff for the pure timeline projector.
/// Public observation remains `DisplayMessageListUpdate` / `DisplayMessage`.
nonisolated struct DisplayFrame: Sendable {
    let sessionKey: String
    let frameRevision: UInt64
    let sourceRevision: UInt64
    let messages: [DisplayMessageBody]
}

nonisolated enum DisplayFrameBuilder {
    /// Test/diagnostic: last `build` call's thread. Cleared only by tests.
    nonisolated(unsafe) static var lastBuildWasOnMainThread: Bool?

    /// Builds an internal frame from the public list-shaped display snapshot.
    /// Attaches message-root markdown onto the sole text block as a migration bridge.
    static func build(
        sessionKey: String,
        frameRevision: UInt64,
        sourceRevision: UInt64,
        displayMessages: [DisplayMessage],
        commandCatalog: CommandInvocationCollapser.Catalog = .init([]),
        collapseConsecutiveToolCalls: Bool = false,
        stepRail: Bool = false,
        activityCard: Bool = false,
        activityCardStyle: SessionChatActivityCardStyle = .card,
        childSessions: [SessionChatChildSessionCandidate] = [],
        derivesChangeNotices: Bool = false
    ) -> DisplayFrame {
        // pthread_main_np avoids the async-context warning on Thread.isMainThread.
        lastBuildWasOnMainThread = pthread_main_np() != 0
        let linked = linkChildSessions(orderedDisplayMessages(displayMessages), children: childSessions)
        let ordered = derivesChangeNotices ? TimelineChangeNotices.withDerivedNotices(linked) : linked

        var bodies: [DisplayMessageBody] = []
        bodies.reserveCapacity(ordered.count)
        for display in ordered {
            let message = display.message
            var blocks = SessionChatTimelineBlocks.present(
                message: message,
                catalog: commandCatalog,
                collapseConsecutiveToolCalls: collapseConsecutiveToolCalls,
                stepRail: stepRail,
                activityCard: activityCard,
                activityCardStyle: activityCardStyle
            )
            blocks = SessionChatTimelineBlocks.ensureLiveRow(
                message: message,
                isStreaming: display.isStreaming,
                blocks: blocks
            )
            guard !blocks.isEmpty || message.failure != nil else { continue }
            blocks = attachTextRunMarkdown(blocks, display.textRunMarkdown)
            blocks = attachCachedBlockMarkdown(
                blocks,
                sessionKey: sessionKey,
                isStreaming: display.isStreaming
            )
            let rootMarkdown = matchingMarkdown(display.renderedMarkdown, message: message, blocks: blocks)
            blocks = attachSoleTextMarkdown(blocks, rootMarkdown, message: message)
            bodies.append(
                DisplayMessageBody(
                    message: message,
                    isStreaming: display.isStreaming,
                    blocks: blocks,
                    renderedMarkdown: rootMarkdown
                )
            )
        }
        bodies = SessionChatTimelineBlocks.mergeConsecutiveToolOnlyAssistantBodies(
            bodies,
            collapseConsecutiveToolCalls: collapseConsecutiveToolCalls,
            stepRail: stepRail,
            activityCard: activityCard,
            activityCardStyle: activityCardStyle
        )
        if stepRail || activityCard {
            // Merged runs rebuilt their paragraphs; pick up text-run documents and per-block
            // cache hits again.
            let textRuns = ordered.reduce(into: [String: TextRunMarkdown]()) { runs, display in
                runs.merge(display.textRunMarkdown) { current, _ in current }
            }
            bodies = bodies.map { body in
                DisplayMessageBody(
                    message: body.message,
                    isStreaming: body.isStreaming,
                    blocks: attachCachedBlockMarkdown(
                        attachTextRunMarkdown(body.blocks, textRuns),
                        sessionKey: sessionKey,
                        isStreaming: body.isStreaming
                    ),
                    renderedMarkdown: body.renderedMarkdown
                )
            }
        }
        return DisplayFrame(
            sessionKey: sessionKey,
            frameRevision: frameRevision,
            sourceRevision: sourceRevision,
            messages: bodies
        )
    }

    /// Attach the documents of a reply split into several text blocks, one per run.
    static func attachTextRunMarkdown(
        _ blocks: [SessionChatTimelineBlock],
        _ runs: [String: TextRunMarkdown]
    ) -> [SessionChatTimelineBlock] {
        guard !runs.isEmpty else { return blocks }
        var result = blocks
        for index in result.indices {
            guard let content = result[index].textContent, content.renderedMarkdown == nil,
                  let run = runs[content.blockID], run.matches(content.text)
            else { continue }
            result[index] = result[index].withRenderedMarkdown(run.document)
        }
        return result
    }

    /// Attach per-block docs from `BlockDecorationCache` when present.
    static func attachCachedBlockMarkdown(
        _ blocks: [SessionChatTimelineBlock],
        sessionKey: String,
        isStreaming: Bool,
        cache: BlockDecorationCache = .shared
    ) -> [SessionChatTimelineBlock] {
        var result = blocks
        for index in result.indices {
            guard let content = result[index].textContent, content.renderedMarkdown == nil else { continue }
            let revision = ContentRevision.of(content.text)
            guard let document = cache.get(
                sessionKey: sessionKey,
                blockID: content.blockID,
                contentRevision: revision,
                isStreaming: isStreaming
            ) else { continue }
            result[index] = result[index].withRenderedMarkdown(document)
        }
        return result
    }

    /// Bridge: when the pipeline still publishes message-root markdown, copy it
    /// onto the only text block so views can prefer per-block docs.
    ///
    /// Skip when slash-command collapse rewrote the sole text away from
    /// `Message.text` so the expanded template document is not pasted onto
    /// `[/name] args`. Streaming may keep a stale previous document whose hash
    /// no longer matches growing text — that remains intentional.
    static func attachSoleTextMarkdown(
        _ blocks: [SessionChatTimelineBlock],
        _ markdown: NativeMarkdownDocument?,
        message: Message
    ) -> [SessionChatTimelineBlock] {
        guard let markdown else { return blocks }
        let textIndices = blocks.indices.filter { blocks[$0].textContent != nil }
        guard textIndices.count == 1, let index = textIndices.first else { return blocks }
        guard let content = blocks[index].textContent else { return blocks }
        if content.renderedMarkdown != nil { return blocks }
        if isCollapsedAwayFromMessageText(message: message, soleText: content.text) { return blocks }
        var result = blocks
        result[index] = blocks[index].withRenderedMarkdown(markdown)
        return result
    }

    static func matchingMarkdown(
        _ markdown: NativeMarkdownDocument?,
        message: Message,
        blocks: [SessionChatTimelineBlock]
    ) -> NativeMarkdownDocument? {
        guard let markdown else { return nil }
        var limitedTexts: [String] = []
        for case .limitedText(_, let text, _) in blocks {
            limitedTexts.append(text)
        }
        if !limitedTexts.isEmpty {
            // A cut user message's document is parsed from its shown part (#1043): it fits only
            // a sole text that is that same shown part.
            guard limitedTexts.count == 1,
                  !blocks.contains(where: { $0.textContent != nil }),
                  MessageTextLimit.cut(message.text)?.visibleText == limitedTexts[0]
            else { return nil }
            return markdown
        }
        let texts = blocks.compactMap { $0.textContent?.text }
        guard texts.count == 1, let text = texts.first else { return markdown }
        return isCollapsedAwayFromMessageText(message: message, soleText: text) ? nil : markdown
    }

    static func isCollapsedAwayFromMessageText(message: Message, soleText: String) -> Bool {
        message.role == .user && soleText != message.text
    }

    /// Oldest-to-newest by `time.created`, without moving a user the store already
    /// placed before an assistant (v2 inbox user rows can be persisted after the reply starts).
    private static func linkChildSessions(
        _ displayMessages: [DisplayMessage],
        children: [SessionChatChildSessionCandidate]
    ) -> [DisplayMessage] {
        let linked = SessionChatChildSessionLinker.link(displayMessages.map(\.message), children: children)
        return zip(displayMessages, linked).map { display, message in
            guard message != display.message else { return display }
            return display.replacingMessage(message)
        }
    }

    static func orderedDisplayMessages(_ displayMessages: [DisplayMessage]) -> [DisplayMessage] {
        let inputIndex = Dictionary(
            displayMessages.enumerated().map { ($0.element.id, $0.offset) },
            uniquingKeysWith: { _, latest in latest }
        )
        let sorted =
            displayMessages
                .enumerated()
                .sorted { left, right in
                    let leftTime = left.element.message.sentAtEpochMs
                    let rightTime = right.element.message.sentAtEpochMs
                    if let leftTime, let rightTime {
                        if leftTime != rightTime { return leftTime < rightTime }
                        return left.element.message.id < right.element.message.id
                    }
                    return left.offset < right.offset
                }
                .map(\.element)

        // A user moves in front of the first earlier assistant the store placed after it. That
        // assistant always has a higher input position than every assistant before it, so only
        // those "leaders" are searched. This runs on every frame: one pass, not one per assistant.
        let inputs = sorted.map { inputIndex[$0.id] ?? .max }
        var leaders: [(input: Int, position: Int)] = []
        var displaced: [Int: [Int]] = [:]
        var moved = [Bool](repeating: false, count: sorted.count)
        for position in sorted.indices {
            let input = inputs[position]
            switch sorted[position].message.role {
            case .assistant:
                if leaders.last.map({ input > $0.input }) ?? true {
                    leaders.append((input, position))
                }
            case .user:
                var low = 0
                var high = leaders.count
                while low < high {
                    let middle = (low + high) / 2
                    if leaders[middle].input > input {
                        high = middle
                    } else {
                        low = middle + 1
                    }
                }
                guard low < leaders.count else { continue }
                displaced[leaders[low].position, default: []].append(position)
                moved[position] = true
            default:
                continue
            }
        }
        guard !displaced.isEmpty else { return sorted }

        var ordered: [DisplayMessage] = []
        ordered.reserveCapacity(sorted.count)
        for position in sorted.indices where !moved[position] {
            if let users = displaced[position] {
                for user in users.sorted(by: { inputs[$0] < inputs[$1] }) {
                    ordered.append(sorted[user])
                }
            }
            ordered.append(sorted[position])
        }
        return ordered
    }
}
