import DesignSystemKit
import SwiftUI

enum OpenCodeActionPillVariant: CaseIterable {
    case scrollToEnd
}

struct OpenCodeActionPill: View {
    let variant: OpenCodeActionPillVariant
    let enabled: Bool
    let action: () -> Void
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        variant: OpenCodeActionPillVariant,
        enabled: Bool = true,
        action: @escaping () -> Void
    ) {
        self.variant = variant
        self.enabled = enabled
        self.action = action
    }

    var body: some View {
        DSFloatingActionButton(icon.libraryGlyph, labelContent: label, size: .small, label: .extended, look: .quiet, action: action)
            .dsKeepsIconSize()
            .openCodeLibraryFixedText()
            .dsPreviewState(pressedPreview.matches() ? .pressed : nil)
            // It floats over the chat, which takes the touches round it.
            .dsTouchLimit(.zero)
            .environment(\.dsFocusHook, .openCode)
            .disabled(!enabled)
    }

    private var label: String {
        switch variant {
        case .scrollToEnd:
            String(localized: "session_chat.navigation.scroll_to_end", defaultValue: "Scroll to end")
        }
    }

    private var icon: OpenCodeIcon {
        switch variant {
        case .scrollToEnd:
            .arrowDownward
        }
    }
}

#Preview("Scroll to end") {
    OpenCodeActionPill(variant: .scrollToEnd, action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Disabled") {
    OpenCodeActionPill(variant: .scrollToEnd, enabled: false, action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Dark") {
    OpenCodeActionPill(variant: .scrollToEnd, action: {})
        .padding()
        .openCodeTheme()
        .preferredColorScheme(.dark)
}
