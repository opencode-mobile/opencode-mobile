import SwiftUI

/// A label, helper text and error message around any input. The input inside shows the error state and
/// takes its accessibility label from here.
public struct DSFormField<Input: View>: View {
    public typealias Requirement = DSFormFieldRequirement

    private let label: String
    private let requirement: Requirement
    private let requirementLabel: String
    private let helper: String?
    private let error: String?
    private let input: Input
    @Environment(\.dsTheme) private var theme

    /// `requirementLabel` is the word for the requirement: shown when `optional`, only spoken when
    /// `required`. An `error` puts the field in its error state and takes the helper's place.
    public init(
        _ label: String,
        requirement: Requirement = .none,
        requirementLabel: String = "",
        helper: String? = nil,
        error: String? = nil,
        @ViewBuilder input: () -> Input
    ) {
        self.label = label
        self.requirement = requirement
        self.requirementLabel = requirementLabel
        self.helper = helper
        self.error = error
        self.input = input()
    }

    public var body: some View {
        let style = theme.component("formField")
        VStack(alignment: .leading, spacing: style.space("gap")) {
            head(style)
            input.environment(\.dsFormContext, DSFormContext(
                label: label, note: error ?? helper, isError: error != nil, requirement: requirement == .none ? nil : requirementLabel
            ))
            note(style.text("helperText"))
        }
        // Not a group for VoiceOver: Full Keyboard Access passes over a text field in one. The input has the label itself.
        .dsDimsWhenDisabled()
    }

    private func head(_ style: DSComponentStyle) -> some View {
        HStack(alignment: .firstTextBaseline, spacing: theme.space.xs) {
            Text(label).dsTextStyle(style.text("labelText"))
            switch requirement {
            case .none: EmptyView()
            case .required:
                Text(verbatim: "*").dsTextStyle(style.text("labelText")).foregroundStyle(theme.content(.dangerText, .word))
                    .accessibilityLabel(requirementLabel)
            case .optional:
                Spacer(minLength: 0)
                Text(requirementLabel).dsTextStyle(style.text("helperText")).foregroundStyle(theme.colors.textMuted)
            }
        }
        .accessibilityElement(children: .combine)
    }

    @ViewBuilder private func note(_ text: DSTextStyle) -> some View {
        if let message = error ?? helper {
            HStack(alignment: .top, spacing: theme.space.xs) {
                if error != nil { DSErrorMark(text: text) }
                Text(message).dsTextStyle(text)
            }
            .foregroundStyle(error == nil ? theme.colors.textMuted : theme.content(.dangerText, .word))
            .accessibilityElement(children: .combine)
        }
    }
}

/// The glyph before an error, centred on its first line.
struct DSErrorMark: View {
    let text: DSTextStyle
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Text(verbatim: " ").dsTextStyle(text).hidden()
            .frame(width: theme.size.iconSm)
            .overlay { DSIcon(.error, size: .small, tone: .danger) }
            .accessibilityHidden(true)
    }
}

public enum DSFormFieldRequirement: String, CaseIterable, Sendable { case none, required, optional }
