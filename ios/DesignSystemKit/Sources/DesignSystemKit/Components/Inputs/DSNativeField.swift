import SwiftUI

/// What a component wants to know from the text field it draws round, besides the text itself.
struct DSNativeFieldKeys {
    /// Backspace at the start of the text, on the screen's keyboard too. True when it was taken.
    var onBackspaceAtStart: () -> Bool = { false }
    /// An arrow at the end of the text it points to: -1 towards the start, 1 towards the end. True when it was taken.
    var onArrow: (_ direction: Int) -> Bool = { _ in false }
    /// Any key while the component holds the keyboard for a part of its own. True when it was taken.
    var onHeldKey: (_ key: DSNativeFieldKey) -> Bool = { _ in false }
    var isHoldingKeys = false
    var onReturn: () -> Void = {}
}

enum DSNativeFieldKey { case remove, press, other }

#if os(iOS)
    /// One line of text as UIKit's own field, for components that need what SwiftUI's does not tell: Backspace without
    /// text, and where the cursor may go.
    struct DSNativeField: UIViewRepresentable {
        enum Kind { case words, code(isSecure: Bool) }

        @Binding var text: String
        @Binding var isFocused: Bool
        var kind = Kind.words
        let style: DSTextStyle
        let color: Color
        var tint: Color = .clear
        var label = ""
        var hint = ""
        var keys = DSNativeFieldKeys()
        @Environment(\.self) private var environment

        func makeCoordinator() -> Coordinator { Coordinator(self) }

        func makeUIView(context: Context) -> Field {
            let field = Field()
            field.delegate = context.coordinator
            field.addTarget(context.coordinator, action: #selector(Coordinator.edited), for: .editingChanged)
            field.borderStyle = .none
            field.setContentHuggingPriority(.defaultLow, for: .horizontal)
            field.setContentCompressionResistancePriority(.defaultLow, for: .horizontal)
            switch kind {
            case .words:
                field.returnKeyType = .done
            case let .code(isSecure):
                field.isBare = true
                field.keyboardType = .numberPad
                field.textContentType = .oneTimeCode
                field.isSecureTextEntry = isSecure
            }
            return field
        }

        func updateUIView(_ field: Field, context: Context) {
            context.coordinator.parent = self
            field.keys = keys
            if field.text != text { field.text = text }
            let environment = environment
            field.font = style.uiFont(for: UIContentSizeCategory(environment.dynamicTypeSize), given: environment.dsGivenTextScale)
            field.textColor = UIColor(cgColor: color.resolve(in: environment).cgColor)
            field.tintColor = UIColor(cgColor: tint.resolve(in: environment).cgColor)
            field.isEnabled = environment.isEnabled
            field.semanticContentAttribute = environment.layoutDirection == .rightToLeft ? .forceRightToLeft : .forceLeftToRight
            field.textAlignment = environment.layoutDirection == .rightToLeft ? .right : .left
            field.accessibilityLabel = label
            field.accessibilityHint = hint
            // Not while SwiftUI is updating: the change of focus comes back as a change of state.
            if isFocused != field.isFirstResponder {
                Task { @MainActor [weak field, coordinator = context.coordinator] in
                    guard let field, coordinator.parent.isFocused != field.isFirstResponder else { return }
                    if coordinator.parent.isFocused { field.becomeFirstResponder() } else { field.resignFirstResponder() }
                }
            }
        }

        func sizeThatFits(_ proposal: ProposedViewSize, uiView: Field, context _: Context) -> CGSize? {
            // Over cells it is as tall as they are, and all of it takes a tap.
            CGSize(width: proposal.width.map { min($0, 10000) } ?? 0, height: uiView.isBare ? proposal.height ?? 0 : uiView.intrinsicContentSize.height)
        }

        @MainActor
        final class Coordinator: NSObject, UITextFieldDelegate {
            var parent: DSNativeField

            init(_ parent: DSNativeField) { self.parent = parent }

            @objc func edited(_ field: UITextField) {
                parent.text = field.text ?? ""
                // What the component left out goes from the field too, also when that leaves its state as it was.
                if field.markedTextRange == nil, field.text != parent.text { field.text = parent.text }
            }

            func textFieldDidBeginEditing(_: UITextField) { if !parent.isFocused { parent.isFocused = true } }
            func textFieldDidEndEditing(_: UITextField) { if parent.isFocused { parent.isFocused = false } }

            func textFieldShouldReturn(_: UITextField) -> Bool {
                if parent.keys.isHoldingKeys { _ = parent.keys.onHeldKey(.press) } else { parent.keys.onReturn() }
                return false
            }

            func textField(_: UITextField, shouldChangeCharactersIn _: NSRange, replacementString string: String) -> Bool {
                guard parent.keys.isHoldingKeys, !string.isEmpty else { return true }
                return !parent.keys.onHeldKey(string == " " ? .press : .other)
            }
        }

        final class Field: UITextField {
            var keys = DSNativeFieldKeys()
            /// Its text and cursor are drawn by the component, and the cursor is always at the end.
            var isBare = false

            private var isAtStart: Bool {
                guard let range = selectedTextRange else { return true }
                return range.isEmpty && offset(from: beginningOfDocument, to: range.start) == 0
            }

            private var isAtEnd: Bool {
                guard let range = selectedTextRange else { return true }
                return range.isEmpty && offset(from: range.end, to: endOfDocument) == 0
            }

            override func deleteBackward() {
                if keys.isHoldingKeys, keys.onHeldKey(.remove) { return }
                if !isBare, isAtStart, keys.onBackspaceAtStart() { return }
                super.deleteBackward()
            }

            override var keyCommands: [UIKeyCommand]? {
                guard !isBare else { return super.keyCommands }
                let isRightToLeft = semanticContentAttribute == .forceRightToLeft
                var inputs: [String] = []
                if keys.isHoldingKeys || isAtStart { inputs.append(isRightToLeft ? UIKeyCommand.inputRightArrow : UIKeyCommand.inputLeftArrow) }
                if keys.isHoldingKeys { inputs += [isRightToLeft ? UIKeyCommand.inputLeftArrow : UIKeyCommand.inputRightArrow, UIKeyCommand.inputDelete] }
                return inputs.map {
                    let command = UIKeyCommand(input: $0, modifierFlags: [], action: #selector(pressed))
                    command.wantsPriorityOverSystemBehavior = true
                    return command
                } + (super.keyCommands ?? [])
            }

            @objc private func pressed(_ command: UIKeyCommand) {
                switch command.input {
                case UIKeyCommand.inputDelete: _ = keys.onHeldKey(.remove)
                case UIKeyCommand.inputLeftArrow: _ = keys.onArrow(semanticContentAttribute == .forceRightToLeft ? 1 : -1)
                case UIKeyCommand.inputRightArrow: _ = keys.onArrow(semanticContentAttribute == .forceRightToLeft ? -1 : 1)
                default: break
                }
            }

            // MARK: Without a text of its own

            override func closestPosition(to point: CGPoint) -> UITextPosition? { isBare ? endOfDocument : super.closestPosition(to: point) }
            override func caretRect(for position: UITextPosition) -> CGRect { isBare ? .zero : super.caretRect(for: position) }
            override func selectionRects(for range: UITextRange) -> [UITextSelectionRect] { isBare ? [] : super.selectionRects(for: range) }

            override var selectedTextRange: UITextRange? {
                get { super.selectedTextRange }
                set { super.selectedTextRange = isBare ? textRange(from: endOfDocument, to: endOfDocument) : newValue }
            }

            override func canPerformAction(_ action: Selector, withSender sender: Any?) -> Bool {
                isBare ? action == #selector(UIResponderStandardEditActions.paste(_:)) && super.canPerformAction(action, withSender: sender) : super.canPerformAction(action, withSender: sender)
            }

            /// Full Keyboard Access moves focus here without the cursor.
            override func didUpdateFocus(in context: UIFocusUpdateContext, with coordinator: UIFocusAnimationCoordinator) {
                super.didUpdateFocus(in: context, with: coordinator)
                if context.nextFocusedItem === self, !isFirstResponder { _ = becomeFirstResponder() }
            }

            override func becomeFirstResponder() -> Bool {
                let isFirst = super.becomeFirstResponder()
                // A secure field would drop what is in it at the next digit.
                if isFirst, isBare, isSecureTextEntry, let text, !text.isEmpty {
                    self.text = ""
                    insertText(text)
                }
                return isFirst
            }
        }
    }
#endif
