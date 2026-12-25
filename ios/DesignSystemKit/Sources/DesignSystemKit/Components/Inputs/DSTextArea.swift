import SwiftUI

/// Several lines of text that grow with the content.
public struct DSTextArea: View {
    /// `fixed` keeps three lines and scrolls, `auto` grows from there.
    public enum Growth: String, CaseIterable, Sendable { case fixed, auto }

    @Binding private var text: String
    private let placeholder: String
    private let growth: Growth
    private let limit: Int?
    private let counter: String?
    private let isError: Bool
    private let label: String?
    @FocusState private var isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsFormContext) private var form

    private static let lines = 3

    /// `limit` cuts longer text and shows a live count. `counter` is a fixed text in its place.
    public init(
        text: Binding<String>,
        placeholder: String = "",
        growth: Growth = .fixed,
        limit: Int? = nil,
        counter: String? = nil,
        isError: Bool = false,
        accessibilityLabel: String? = nil
    ) {
        _text = text
        self.placeholder = placeholder
        self.growth = growth
        self.limit = limit
        self.counter = counter
        self.isError = isError
        label = accessibilityLabel
    }

    public var body: some View {
        let look = DSFieldLook(input: theme.component("textArea"))
        VStack(alignment: .trailing, spacing: theme.space.xs) {
            editor
                .textFieldStyle(.plain)
                .dsTextStyle(look.text)
                .tint(theme.colors.accentText)
                .focused($isFocused)
                .frame(maxWidth: .infinity, alignment: .leading)
                .dsInputAccessibility(label: label, placeholder: placeholder, isError: isError)
            if let count = counter ?? limit.map({ "\(text.count) / \($0)" }) {
                DSText(count, role: .caption, tone: .muted).monospacedDigit()
            }
        }
        // The first line sits where a one-line field puts it.
        .padding(.vertical, max(theme.space.xs, (look.height - look.text.lineHeight) / 2))
        .dsFieldFrame(look, DSFieldStatus(isActive: isFocused || previewState == .focused, isError: isError || form?.isError == true))
        .dsFieldTap { isFocused = true }
        .dsDimsWhenDisabled()
        .onChange(of: text) {
            if let limit, text.count > limit { text = String(text.prefix(limit)) }
        }
    }

    @ViewBuilder private var editor: some View {
        let field = TextField(text: $text, prompt: theme.placeholder(placeholder), axis: .vertical) { EmptyView() }
        switch growth {
        case .fixed: field.lineLimit(Self.lines, reservesSpace: true)
        case .auto: field.lineLimit(Self.lines...)
        }
    }
}
