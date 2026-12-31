import DesignSystemKit
import SwiftUI

enum OpenCodeInlineNoticeTone {
    case neutral
    case error
}

enum OpenCodeInlineNoticeVariant {
    /// One line of type, no fill.
    case plain
    /// Padded tonal fill for a banner.
    case banner
}

struct OpenCodeInlineNoticeAction {
    let title: OpenCodeText
    let action: () -> Void

    init(title: OpenCodeText, action: @escaping () -> Void) {
        precondition(!title.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.title = title
        self.action = action
    }
}

/// Tonal inline message. An optional trailing action sits on the same row.
struct OpenCodeInlineNotice: View {
    let message: OpenCodeText
    var tone: OpenCodeInlineNoticeTone
    var variant: OpenCodeInlineNoticeVariant
    var action: OpenCodeInlineNoticeAction?

    init(
        message: OpenCodeText,
        tone: OpenCodeInlineNoticeTone = .neutral,
        variant: OpenCodeInlineNoticeVariant = .plain,
        action: OpenCodeInlineNoticeAction? = nil
    ) {
        precondition(!message.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.message = message
        self.tone = tone
        self.variant = variant
        self.action = action
    }

    var body: some View {
        DSInlineNotice(body: message.resolved, tone: tone == .error ? .danger : .neutral, emphasis: variant == .plain ? .plain : .soft, actionContent: {
            if let action {
                OpenCodeButton(
                    variant: .compactText(title: action.title),
                    contrast: .low,
                    action: action.action
                )
            }
        })
        // Standing content of a screen, not an event: read when a person comes to it, never by itself.
        .environment(\.dsAnnouncesMessages, false)
        .openCodeLibraryFixedText()
    }
}

#Preview("Inline Notice") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeInlineNotice(message: "Selected model is unavailable.")
        OpenCodeInlineNotice(message: "Couldn't prepare diagnostic log for sharing.", tone: .error)
        OpenCodeInlineNotice(
            message: "12 entries dropped under writer pressure.",
            tone: .error,
            variant: .banner
        )
        OpenCodeInlineNotice(
            message: "Refresh failed: offline",
            action: OpenCodeInlineNoticeAction(title: "Retry", action: {})
        )
    }
    .padding()
    .openCodeTheme()
}
