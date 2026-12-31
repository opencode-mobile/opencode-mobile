import DesignSystemKit
import SwiftUI

enum OpenCodeTagSize {
    /// Standalone label, such as the onboarding "Unofficial" tag.
    case regular
    /// Inline metadata next to a title, such as a folder's "git" tag.
    case small
}

enum OpenCodeTagTone {
    /// Quiet surface label.
    case neutral
    /// Interactive tint, for a label that should stand out, such as "Recommended".
    case accent
    /// Waiting on the user, such as a paused goal.
    case warning
    /// Done, such as a met goal.
    case success

    var library: DSTag.Tone {
        switch self {
        case .neutral: .neutral
        case .accent: .accent
        case .warning: .warning
        case .success: .success
        }
    }
}

/// Static capsule label.
struct OpenCodeTag: View {
    let title: OpenCodeText
    let size: OpenCodeTagSize
    let tone: OpenCodeTagTone

    init(_ title: OpenCodeText, size: OpenCodeTagSize = .regular, tone: OpenCodeTagTone = .neutral) {
        precondition(!title.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.title = title
        self.size = size
        self.tone = tone
    }

    var body: some View {
        switch size {
        case .regular: DSTag(title.resolved, tone: tone.library, isReadAsText: true)
        // Never cut: the title beside it gives way.
        case .small: DSTag(title.resolved, tone: tone.library, size: .small, maxLines: 1, isReadAsText: true).fixedSize()
        }
    }
}

#Preview("Tag") {
    VStack(spacing: 12) {
        OpenCodeTag("Unofficial")
        OpenCodeTag("git", size: .small)
        OpenCodeTag("Recommended", tone: .accent)
        OpenCodeTag("Recommended", size: .small, tone: .accent)
        OpenCodeTag("Paused", size: .small, tone: .warning)
        OpenCodeTag("Met", size: .small, tone: .success)
    }
    .padding()
    .openCodeTheme()
}
