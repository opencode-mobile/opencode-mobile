import DesignSystemKit
import SwiftUI

/// Semantic tone for the corner badge on an action tile.
enum OpenCodeActionTileBadgeTone: Equatable {
    case success
    case warning
    case error
    case neutral
}

/// Corner status badge for `OpenCodeActionTile`: a dot when `count` is nil,
/// otherwise a small count pill. Tone conveys health, never raw colour.
struct OpenCodeActionTileBadge: Equatable {
    let tone: OpenCodeActionTileBadgeTone
    let count: Int?

    init(tone: OpenCodeActionTileBadgeTone, count: Int? = nil) {
        self.tone = tone
        self.count = count
    }
}

struct OpenCodeActionTile: View {
    let icon: OpenCodeIcon
    let label: OpenCodeText
    let accessibilityLabel: OpenCodeText
    let enabled: Bool
    let badge: OpenCodeActionTileBadge?
    let action: () -> Void
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        icon: OpenCodeIcon,
        label: OpenCodeText,
        accessibilityLabel: OpenCodeText? = nil,
        enabled: Bool = true,
        badge: OpenCodeActionTileBadge? = nil,
        action: @escaping () -> Void
    ) {
        self.icon = icon
        self.label = label
        self.accessibilityLabel = accessibilityLabel ?? label
        self.enabled = enabled
        self.badge = badge
        self.action = action
    }

    var body: some View {
        DSActionTile(
            icon.libraryGlyph,
            label: label.resolved,
            labelMaxLines: 1,
            accessibilityLabel: accessibilityLabel.resolved,
            action: action,
            badge: { if let badge { OpenCodeActionTileBadgeView(badge: badge) } }
        )
        .dsKeepsIconSize()
        .openCodeLibraryFixedText()
        .environment(\.dsFocusHook, .openCode)
        .dsPreviewState(enabled && pressedPreview.matches() ? .pressed : nil)
        .disabled(!enabled)
    }
}

private struct OpenCodeActionTileBadgeView: View {
    let badge: OpenCodeActionTileBadge

    var body: some View {
        if let count = badge.count {
            Text(count > 99 ? "99+" : String(count))
                .font(.system(size: 11, weight: .semibold))
                .foregroundStyle(OpenCodeColors.surfaceBase)
                .padding(.horizontal, 5)
                .frame(minWidth: Self.countHeight, minHeight: Self.countHeight)
                .background(Capsule().fill(color))
        } else {
            Circle()
                .fill(color)
                .frame(width: Self.dotSize, height: Self.dotSize)
        }
    }

    private var color: Color {
        switch badge.tone {
        case .success: OpenCodeColors.success
        case .warning: OpenCodeColors.warning
        case .error: OpenCodeColors.error
        case .neutral: OpenCodeColors.textWeak
        }
    }

    private static let dotSize: CGFloat = 10
    private static let countHeight: CGFloat = 18
}

#Preview("Enabled") {
    OpenCodeActionTile(icon: .add, label: "New", action: {})
        .frame(width: 170)
        .padding()
        .openCodeTheme()
}

#Preview("Badge") {
    HStack(spacing: 10) {
        OpenCodeActionTile(icon: .plug, label: "MCP servers", badge: OpenCodeActionTileBadge(tone: .success), action: {})
        OpenCodeActionTile(icon: .plug, label: "MCP servers", badge: OpenCodeActionTileBadge(tone: .error, count: 2), action: {})
    }
    .frame(width: 350)
    .padding()
    .openCodeTheme()
}

#Preview("Disabled") {
    OpenCodeActionTile(icon: .add, label: "New", enabled: false, action: {})
        .frame(width: 170)
        .padding()
        .openCodeTheme()
}

#Preview("Dark") {
    OpenCodeActionTile(icon: .add, label: "New", action: {})
        .frame(width: 170)
        .padding()
        .openCodeTheme()
        .preferredColorScheme(.dark)
}
