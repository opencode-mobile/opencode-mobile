import SwiftUI

/// A text input for searching, with a search icon and a clear button.
public struct DSSearchField: View {
    /// `quiet` is a filled field in every style, for a page where search is not the main thing.
    public enum Tone: String, CaseIterable, Sendable { case `default`, quiet }
    /// `none` has no icon before the text, which then starts at the field's padding.
    public enum Icon: String, CaseIterable, Sendable { case search, none }

    private enum Clear: String, CaseIterable { case plain, filled }
    private enum Align: String, CaseIterable { case start, center }

    @Binding private var text: String
    private let placeholder: String
    private let clearLabel: String
    private let tone: Tone
    private let icon: Icon
    private let label: String?
    private let onSubmit: () -> Void
    private let trailing: DSEndPart?
    @FocusState private var isFocused: Bool
    @DSFieldTheme private var theme
    @Environment(\.dsPreviewState) private var previewState

    /// `clearLabel` names the clear button. Without a label of its own the field is read by its placeholder.
    /// `trailing` is one part inside the field at its end: an Icon Button, a compact or `mini` Button, or an Icon. A disabled field
    /// does not disable it. Write its label: a closure after the call is `onSubmit`.
    public init<Trailing: View>(
        text: Binding<String>,
        placeholder: String,
        clearLabel: String,
        tone: Tone = .default,
        icon: Icon = .search,
        accessibilityLabel: String? = nil,
        onSubmit: @escaping () -> Void = {},
        @ViewBuilder trailing: () -> Trailing = { EmptyView() }
    ) {
        _text = text
        self.placeholder = placeholder
        self.clearLabel = clearLabel
        self.tone = tone
        self.icon = icon
        label = accessibilityLabel
        self.onSubmit = onSubmit
        self.trailing = DSEndPart(trailing())
    }

    /// How strong the placeholder and a filled clear button are on an inverse field, which has no colour role for them.
    private static let inverseMuted = 0.7

    public var body: some View {
        let look = DSFieldLook(search: theme, isQuiet: tone == .quiet).holding(trailing), style = theme.component("searchField")
        let inverse = look.field == .inverse ? theme.colors.textInverse : nil
        DSFieldContent(look: look, trailing: trailing, hasClear: !text.isEmpty, rule: style.stroke("trailingRule")) {
            if icon == .search { DSIcon(.search, tone: inverse == nil ? .muted : .inverse).allowsHitTesting(false) }
        } words: {
            TextField(text: $text, prompt: theme.placeholder(placeholder, look, color: inverse?.opacity(Self.inverseMuted))) { EmptyView() }
                .textFieldStyle(.plain)
                .dsStartsWithTheApp(Self.alignment(text, in: theme))
                .dsTextStyle(look.text)
                .tint(inverse ?? theme.colors.accentText)
                .focused($isFocused)
                .submitLabel(.search)
                .autocorrectionDisabled()
                .onSubmit(onSubmit)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsInputAccessibility(label: label, placeholder: placeholder)
                .accessibilityAddTraits(.isSearchField)
        } after: {
            if style.option("clear", as: Clear.self) == .filled {
                DSFieldClearButton(text: $text, label: clearLabel, color: inverse?.opacity(Self.inverseMuted), discInset: discInset(look)) { isFocused = true }
            } else {
                DSFieldClearButton(text: $text, label: clearLabel, color: inverse) { isFocused = true }
            }
        }
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused, fadesApart: trailing != nil))
        .dsFieldTap { isFocused = true }
        // Not a group for VoiceOver: Full Keyboard Access passes over a text field in one.
        .dsDimsWhenDisabled(trailing == nil)
    }

    /// Only the placeholder stands in the middle.
    static func alignment(_ text: String, in theme: DSTheme) -> TextAlignment {
        text.isEmpty && theme.component("searchField").option("align", as: Align.self) == .center ? .center : .leading
    }

    /// From the end of the field's content to the edge of the disc, which is `sm` from the end of the field, or stands before `trailing`.
    private func discInset(_ look: DSFieldLook) -> CGFloat { look.field == .underlined || trailing != nil ? 0 : theme.space.sm - look.padX }
}
