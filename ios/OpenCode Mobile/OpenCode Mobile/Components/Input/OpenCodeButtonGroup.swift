import DesignSystemKit
import SwiftUI

/// One segment of an `OpenCodeButtonGroup`.
struct OpenCodeButtonGroupItem: Identifiable {
    enum Variant: Equatable {
        /// A short word, such as Edit or Done.
        case text(OpenCodeText)
        /// A catalog icon, such as Close. Needs an accessibility label.
        case icon(OpenCodeIcon)
    }

    enum State: Equatable {
        case normal
        /// The mode this item toggles is on (Done while editing): accent label.
        case active
        /// Stays visible at reduced emphasis and ignores taps.
        case disabled
    }

    let id: String
    let variant: Variant
    let accessibilityLabel: OpenCodeText
    let state: State
    let accessibilityIdentifier: String?
    let action: () -> Void

    init(
        id: String,
        variant: Variant,
        accessibilityLabel: OpenCodeText? = nil,
        state: State = .normal,
        accessibilityIdentifier: String? = nil,
        action: @escaping () -> Void
    ) {
        self.id = id
        self.variant = variant
        if let accessibilityLabel {
            self.accessibilityLabel = accessibilityLabel
        } else if case let .text(title) = variant {
            self.accessibilityLabel = title
        } else {
            self.accessibilityLabel = .empty
        }
        self.state = state
        self.accessibilityIdentifier = accessibilityIdentifier
        self.action = action
    }
}

/// Two or more related low-contrast actions joined in one capsule, separated by
/// hairlines, such as a sheet header's Edit | Close. Each segment is its own button
/// for taps, keyboard focus and screen readers. 40 pt tall, matching a medium
/// `OpenCodeButton`.
struct OpenCodeButtonGroup: View {
    let items: [OpenCodeButtonGroupItem]

    @Environment(\.openCodePressedPreview) private var pressedPreview

    var body: some View {
        DSButtonGroup(items.map(\.library), size: .medium, look: .joined)
            .dsKeepsIconSize()
            .openCodeLibraryFixedText()
            .dsPreviewState(pressedPreview.matches() ? .pressed : nil)
            .environment(\.dsFocusHook, .openCode)
            // It answers where it is drawn, as it always has.
            .dsTouchLimit(.zero)
    }
}

private extension OpenCodeButtonGroupItem {
    var library: DSButtonGroupItem {
        let (words, glyph): (String, DSGlyph?) = switch variant {
        case let .text(title): (title.resolved, nil)
        case let .icon(icon): (accessibilityLabel.resolved, icon.libraryGlyph)
        }
        return DSButtonGroupItem(
            words, emphasis: .secondary, words: glyph == nil ? .shown : .hidden, leadingIcon: glyph, isEnabled: state != .disabled,
            isActive: state == .active, accessibilityIdentifier: accessibilityIdentifier, accessibilityLabel: accessibilityLabel.resolved, action: action
        )
    }
}

#Preview("Button group") {
    VStack(alignment: .leading, spacing: 12) {
        OpenCodeButtonGroup(items: [
            OpenCodeButtonGroupItem(id: "edit", variant: .text("Edit"), action: {}),
            OpenCodeButtonGroupItem(id: "close", variant: .icon(.close), accessibilityLabel: "Close", action: {}),
        ])
        OpenCodeButtonGroup(items: [
            OpenCodeButtonGroupItem(id: "done", variant: .text("Done"), state: .active, action: {}),
            OpenCodeButtonGroupItem(id: "close", variant: .icon(.close), accessibilityLabel: "Close", action: {}),
        ])
        OpenCodeButtonGroup(items: [
            OpenCodeButtonGroupItem(id: "edit", variant: .text("Edit"), state: .disabled, action: {}),
            OpenCodeButtonGroupItem(id: "close", variant: .icon(.close), accessibilityLabel: "Close", action: {}),
        ])
    }
    .padding()
    .openCodeTheme()
}
