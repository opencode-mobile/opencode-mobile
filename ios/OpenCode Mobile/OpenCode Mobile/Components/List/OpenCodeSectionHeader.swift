import SwiftUI

private let sectionHeaderInsetStandard: CGFloat = 16
private let sectionHeaderTopPadding: CGFloat = 16
private let sectionHeaderBottomPadding: CGFloat = 4
private let sectionHeaderTrailingSpacing: CGFloat = 8
private let sectionHeaderLabelTracking: CGFloat = 0.5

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
        HStack(alignment: .firstTextBaseline, spacing: sectionHeaderTrailingSpacing) {
            leading
                .frame(maxWidth: .infinity, alignment: .leading)
            trailingView
        }
        .padding(.horizontal, horizontalInset)
        .padding(.top, sectionHeaderTopPadding)
        .padding(.bottom, sectionHeaderBottomPadding)
        .accessibilityElement(children: accessibilityChildren)
        .accessibilityLabel(accessibilityLabel)
    }

    @ViewBuilder
    private var leading: some View {
        if let value {
            Button(action: value.action) {
                (titleRun + Text(verbatim: " · ").foregroundStyle(OpenCodeColors.textBase)
                    + Text(verbatim: value.text).foregroundStyle(OpenCodeColors.interactive))
                    .openCodeFont(.caption, weight: .semibold)
                    .tracking(sectionHeaderLabelTracking)
                    .lineLimit(1)
                    .contentShape(Rectangle())
            }
            .buttonStyle(OpenCodeSubtleControlPressStyle(shape: RoundedRectangle(cornerRadius: OpenCodeRadius.small)))
            .accessibilityLabel(openCode: value.accessibilityLabel)
            .openCodeKeyboardFocusable(.roundedRectangle(cornerRadius: OpenCodeRadius.small), activate: value.action)
        } else {
            titleText
        }
    }

    /// The title as a run of text, so a value can follow it on the same line.
    private var titleRun: Text {
        switch variant {
        case .label:
            Text(verbatim: title.resolved.uppercased()).foregroundStyle(OpenCodeColors.textBase)
        case .plain:
            Text(openCode: title).foregroundStyle(OpenCodeColors.textBase)
        }
    }

    @ViewBuilder
    private var titleText: some View {
        switch variant {
        case .label:
            Text(verbatim: title.resolved.uppercased())
                .openCodeFont(.caption, weight: .semibold)
                .foregroundStyle(OpenCodeColors.textBase)
                .tracking(sectionHeaderLabelTracking)
                .lineLimit(1)
        case .plain:
            Text(openCode: title)
                .openCodeFont(.caption)
                .foregroundStyle(OpenCodeColors.textBase)
                .lineLimit(1)
                .truncationMode(.middle)
        }
    }

    @ViewBuilder
    private var trailingView: some View {
        switch trailing {
        case let .count(count):
            Text("\(count)")
                .openCodeFont(.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .monospacedDigit()
        case let .detail(text):
            Text(openCode: text)
                .openCodeFont(.caption)
                .foregroundStyle(OpenCodeColors.textWeak)
                .monospacedDigit()
                .lineLimit(1)
        case let .action(label, action):
            Button(action: action) {
                Text(openCode: label)
                    .openCodeFont(.caption, weight: .medium)
                    .foregroundStyle(OpenCodeColors.interactive)
            }
            .buttonStyle(.plain)
            .accessibilityLabel(openCode: label)
            .openCodeKeyboardFocusable(.roundedRectangle(cornerRadius: OpenCodeRadius.small), activate: action)
        case nil:
            EmptyView()
        }
    }

    private var horizontalInset: CGFloat {
        switch inset {
        case .standard: sectionHeaderInsetStandard
        case .flush: 0
        }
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
