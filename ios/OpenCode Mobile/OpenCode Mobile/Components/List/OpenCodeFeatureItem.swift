import DesignSystemKit
import SwiftUI

/// Treatment of a Feature Item's icon tile.
enum OpenCodeFeatureItemTone: Equatable {
    /// Something added or improved.
    case neutral
    /// Something fixed.
    case success
}

/// Read-only row describing one feature or change: a rounded-square icon
/// tile, a semibold title and a secondary body that wraps. Used by release
/// notes; it carries no tap action and lays out no horizontal inset.
struct OpenCodeFeatureItem: View {
    let icon: OpenCodeIcon
    let title: OpenCodeText
    let bodyText: OpenCodeText
    var tone: OpenCodeFeatureItemTone = .neutral

    init(
        icon: OpenCodeIcon,
        title: OpenCodeText,
        body: OpenCodeText,
        tone: OpenCodeFeatureItemTone = .neutral
    ) {
        self.icon = icon
        self.title = title
        self.bodyText = body
        self.tone = tone
    }

    var body: some View {
        DSFeatureItem(icon.libraryGlyph, title: title.resolved, body: bodyText.resolved, tone: tone == .success ? .success : .neutral)
            .dsKeepsIconSize()
            .openCodeLibraryFixedText()
            .padding(.vertical, 12)
    }
}

#Preview("Feature Item") {
    VStack(spacing: 0) {
        OpenCodeFeatureItem(
            icon: .edit,
            title: .verbatim("Start a session as a draft"),
            body: .verbatim("Write first, then pick the project and worktree.")
        )
        OpenCodeFeatureItem(
            icon: .check,
            title: .verbatim("Steadier reconnects"),
            body: .verbatim("Session Chat picks up where it left off."),
            tone: .success
        )
    }
    .padding()
    .openCodeTheme()
}
