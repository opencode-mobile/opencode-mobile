import Foundation

nonisolated struct DisplayMessage: Sendable {
    let message: Message
    let renderedMarkdown: NativeMarkdownDocument?
    /// True when `renderedMarkdown` is still a structure-only parse (streaming, or
    /// HistoryPlainFirst) waiting for highlight-core colors. Final prepare must not
    /// settle-reuse these.
    let awaitingTextMateUpgrade: Bool
    /// Documents for the text runs of a message that shows more than one text block (text split
    /// by tools, files or thoughts), keyed by block id. `renderedMarkdown` covers a sole text
    /// block only. While the message streams, the run being streamed is left out.
    let textRunMarkdown: [String: TextRunMarkdown]

    nonisolated init(
        message: Message,
        renderedMarkdown: NativeMarkdownDocument? = nil,
        awaitingTextMateUpgrade: Bool = false,
        textRunMarkdown: [String: TextRunMarkdown] = [:]
    ) {
        self.message = message
        self.renderedMarkdown = renderedMarkdown
        self.awaitingTextMateUpgrade = awaitingTextMateUpgrade
        self.textRunMarkdown = textRunMarkdown
    }

    nonisolated var id: String { message.id }
    nonisolated var text: String { message.text }
    nonisolated var isStreaming: Bool {
        message.parts.contains { part in
            if case .text(let textPart) = part {
                return textPart.isStreaming
            }
            return false
        }
    }

    /// The same prepared documents on an updated message.
    nonisolated func replacingMessage(_ message: Message) -> DisplayMessage {
        DisplayMessage(
            message: message,
            renderedMarkdown: renderedMarkdown,
            awaitingTextMateUpgrade: awaitingTextMateUpgrade,
            textRunMarkdown: textRunMarkdown
        )
    }
}

/// One text run's document and the text it was parsed from.
nonisolated struct TextRunMarkdown: Sendable {
    let revision: ContentRevision
    let document: NativeMarkdownDocument
    /// False while the document still waits for code colors (structure only).
    let settled: Bool

    nonisolated init(plain: String, document: NativeMarkdownDocument, settled: Bool) {
        self.revision = ContentRevision.of(plain)
        self.document = document
        self.settled = settled
    }

    nonisolated func matches(_ plain: String) -> Bool {
        revision == ContentRevision.of(plain)
    }
}
