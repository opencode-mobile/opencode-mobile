import DesignSystemKit
import SwiftUI

struct OpenCodeEmptyStateAction {
    let title: OpenCodeText
    let action: () -> Void
}

struct OpenCodeEmptyState: View {
    var title: OpenCodeText
    var message: OpenCodeText
    var icon: OpenCodeIcon?
    var primaryAction: OpenCodeEmptyStateAction?
    var secondaryAction: OpenCodeEmptyStateAction?
    /// Full-page hosts center in the available height. Sheets pass false so the block stays with the content.
    var fillsAvailableSpace: Bool

    init(
        title: OpenCodeText,
        message: OpenCodeText,
        icon: OpenCodeIcon? = nil,
        fillsAvailableSpace: Bool = true,
        primaryAction: OpenCodeEmptyStateAction? = nil,
        secondaryAction: OpenCodeEmptyStateAction? = nil
    ) {
        precondition(!title.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        precondition(!message.resolved.trimmingCharacters(in: .whitespacesAndNewlines).isEmpty)
        self.title = title
        self.message = message
        self.icon = icon
        self.fillsAvailableSpace = fillsAvailableSpace
        self.primaryAction = primaryAction
        self.secondaryAction = secondaryAction
    }

    var body: some View {
        DSEmptyState(
            title: title.resolved,
            body: message.resolved,
            glyph: icon?.libraryGlyph,
            showsGlyph: icon != nil,
            titleIsHeading: false,
            actionContent: { if let primaryAction { button(primaryAction) } },
            secondaryActionContent: { if let secondaryAction { button(secondaryAction) } }
        )
        .openCodeLibraryFixedText()
        .frame(maxWidth: .infinity, maxHeight: fillsAvailableSpace ? .infinity : nil)
    }

    private func button(_ action: OpenCodeEmptyStateAction) -> some View {
        OpenCodeButton(variant: .fullWidthText(title: action.title), action: action.action)
    }
}

#Preview("Empty State") {
    OpenCodeEmptyState(
        title: "No projects yet",
        message: "Tap the Add project icon below to choose a folder on your server.",
        icon: .createNewFolder
    )
    .frame(height: 320)
    .openCodeTheme()
}
