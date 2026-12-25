import SwiftUI

/// A text input for searching, with a search icon and a clear button.
public struct DSSearchField: View {
    @Binding private var text: String
    private let placeholder: String
    private let clearLabel: String
    private let label: String?
    private let onSubmit: () -> Void
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

    /// `clearLabel` names the clear button. Without a label of its own the field is read by its placeholder.
    public init(
        text: Binding<String>,
        placeholder: String,
        clearLabel: String,
        accessibilityLabel: String? = nil,
        onSubmit: @escaping () -> Void = {}
    ) {
        _text = text
        self.placeholder = placeholder
        self.clearLabel = clearLabel
        label = accessibilityLabel
        self.onSubmit = onSubmit
    }

    public var body: some View {
        let look = DSFieldLook(search: theme)
        HStack(spacing: theme.space.sm) {
            DSIcon(.search, tone: .muted).allowsHitTesting(false)
            TextField(text: $text, prompt: theme.placeholder(placeholder)) { EmptyView() }
                .textFieldStyle(.plain)
                .dsTextStyle(look.text)
                .tint(theme.colors.accentText)
                .focused($isFocused)
                .submitLabel(.search)
                .autocorrectionDisabled()
                .onSubmit(onSubmit)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsInputAccessibility(label: label, placeholder: placeholder)
                .accessibilityAddTraits(.isSearchField)
            DSFieldClearButton(text: $text, label: clearLabel) { isFocused = true }
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled()
    }
}
