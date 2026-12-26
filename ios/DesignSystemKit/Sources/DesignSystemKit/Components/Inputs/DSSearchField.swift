import SwiftUI

/// A text input for searching, with a search icon and a clear button.
public struct DSSearchField: View {
    /// `quiet` is a filled field in every style, for a page where search is not the main thing.
    public enum Tone: String, CaseIterable, Sendable { case `default`, quiet }
    /// `none` has no icon before the text, which then starts at the field's padding.
    public enum Icon: String, CaseIterable, Sendable { case search, none }

    private enum Clear: String, CaseIterable { case plain, filled }

    @Binding private var text: String
    private let placeholder: String
    private let clearLabel: String
    private let tone: Tone
    private let icon: Icon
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
        icon: Icon = .search,
        accessibilityLabel: String? = nil,
        onSubmit: @escaping () -> Void = {}
    ) {
        _text = text
        self.placeholder = placeholder
        self.clearLabel = clearLabel
        self.tone = tone
        self.icon = icon
        label = accessibilityLabel
        self.onSubmit = onSubmit
    }

    /// How strong the placeholder and a filled clear button are on an inverse field, which has no colour role for them.
    private static let inverseMuted = 0.7

    public var body: some View {
        let look = DSFieldLook(search: theme, isQuiet: tone == .quiet)
        let inverse = look.field == .inverse ? theme.colors.textInverse : nil
        HStack(spacing: theme.space.sm) {
            if icon == .search { DSIcon(.search, tone: inverse == nil ? .muted : .inverse).allowsHitTesting(false) }
            TextField(text: $text, prompt: theme.placeholder(placeholder, color: inverse?.opacity(Self.inverseMuted))) { EmptyView() }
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
                .accessibilitySortPriority(1)
            if theme.component("searchField").option("clear", as: Clear.self) == .filled {
                DSFieldClearButton(text: $text, label: clearLabel, color: inverse?.opacity(Self.inverseMuted), discInset: discInset(look)) { isFocused = true }
            } else {
                DSFieldClearButton(text: $text, label: clearLabel, color: inverse) { isFocused = true }
            }
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled()
        .accessibilityElement(children: .contain)
    }

    /// From the end of the field's content to the edge of the disc, which is `sm` from the end of the field.
    private func discInset(_ look: DSFieldLook) -> CGFloat { look.field == .underlined ? 0 : theme.space.sm - look.padX }
}
