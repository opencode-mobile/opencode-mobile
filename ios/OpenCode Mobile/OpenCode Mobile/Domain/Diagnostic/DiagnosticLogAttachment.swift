import Foundation

enum DiagnosticLogAttachment {
    static let filename = "opencode-diagnostic-logs.jsonl"
    static let mime = "text/plain"

    /// Masked like the Settings export; `redactor` knows the active profile.
    static func make(from buffer: DiagnosticLogBuffer = .shared, redactor: FeedbackLogRedactor) throws -> Attachment {
        try AttachmentLoader().load(
            data: try buffer.exportJSONL(message: redactor.redact),
            filename: filename,
            declaredMime: mime
        )
    }
}
