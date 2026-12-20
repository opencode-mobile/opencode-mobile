import Foundation
import OSLog

/// Dual-writes redacted diagnostic lines to `DiagnosticLogBuffer` and `OSLog`.
public nonisolated enum DiagnosticLog {
    private static let subsystem = "dev.opencode.mobile"

    public static func debug(_ area: DiagnosticLogArea, _ message: String) {
        write(area: area, level: .debug, message: message)
    }

    public static func info(_ area: DiagnosticLogArea, _ message: String) {
        write(area: area, level: .info, message: message)
    }

    public static func warning(_ area: DiagnosticLogArea, _ message: String, error: Error? = nil) {
        write(area: area, level: .warning, message: message, error: error)
    }

    public static func error(_ area: DiagnosticLogArea, _ message: String, error: Error? = nil) {
        write(area: area, level: .error, message: message, error: error)
    }

    private static func write(
        area: DiagnosticLogArea,
        level: DiagnosticLogLevel,
        message: String,
        error: Error? = nil
    ) {
        let composed = DiagnosticLogCause.appendTo(message, error: error)
        let logger = Logger(subsystem: subsystem, category: area.rawValue)
        if level == .debug {
            // Debug lines never reach the buffer, and the unified log builds the interpolation
            // only when debug logging is enabled, so a disabled debug line costs no redaction.
            logger.debug("\(DiagnosticLogRedactor.redact(composed), privacy: .public)")
            return
        }
        // Redacted once here for both sinks; the buffer stores it as is.
        let redacted = DiagnosticLogRedactor.redact(composed)
        DiagnosticLogBuffer.shared.append(area: area, level: level, redactedMessage: redacted)
        switch level {
        case .debug:
            break
        case .info:
            logger.info("\(redacted, privacy: .public)")
        case .warning:
            logger.warning("\(redacted, privacy: .public)")
        case .error:
            logger.error("\(redacted, privacy: .public)")
        }
    }
}
