import DesignSystemKit
import SwiftUI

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

    var body: some View {
        DSSegmentedControl(
            options.map { option in
                DSInputOption(
                    option.id, label: option.title.resolved, count: option.count, isUnseen: option.unseen,
                    identifier: option.accessibilityIdentifier, accessibilityLabel: option.accessibilityLabel
                )
            },
            selection: Binding { selection } set: { onSelect($0) },
            width: .fill,
            accessibilityLabel: ""
        )
        .environment(\.dsFocusHook, .openCode)
        // A segment answers where it is drawn, as it always has.
        .dsTouchLimit(.zero)
        .openCodeLibraryFixedText()
        .openCodeFocusGroup(.horizontal)
        .disabled(!isEnabled)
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
