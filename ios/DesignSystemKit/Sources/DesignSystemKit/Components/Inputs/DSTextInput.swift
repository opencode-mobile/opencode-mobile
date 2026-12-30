import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

/// One line of text the user types.
public struct DSTextInput: View {
    public enum Kind: String, CaseIterable, Sendable { case plain, secure, number, email }
    public enum Adornment: String, CaseIterable, Sendable { case none, leadingIcon, trailingIcon, clear }

    @Binding private var text: String
    private let placeholder: String
    private let kind: Kind
    private let adornment: Adornment
    private let leadingIcon: DSGlyph?
    private let trailingIcon: DSGlyph?
    private let isError: Bool
    private let isReadOnly: Bool
    private let clearLabel: String
    private let label: String?
    private let look: DSTextInputLook?
    private let trailing: DSEndPart?
    @FocusState private var isFocused: Bool
    @DSFieldTheme private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsFormContext) private var form
    @Environment(\.dsFieldRow) private var row

    /// Without an icon of its own, an icon adornment shows the one that fits `kind`. The label falls back
    /// to the Form Field's, then to the placeholder. `clearLabel` names the button of the `clear` adornment.
    /// `trailing` is one part inside the field at its end: an Icon Button, a compact or `mini` Button, or an Icon. A disabled field
    /// does not disable it. `look` is for a field that differs from the others, such as `quiet`; in a Field Group it does not count.
    public init<Trailing: View>(
        text: Binding<String>,
        placeholder: String = "",
        kind: Kind = .plain,
        adornment: Adornment = .none,
        leadingIcon: DSGlyph? = nil,
        trailingIcon: DSGlyph? = nil,
        isError: Bool = false,
        isReadOnly: Bool = false,
        clearLabel: String = "",
        accessibilityLabel: String? = nil,
        look: DSTextInputLook? = nil,
        @ViewBuilder trailing: () -> Trailing = { EmptyView() }
    ) {
        _text = text
        self.placeholder = placeholder
        self.kind = kind
        self.adornment = adornment
        self.leadingIcon = leadingIcon
        self.trailingIcon = trailingIcon
        self.isError = isError
        self.isReadOnly = isReadOnly
        self.clearLabel = clearLabel
        label = accessibilityLabel
        self.look = look
        self.trailing = DSEndPart(trailing())
    }

    public var body: some View {
        let style = row == nil ? theme.component("textInput", look: look) : theme.component("fieldGroup")
        let look = row == nil ? DSFieldLook(input: style).holding(trailing) : DSFieldLook(group: style), hasClear = adornment == .clear && !isReadOnly
        DSFieldContent(look: look, trailing: trailing, hasClear: hasClear && !text.isEmpty, rule: style.stroke("trailingRule")) {
            if adornment == .leadingIcon { icon(leadingIcon) }
        } words: {
            control(look)
                .dsTextStyle(look.text)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsRowRoom(row)
                .dsInputAccessibility(label: label, placeholder: placeholder)
        } after: {
            if adornment == .trailingIcon { icon(trailingIcon) }
            if hasClear { DSFieldClearButton(text: $text, label: clearLabel) { isFocused = true } }
        }
        .dsFieldFrame(look, DSFieldStatus(
            isActive: isFocused || previewState == .focused,
            isError: isError || form?.isError == true,
            isReadOnly: isReadOnly,
            fadesApart: trailing != nil
        ))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled(trailing == nil)
    }

    @ViewBuilder private func control(_ look: DSFieldLook) -> some View {
        if isReadOnly {
            Text(text.isEmpty ? placeholder : shownText)
                .foregroundStyle(text.isEmpty ? theme.colors[look.placeholder] : theme.colors.text)
                .lineLimit(1)
        } else {
            editor(look)
                .textFieldStyle(.plain)
                .dsStartsWithTheApp()
                .tint(theme.colors.accentText)
                .focused($isFocused)
                .modifier(DSKeyboard(kind: kind))
        }
    }

    @ViewBuilder private func editor(_ look: DSFieldLook) -> some View {
        if kind == .secure {
            SecureField(text: $text, prompt: theme.placeholder(placeholder, look)) { EmptyView() }
        } else {
            TextField(text: $text, prompt: theme.placeholder(placeholder, look)) { EmptyView() }
        }
    }

    private var shownText: String { kind == .secure ? String(repeating: "\u{2022}", count: text.count) : text }

    private func icon(_ glyph: DSGlyph?) -> some View {
        DSIcon(glyph ?? kind.glyph, tone: .muted).allowsHitTesting(false)
    }
}

private extension DSTextInput.Kind {
    var glyph: DSGlyph {
        switch self {
        case .plain: .edit
        case .secure: .lock
        case .number: .card
        case .email: .mail
        }
    }
}

private struct DSKeyboard: ViewModifier {
    let kind: DSTextInput.Kind

    func body(content: Content) -> some View {
        #if os(iOS)
            switch kind {
            case .plain: content
            case .secure: content.textInputAutocapitalization(.never).autocorrectionDisabled()
            case .number: content.keyboardType(.decimalPad)
            case .email:
                content.keyboardType(.emailAddress).textContentType(.emailAddress)
                    .textInputAutocapitalization(.never).autocorrectionDisabled()
            }
        #else
            content
        #endif
    }
}
