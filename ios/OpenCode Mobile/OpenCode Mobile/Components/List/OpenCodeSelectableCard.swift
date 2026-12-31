import DesignSystemKit
import SwiftUI

/// Raised card with a title, blurb, selected check, and a preview slot.
struct OpenCodeSelectableCard<Preview: View>: View {
    let title: OpenCodeText
    let blurb: OpenCodeText
    let selected: Bool
    let action: () -> Void
    private let preview: Preview

    init(
        title: OpenCodeText,
        blurb: OpenCodeText,
        selected: Bool,
        action: @escaping () -> Void,
        @ViewBuilder preview: () -> Preview
    ) {
        precondition(!title.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.title = title
        self.blurb = blurb
        self.selected = selected
        self.action = action
        self.preview = preview()
    }

    var body: some View {
        DSSelectableCard(
            title.resolved, body: blurb.resolved, isSelected: selected, checkAccessibilityLabel: String(localized: "common.selected"), action: action,
            preview: { preview }
        )
        .dsKeepsIconSize()
        .openCodeLibraryFixedText()
        .environment(\.dsFocusHook, .openCode)
    }
}

#Preview("Selectable Card") {
    VStack(spacing: 12) {
        OpenCodeSelectableCard(title: "Porcelain", blurb: "Warm paper and ink.", selected: false, action: {}) {
            Text("Preview")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
        }
        OpenCodeSelectableCard(title: "Porcelain", blurb: "Warm paper and ink.", selected: true, action: {}) {
            Text("Preview")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(OpenCodeColors.textBase)
        }
    }
    .padding()
    .openCodeTheme()
}
