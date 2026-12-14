import SwiftUI

private let segmentedControlHeight: CGFloat = 36
private let segmentedControlInset: CGFloat = 3
private let segmentedControlCornerRadius: CGFloat = 10

struct OpenCodeSegmentedControlOption<ID: Hashable>: Identifiable {
    let id: ID
    let title: OpenCodeText
    var accessibilityIdentifier: String?
    var count: Int?
    var unseen = false

    var accessibilityLabel: String {
        [
            title.resolved,
            count.map(String.init),
            unseen ? String(localized: "component.filter_tabs.unseen", defaultValue: "new") : nil,
        ].compactMap { $0 }.joined(separator: ", ")
    }
}

/// A short, exclusive choice drawn as equal-width segments in one track, such as the
/// Appearance mode. The selected segment is raised; each segment is a button with the
/// selected trait for VoiceOver. A disabled control dims and ignores taps.
struct OpenCodeSegmentedControl<ID: Hashable>: View {
    let options: [OpenCodeSegmentedControlOption<ID>]
    let selection: ID
    var isEnabled = true
    let onSelect: (ID) -> Void

    @Namespace private var selectionNamespace

    var body: some View {
        HStack(spacing: 0) {
            ForEach(options) { option in
                segment(option)
            }
        }
        .openCodeFocusGroup(.horizontal)
        .padding(segmentedControlInset)
        .frame(height: segmentedControlHeight)
        .background(
            OpenCodeColors.textStrong.opacity(0.08),
            in: RoundedRectangle(cornerRadius: segmentedControlCornerRadius, style: .continuous)
        )
        .animation(.easeOut(duration: 0.18), value: selection)
        .disabled(!isEnabled)
        .opacity(isEnabled ? 1 : 0.5)
    }

    private func segment(_ option: OpenCodeSegmentedControlOption<ID>) -> some View {
        let selected = option.id == selection
        return Button {
            guard isEnabled, !selected else { return }
            onSelect(option.id)
        } label: {
            HStack(spacing: 6) {
                Text(openCode: option.title)
                    .foregroundStyle(selected ? OpenCodeColors.textStrong : OpenCodeColors.textBase)
                    .minimumScaleFactor(0.8)
                if let count = option.count {
                    Text(verbatim: String(count))
                        .monospacedDigit()
                        .foregroundStyle(OpenCodeColors.textWeak)
                        .fixedSize()
                }
                if option.unseen {
                    Circle()
                        .fill(OpenCodeColors.interactive)
                        .frame(width: 6, height: 6)
                }
            }
            .font(OpenCodeTypography.button)
            .lineLimit(1)
            .padding(.horizontal, 8)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .background {
                if selected {
                    RoundedRectangle(
                        cornerRadius: segmentedControlCornerRadius - segmentedControlInset,
                        style: .continuous
                    )
                    .fill(OpenCodeColors.backgroundBase)
                    .shadow(color: .black.opacity(0.08), radius: 2, y: 1)
                    .matchedGeometryEffect(id: "selection", in: selectionNamespace)
                }
            }
            .contentShape(Rectangle())
        }
        .buttonStyle(.plain)
        .accessibilityLabel(option.accessibilityLabel)
        .accessibilityAddTraits(selected ? .isSelected : [])
        .accessibilityIdentifier(option.accessibilityIdentifier ?? "")
        .openCodeKeyboardFocusable(
            .roundedRectangle(cornerRadius: segmentedControlCornerRadius - segmentedControlInset),
            activate: {
                guard isEnabled, !selected else { return }
                onSelect(option.id)
            }
        )
    }
}

#Preview {
    struct Host: View {
        @State private var selection = "system"

        var body: some View {
            OpenCodeSegmentedControl(
                options: [
                    OpenCodeSegmentedControlOption(id: "system", title: .verbatim("System")),
                    OpenCodeSegmentedControlOption(id: "light", title: .verbatim("Light")),
                    OpenCodeSegmentedControlOption(id: "dark", title: .verbatim("Dark")),
                ],
                selection: selection,
                onSelect: { selection = $0 }
            )
            .padding()
        }
    }
    return Host().openCodeTheme()
}
