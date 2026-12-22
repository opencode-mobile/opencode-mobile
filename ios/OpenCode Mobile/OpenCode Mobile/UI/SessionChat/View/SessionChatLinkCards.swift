import Foundation

/// The Link Cards a Session Chat message shows: its document's web links when the Link Cards
/// setting is on, none while the reply is still streaming so cards do not jump in mid-answer.
enum SessionChatLinkCards {
    static func links(
        document: NativeMarkdownDocument?,
        enabled: Bool,
        isStreaming: Bool = false
    ) -> [NativeLinkPreview] {
        guard enabled, !isStreaming else { return [] }
        return document?.links ?? []
    }
}
