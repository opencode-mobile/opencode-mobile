import SwiftUI

/// A text input for searching, with a search icon and a clear button.
public struct DSSearchField: View {
    /// `quiet` is a filled field in every style, for a page where search is not the main thing.
    public enum Tone: String, CaseIterable, Sendable { case `default`, quiet }

    @Binding private var text: String
    private let placeholder: String
    private let clearLabel: String
    private let tone: Tone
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
        tone: Tone = .default,
        accessibilityLabel: String? = nil,
        onSubmit: @escaping () -> Void = {}
    ) {
        _text = text
        self.placeholder = placeholder
        self.clearLabel = clearLabel
        self.tone = tone
        label = accessibilityLabel
        self.onSubmit = onSubmit
    }

    /// How strong the placeholder is on an inverse field, which has no colour role for it.
    private static let inversePlaceholder = 0.7

    public var body: some View {
        let look = DSFieldLook(search: theme, isQuiet: tone == .quiet)
        let inverse = look.field == .inverse ? theme.colors.textInverse : nil
        HStack(spacing: theme.space.sm) {
            DSIcon(.search, tone: inverse == nil ? .muted : .inverse).allowsHitTesting(false)
            TextField(text: $text, prompt: theme.placeholder(placeholder, color: inverse?.opacity(Self.inversePlaceholder))) { EmptyView() }
                .textFieldStyle(.plain)
                .dsTextStyle(look.text)
                .tint(inverse ?? theme.colors.accentText)
                .focused($isFocused)
                .submitLabel(.search)
                .autocorrectionDisabled()
                .onSubmit(onSubmit)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsInputAccessibility(label: label, placeholder: placeholder)
                .accessibilityAddTraits(.isSearchField)
            DSFieldClearButton(text: $text, label: clearLabel, color: inverse) { isFocused = true }
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled()
    }
}
