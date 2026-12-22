import SwiftUI

private enum GalleryButtonVariant: String, CaseIterable, Identifiable {
    case fullWidth
    case compact
    case pill
    case link
    case icon
    case circle

    var id: String { rawValue }

    var label: String {
        switch self {
        case .fullWidth: "Full width"
        case .compact: "Compact"
        case .pill: "Pill"
        case .link: "Link"
        case .icon: "Icon"
        case .circle: "Circle"
        }
    }
}

struct ButtonGalleryView: View {
    /// Short, German-length and pseudo-long labels for the pill row.
    private static let pillRowLabels = ["Insert", "Alles einfügen", "Вставить всё в черновик сообщения сейчас"]

    @State private var selectedVariant: GalleryButtonVariant = .fullWidth
    @State private var selectedSize: OpenCodeButtonSize = .medium
    @State private var contrast: OpenCodeButtonContrast = .high
    @State private var enabled = true
    @State private var focusRing = false

    private var variant: OpenCodeButtonVariant {
        switch selectedVariant {
        case .fullWidth:
            .fullWidthText(title: "Run")
        case .compact:
            .compactText(title: "Build")
        case .pill:
            .pillText(title: "Insert all")
        case .link:
            .link(title: "Need the server first?")
        case .icon:
            .iconSquare(.arrowUpward, accessibilityLabel: "Send")
        case .circle:
            .iconCircle(.arrowUpward, accessibilityLabel: "Send")
        }
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            VStack(alignment: .leading, spacing: 8) {
                Text("Button")
                    .font(OpenCodeTypography.button)
                    .foregroundStyle(OpenCodeColors.textStrong)
                HStack(spacing: 8) {
                    ForEach(GalleryButtonVariant.allCases) { variant in
                        OpenCodeChoiceBadge(
                            label: .verbatim(variant.label),
                            selected: selectedVariant == variant,
                            action: { selectedVariant = variant }
                        )
                    }
                }
            }

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(
                    label: "Enabled",
                    selected: enabled,
                    action: { enabled.toggle() }
                )
                // The ring a hardware-keyboard focus draws (Tab onto the button to see it live).
                OpenCodeChoiceBadge(
                    label: "Keyboard focus",
                    selected: focusRing,
                    action: { focusRing.toggle() }
                )
            }

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(
                    label: "High contrast",
                    selected: contrast == .high,
                    action: { contrast = .high }
                )
                OpenCodeChoiceBadge(
                    label: "Low contrast",
                    selected: contrast == .low,
                    action: { contrast = .low }
                )
                OpenCodeChoiceBadge(
                    label: "Subtle",
                    selected: contrast == .subtle,
                    action: { contrast = .subtle }
                )
            }

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(
                    label: "Text",
                    selected: contrast == .text,
                    action: { contrast = .text }
                )
                OpenCodeChoiceBadge(
                    label: "Accent",
                    selected: contrast == .accent,
                    action: { contrast = .accent }
                )
            }

            HStack(spacing: 8) {
                OpenCodeChoiceBadge(
                    label: "Large",
                    selected: selectedSize == .large,
                    action: { selectedSize = .large }
                )
                OpenCodeChoiceBadge(
                    label: "Medium",
                    selected: selectedSize == .medium,
                    action: { selectedSize = .medium }
                )
            }

            OpenCodeButton(variant: variant, size: selectedSize, enabled: enabled, contrast: contrast, action: {})
                .openCodeFocusRingPreview(focusRing)

            VStack(alignment: .leading, spacing: 8) {
                Text("Pill in an action row")
                    .font(OpenCodeTypography.button)
                    .foregroundStyle(OpenCodeColors.textStrong)
                Text("Round buttons plus one pill that fills the rest. A long label shrinks, then truncates; it never wraps.")
                    .font(OpenCodeTypography.caption)
                    .foregroundStyle(OpenCodeColors.textWeak)
                ForEach(Self.pillRowLabels, id: \.self) { label in
                    HStack(spacing: 8) {
                        OpenCodeButton(
                            variant: .iconCircle(.close, accessibilityLabel: "Discard"),
                            size: .large,
                            contrast: .low,
                            action: {}
                        )
                        OpenCodeButton(
                            variant: .iconCircle(.mic, accessibilityLabel: "Record more"),
                            size: .large,
                            contrast: .low,
                            action: {}
                        )
                        OpenCodeButton(
                            variant: .pillText(title: .verbatim(label), fillsWidth: true),
                            size: .large,
                            enabled: enabled,
                            contrast: contrast,
                            action: {}
                        )
                    }
                }
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }
}

#Preview {
    ButtonGalleryView()
        .padding()
        .openCodeTheme()
}
