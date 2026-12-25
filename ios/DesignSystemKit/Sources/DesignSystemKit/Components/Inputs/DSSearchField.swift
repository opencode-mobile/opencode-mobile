import SwiftUI

/// A text input for searching, with a search icon and a clear button.
public struct DSSearchField: View {
    @Binding private var text: String
    private let placeholder: String
    private let label: String?
    private let onSubmit: () -> Void
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    public init(
        text: Binding<String>,
        placeholder: String = "Search",
        accessibilityLabel: String? = nil,
        onSubmit: @escaping () -> Void = {}
    ) {
        _text = text
        self.placeholder = placeholder
        label = accessibilityLabel
        self.onSubmit = onSubmit
    }

    public var body: some View {
        let look = DSFieldLook(search: theme)
        HStack(spacing: theme.space.sm) {
            DSIcon(.search, tone: .muted).allowsHitTesting(false)
            TextField(text: $text, prompt: theme.placeholder(placeholder)) { EmptyView() }
                .textFieldStyle(.plain)
                .dsNaturalLineHeight()
                .dsTextStyle(look.text)
                .tint(theme.colors.accentText)
                .focused($isFocused)
                .submitLabel(.search)
                .autocorrectionDisabled()
                .onSubmit(onSubmit)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsInputAccessibility(label: label, placeholder: placeholder)
                .accessibilityAddTraits(.isSearchField)
            DSFieldClearButton(text: $text) { isFocused = true }
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled()
    }
}
