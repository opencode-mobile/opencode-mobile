import DesignSystemKit
import SwiftUI

enum OpenCodeButtonVariant {
    case fullWidthText(title: OpenCodeText)
    case compactText(title: OpenCodeText)
    /// Fully rounded ends, hugging its label (at least 96 pt wide). The label stays on one
    /// line at any text size: it shrinks first, then truncates. `fillsWidth` stretches it
    /// across the room its row offers, as the trailing action of a row of round buttons.
    case pillText(title: OpenCodeText, fillsWidth: Bool = false)
    case link(title: OpenCodeText)
    case iconSquare(OpenCodeIcon, accessibilityLabel: OpenCodeText?)
    case iconCircle(OpenCodeIcon, accessibilityLabel: OpenCodeText?)
    /// The glyph text is shown verbatim (a symbol such as "/", not a word).
    case iconCircleText(String, accessibilityLabel: OpenCodeText?)
}

enum OpenCodeButtonContrast {
    case high
    case low
    /// Soft ink well with no hairline, for controls on floating glass chrome
    /// (composer, docks). Matches `openCodeSubtleControlChrome`.
    case subtle
    /// Text only: no fill and no hairline, secondary ink, the same height as other
    /// buttons. The quiet way out next to a primary action (Close while waiting).
    case text
    case accent
    case destructive
}

enum OpenCodeButtonSize {
    case large
    case medium
}

struct OpenCodeButton: View {
    let variant: OpenCodeButtonVariant
    let size: OpenCodeButtonSize
    let enabled: Bool
    let contrast: OpenCodeButtonContrast
    /// A spinner stands for the label of a text button, which keeps its width.
    let isLoading: Bool
    let action: () -> Void
    let longPress: (() -> Void)?
    @Environment(\.openCodePressedPreview) private var pressedPreview

    init(
        variant: OpenCodeButtonVariant,
        size: OpenCodeButtonSize = .medium,
        enabled: Bool = true,
        contrast: OpenCodeButtonContrast = .high,
        isLoading: Bool = false,
        longPress: (() -> Void)? = nil,
        action: @escaping () -> Void
    ) {
        self.variant = variant
        self.size = size
        self.enabled = enabled
        self.contrast = contrast
        self.isLoading = isLoading
        self.longPress = longPress
        self.action = action
    }

    var body: some View {
        sized
            .dsPreviewState(enabled && pressedPreview.matches("whole") ? .pressed : nil)
            .environment(\.dsFocusHook, .openCode)
            .disabled(!enabled)
            // Right-click opens what a long-press opens.
            .openCodeSecondaryClick(enabled ? longPress : nil)
    }

    /// Words grow with the text size. A button that is a glyph keeps its size: several stand in a row, and beside words.
    @ViewBuilder
    private var sized: some View {
        switch variant {
        case .iconSquare, .iconCircle, .iconCircleText: control.dsKeepsIconSize().openCodeLibraryFixedText()
        case .fullWidthText, .compactText, .pillText, .link: control
        }
    }

    @ViewBuilder
    private var control: some View {
        switch variant {
        case let .fullWidthText(title): button(title, width: .fill)
        case let .compactText(title): button(title, maxLines: 1)
        case let .pillText(title, fillsWidth):
            button(title, width: fillsWidth ? .fill : .hug, shape: .pill, maxLines: 1, minScale: pillMinimumLabelScale)
        case let .link(title): DSLink(title.resolved, role: .button, look: .strong, action: action)
        case let .iconSquare(icon, label): iconButton(icon, label, shape: .square)
        case let .iconCircle(icon, label): iconButton(icon, label, shape: .circle)
        case let .iconCircleText(letters, label):
            DSIconButton(
                letters: letters, accessibilityLabel: label?.resolved ?? "", emphasis: contrast.iconEmphasis, size: size == .large ? .match : .regular,
                shape: .circle, look: contrast == .subtle ? .quiet : nil, longPress: held, action: action
            )
        }
    }

    private func button(
        _ title: OpenCodeText, width: DSButton.Width = .hug, shape: DSButton.Shape = .auto, maxLines: Int? = nil, minScale: CGFloat = 1
    ) -> some View {
        DSButton(
            title.resolved, emphasis: contrast.emphasis, size: size == .large ? .regular : .medium, width: width, shape: shape, maxLines: maxLines,
            minScale: minScale, look: contrast == .subtle ? .quiet : nil, isLoading: isLoading, longPress: held, action: action
        )
    }

    private func iconButton(_ icon: OpenCodeIcon, _ label: OpenCodeText?, shape: DSIconButton.Shape) -> some View {
        DSIconButton(
            icon.libraryGlyph, accessibilityLabel: label?.resolved ?? "", emphasis: contrast.iconEmphasis, size: size == .large ? .match : .regular,
            shape: shape, look: contrast == .subtle ? .quiet : nil, longPress: held, action: action
        )
    }

    private var held: DSLongPress? { longPress.map { DSLongPress(action: $0) } }
}

/// How far the long label of a pill may shrink before it truncates.
private let pillMinimumLabelScale: CGFloat = 0.7

extension OpenCodeButtonContrast {
    var emphasis: DSButton.Emphasis {
        switch self {
        case .high: .primary
        case .low, .subtle: .secondary
        case .text: .tertiary
        case .accent: .accent
        case .destructive: .danger
        }
    }

    var iconEmphasis: DSIconButton.Emphasis {
        switch self {
        case .high: .primary
        case .low, .subtle: .secondary
        case .text: .tertiary
        case .accent: .accent
        case .destructive: .danger
        }
    }
}

#Preview("Full Width") {
    OpenCodeButton(variant: .fullWidthText(title: "Run"), action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Compact") {
    OpenCodeButton(variant: .compactText(title: "Build"), action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Pill") {
    VStack(spacing: 12) {
        OpenCodeButton(variant: .pillText(title: "Done"), size: .large, action: {})
        HStack(spacing: 8) {
            OpenCodeButton(variant: .iconCircle(.close, accessibilityLabel: "Cancel"), size: .large, contrast: .low, action: {})
            OpenCodeButton(
                variant: .pillText(title: "Ein sehr langer Beschriftungstext zum Einfügen", fillsWidth: true),
                size: .large,
                action: {}
            )
        }
    }
    .padding()
    .openCodeTheme()
}

#Preview("Icon") {
    OpenCodeButton(variant: .iconSquare(.arrowUpward, accessibilityLabel: "Send"), action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Icon Circle") {
    OpenCodeButton(variant: .iconCircle(.arrowUpward, accessibilityLabel: "Send"), action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Icon Circle Text") {
    OpenCodeButton(variant: .iconCircleText("/", accessibilityLabel: "Open commands"), action: {})
        .padding()
        .openCodeTheme()
}

#Preview("Low Contrast") {
    OpenCodeButton(
        variant: .iconCircle(.add, accessibilityLabel: "Attach context"),
        contrast: .low,
        action: {}
    )
    .padding()
    .openCodeTheme()
}

#Preview("Disabled") {
    OpenCodeButton(variant: .fullWidthText(title: "Run"), enabled: false, action: {})
        .padding()
        .openCodeTheme()
}
