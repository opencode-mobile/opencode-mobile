import DesignSystemKit
import SwiftUI

/// How the title text is treated.
enum OpenCodeSectionHeaderVariant {
    /// Short group label rendered uppercase with semibold caption weight (`SERVER`, `RECENT`).
    case label
    /// Free text kept as written and truncated to one line (a directory path, a summary line).
    case plain
}

/// Optional content on the trailing edge of the header.
enum OpenCodeSectionHeaderTrailing {
    /// Quiet item count for the group below.
    case count(Int)
    /// Quiet trailing detail, such as how much of the group below is on.
    case detail(OpenCodeText)
    /// Compact text action scoped to the group below.
    case action(OpenCodeText, () -> Void)
}

/// Horizontal inset relative to the container edge.
enum OpenCodeSectionHeaderInset {
    /// Aligns with `OpenCodeListItem` text (16pt).
    case standard
    /// No horizontal inset; the container already positions the header.
    case flush
}

/// A value shown after the title, such as the Recent window (`RECENT · 24h`), that opens its
/// setting when the title is tapped.
struct OpenCodeSectionHeaderValue {
    /// Short value after the title, kept as written and tinted interactive.
    let text: String
    /// What VoiceOver reads for the title and value, such as "Recent, Recent window: 24 hours".
    let accessibilityLabel: OpenCodeText
    let action: () -> Void
}

/// Caption-level title above a group of rows or a region, with an optional trailing count or action,
/// and an optional tappable value after the title.
struct OpenCodeSectionHeader: View {
    let title: OpenCodeText
    var variant: OpenCodeSectionHeaderVariant = .label
    var value: OpenCodeSectionHeaderValue? = nil
    var trailing: OpenCodeSectionHeaderTrailing? = nil
    var inset: OpenCodeSectionHeaderInset = .standard
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        title: OpenCodeText,
        variant: OpenCodeSectionHeaderVariant = .label,
        value: OpenCodeSectionHeaderValue? = nil,
        trailing: OpenCodeSectionHeaderTrailing? = nil,
        inset: OpenCodeSectionHeaderInset = .standard
    ) {
        self.title = title
        self.variant = variant
        self.value = value
        self.trailing = trailing
        self.inset = inset
    }

    var body: some View {
        DSSectionHeader(
            variant == .label ? title.resolved.uppercased() : title.resolved,
            emphasis: variant == .label ? .default : .quiet,
            inset: inset == .standard ? .page : .none,
            value: value?.text,
            detail: detail,
            maxLines: 1,
            titleCut: variant == .label ? .end : .middle,
            accessibilityLabel: value?.accessibilityLabel.resolved ?? (variant == .label ? title.resolved.uppercased() : title.resolved),
            action: linkLabel == nil ? .none : .link,
            actionContent: linkLabel ?? "",
            actionIsButton: true,
            titleIsHeading: false,
            pressable: value?.action,
            onAction: { if case let .action(_, action) = trailing { action() } }
        )
        .dsPreviewState(pressedPreview.matches() ? .pressed : nil)
        // Rows and chips lie right under it.
        .dsTouchLimit(.zero)
        .environment(\.dsFocusHook, .openCode)
        .accessibilityElement(children: accessibilityChildren)
        .accessibilityLabel(accessibilityLabel)
    }

    private var detail: String? {
        switch trailing {
        case let .count(count): "\(count)"
        case let .detail(text): text.resolved
        case .action, nil: nil
        }
    }

    private var linkLabel: String? {
        if case let .action(label, _) = trailing { label.resolved } else { nil }
    }

    private var accessibilityChildren: AccessibilityChildBehavior {
        if value != nil { return .contain }
        if case .action = trailing { return .contain }
        return .ignore
    }

    private var accessibilityLabel: String {
        if case let .count(count) = trailing {
            let items = String(localized: LocalizedStringResource(
                "component.section_header.item_count",
                defaultValue: "\(count) items"
            ))
            return "\(title.resolved), \(items)"
        }
        if case let .detail(text) = trailing {
            return "\(title.resolved), \(text.resolved)"
        }
        return title.resolved
    }
}

#Preview("Section Header") {
    VStack(spacing: 0) {
        OpenCodeSectionHeader(title: "Server")
        OpenCodeSectionHeader(title: "Sources/App/Features", variant: .plain, trailing: .count(3))
        OpenCodeSectionHeader(title: "3 waiting", variant: .plain, trailing: .action("Clear all", {}))
        OpenCodeSectionHeader(title: "Context breakdown", inset: .flush)
        OpenCodeSectionHeader(title: "Anthropic", trailing: .detail("5 of 7"))
    }
    .padding()
    .openCodeTheme()
}
