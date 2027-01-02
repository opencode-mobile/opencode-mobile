import DesignSystemKit
import SwiftUI

/// A compact text button joined to a narrow ▾ half that opens a menu of related
/// actions, such as the permission prompt's Deny. The label half runs `action`; the
/// ▾ half, a long-press or right-click on the label half, and the label half's
/// accessibility action named `menuAccessibilityLabel` all run `menuAction`.
///
/// Both halves match `OpenCodeButton`'s `.compactText` (height, fill, type, press);
/// the outer corners are a compact button's and the joined corners are small.
/// For keyboard focus each half is its own control; a focus key set on the split
/// button names the label half.
struct OpenCodeSplitButton: View {
    let title: OpenCodeText
    let menuAccessibilityLabel: OpenCodeText
    let enabled: Bool
    let contrast: OpenCodeButtonContrast
    /// A spinner stands for the label while the answer is sent.
    let isLoading: Bool
    let action: () -> Void
    let menuAction: () -> Void

    @State private var width: CGFloat = 0
    /// Of the menu half, which a full action row makes narrower.
    @State private var menuWidth: CGFloat = 44
    @Environment(\.layoutDirection) private var layoutDirection
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        title: OpenCodeText,
        menuAccessibilityLabel: OpenCodeText,
        enabled: Bool = true,
        contrast: OpenCodeButtonContrast = .high,
        isLoading: Bool = false,
        action: @escaping () -> Void,
        menuAction: @escaping () -> Void
    ) {
        self.title = title
        self.menuAccessibilityLabel = menuAccessibilityLabel
        self.enabled = enabled
        self.contrast = contrast
        self.isLoading = isLoading
        self.action = action
        self.menuAction = menuAction
    }

    var body: some View {
        DSSplitButton(
            title.resolved, emphasis: contrast.splitEmphasis, size: .medium, maxLines: 1, opensWhenHeld: true, menuGlyph: OpenCodeIcon.keyboardArrowDown.libraryGlyph,
            menuAccessibilityLabel: menuAccessibilityLabel.resolved, isLoading: isLoading, isMenuOpen: Binding(get: { false }, set: { _ in menuAction() }), action: action
        )
        .dsKeepsIconSize()
        .openCodeLibraryFixedText()
        .dsPreviewState(!enabled || pressedPreview == .none ? nil : .pressed)
        .environment(\.dsPreviewHalf, pressedPreview.matches("label") == pressedPreview.matches("menu") ? nil : pressedPreview.matches("menu") ? .menu : .main)
        .environment(\.dsFocusHook, .openCode)
        .environment(\.dsSplitMenuWidth, $menuWidth)
        .disabled(!enabled)
        .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { width = $0 }
        // Right-click on the label half opens what a long-press opens.
        .openCodeSecondaryClick(at: enabled ? { if isOnLabel($0.x) { menuAction() } } : nil)
    }

    private func isOnLabel(_ x: CGFloat) -> Bool {
        layoutDirection == .rightToLeft ? x > menuWidth : x < width - menuWidth
    }
}

private extension OpenCodeButtonContrast {
    var splitEmphasis: DSSplitButton.Emphasis {
        switch self {
        case .high: .primary
        case .accent: .accent
        case .low, .subtle, .text, .destructive: .secondary
        }
    }
}

#Preview("Split button") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeSplitButton(
            title: "Deny",
            menuAccessibilityLabel: "More ways to deny",
            contrast: .low,
            action: {},
            menuAction: {}
        )
        OpenCodeSplitButton(
            title: "Deny",
            menuAccessibilityLabel: "More ways to deny",
            enabled: false,
            contrast: .low,
            action: {},
            menuAction: {}
        )
        OpenCodeSplitButton(
            title: "Run",
            menuAccessibilityLabel: "More run options",
            action: {},
            menuAction: {}
        )
    }
    .padding()
    .openCodeTheme()
}
