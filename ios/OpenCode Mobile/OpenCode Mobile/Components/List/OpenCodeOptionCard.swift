import DesignSystemKit
import SwiftUI

/// Picture on the trailing side of an `OpenCodeOptionCard`. Decorative.
enum OpenCodeOptionCardPreview: Hashable {
    case none
    case illustration(OpenCodeSkeletonIllustrationTopic)
}

private let optionCardPreviewWidth: CGFloat = 92
private let optionCardPreviewHeight: CGFloat = 56
private let optionCardPreviewCornerRadius: CGFloat = 10
private let optionCardSubtitleMaxLines = 3

/// One choice in a single-choice list whose options each carry a short
/// description and a preview: a bordered card with a radio, title, optional
/// tag, subtitle, and a trailing preview.
struct OpenCodeOptionCard: View {
    let title: OpenCodeText
    let subtitle: OpenCodeText?
    let tag: OpenCodeText?
    let tagTone: OpenCodeTagTone
    let preview: OpenCodeOptionCardPreview
    let selected: Bool
    let enabled: Bool
    let action: () -> Void
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        title: OpenCodeText,
        subtitle: OpenCodeText? = nil,
        tag: OpenCodeText? = nil,
        tagTone: OpenCodeTagTone = .neutral,
        preview: OpenCodeOptionCardPreview = .none,
        selected: Bool,
        enabled: Bool = true,
        action: @escaping () -> Void
    ) {
        precondition(!title.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.title = title
        self.subtitle = subtitle
        self.tag = tag
        self.tagTone = tagTone
        self.preview = preview
        self.selected = selected
        self.enabled = enabled
        self.action = action
    }

    var body: some View {
        DSSelectableCard(
            title.resolved,
            body: shown(subtitle),
            tag: shown(tag),
            tagTone: tagTone.library,
            bodyMaxLines: optionCardSubtitleMaxLines,
            isSelected: selected,
            look: .own("opencode.option"),
            accessibilityLabel: [shown(title), shown(subtitle), shown(tag)].compactMap(\.self).joined(separator: ", "),
            action: action,
            preview: { if preview != .none { previewView } }
        )
        .dsKeepsIconSize()
        .openCodeLibraryFixedText()
        .environment(\.dsFocusHook, .openCode)
        .dsPreviewState(enabled && pressedPreview.matches() ? .pressed : nil)
        .disabled(!enabled)
    }

    private func shown(_ text: OpenCodeText?) -> String? {
        guard let text, !text.isEmpty else { return nil }
        return text.resolved
    }

    @ViewBuilder
    private var previewView: some View {
        switch preview {
        case .none:
            EmptyView()
        case let .illustration(topic):
            let previewShape = RoundedRectangle(cornerRadius: optionCardPreviewCornerRadius, style: .continuous)
            OpenCodeSkeletonIllustration(topic: topic)
                .padding(.top, 4)
                .frame(width: optionCardPreviewWidth, height: optionCardPreviewHeight)
                .background(OpenCodeColors.surfaceRaisedBase)
                .clipShape(previewShape)
                .overlay { previewShape.strokeBorder(OpenCodeColors.borderWeakBase, lineWidth: 1) }
                .accessibilityHidden(true)
        }
    }
}

#Preview("Option Card") {
    VStack(spacing: 8) {
        OpenCodeOptionCard(
            title: "Activity Card",
            subtitle: "Running steps on one live card that folds into a summary",
            tag: "Recommended",
            tagTone: .accent,
            preview: .illustration(.timelineActivityCard),
            selected: true,
            action: {}
        )
        OpenCodeOptionCard(
            title: "Standard",
            subtitle: "Tool cards and groups between the agent's messages",
            tag: "Current",
            preview: .illustration(.timelineStandard),
            selected: false,
            action: {}
        )
        OpenCodeOptionCard(title: "Unavailable", subtitle: "Disabled option", selected: false, enabled: false, action: {})
    }
    .padding()
    .openCodeTheme()
}
