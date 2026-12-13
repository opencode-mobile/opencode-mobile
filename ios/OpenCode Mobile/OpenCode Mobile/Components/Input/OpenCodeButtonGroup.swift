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

    static let height: CGFloat = 40
    /// Width of an icon segment.
    static let iconSegmentWidth: CGFloat = 40
    static let textHorizontalPadding: CGFloat = 14
    /// Vertical inset of the hairline between segments.
    static let dividerInset: CGFloat = 10

    var body: some View {
        HStack(spacing: 0) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                if index > 0 {
                    Rectangle()
                        .fill(OpenCodeColors.borderWeakerBase)
                        .frame(width: 1)
                        .padding(.vertical, Self.dividerInset)
                        .accessibilityHidden(true)
                }
                OpenCodeButtonGroupSegment(item: item)
            }
        }
        .frame(height: Self.height)
        .background(Capsule().fill(OpenCodeColors.surfaceRaisedBase))
        .overlay(Capsule().strokeBorder(OpenCodeColors.borderWeakerBase, lineWidth: 1))
        .clipShape(Capsule())
        .fixedSize()
    }
}

private struct OpenCodeButtonGroupSegment: View {
    let item: OpenCodeButtonGroupItem

    private var enabled: Bool { item.state != .disabled }

    var body: some View {
        let button = Button(action: item.action) { label }
            .buttonStyle(OpenCodeButtonGroupSegmentStyle(state: item.state))
            .disabled(!enabled)
            .accessibilityLabel(openCode: item.accessibilityLabel)
            .accessibilityAddTraits(item.state == .active ? .isSelected : [])
            .openCodeKeyboardFocusable(
                .roundedRectangle(cornerRadius: OpenCodeButtonGroup.height / 2),
                enabled: enabled,
                activate: item.action
            )
        if let identifier = item.accessibilityIdentifier {
            button.accessibilityIdentifier(identifier)
        } else {
            button
        }
    }

    @ViewBuilder
    private var label: some View {
        switch item.variant {
        case let .text(title):
            Text(openCode: title)
                .font(OpenCodeTypography.button)
                .fontWeight(item.state == .active ? .semibold : nil)
                .lineLimit(1)
                .padding(.horizontal, OpenCodeButtonGroup.textHorizontalPadding)
                .frame(maxHeight: .infinity)
        case let .icon(icon):
            OpenCodeIconImage(icon: icon, size: 18)
                .frame(width: OpenCodeButtonGroup.iconSegmentWidth)
                .frame(maxHeight: .infinity)
        }
    }
}

private struct OpenCodeButtonGroupSegmentStyle: ButtonStyle {
    let state: OpenCodeButtonGroupItem.State

    func makeBody(configuration: Configuration) -> some View {
        let pressed = configuration.isPressed && state != .disabled
        configuration.label
            .foregroundStyle(foreground)
            .contentShape(Rectangle())
            .background(
                OpenCodeColors.textStrong.opacity(pressed ? OpenCodeSubtlePress.washOpacity : 0)
            )
            .animation(.easeOut(duration: 0.12), value: configuration.isPressed)
            .animation(OpenCodeSubtlePress.animation, value: state)
    }

    private var foreground: Color {
        switch state {
        case .normal: OpenCodeColors.textStrong
        case .active: OpenCodeColors.textInteractiveBase
        case .disabled: OpenCodeColors.textWeak
        }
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
