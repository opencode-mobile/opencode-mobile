import SwiftUI
import UIKit

private let dialogCornerRadius: CGFloat = 16
private let dialogMaxWidth: CGFloat = 360
private let dialogPaddingHorizontal: CGFloat = 20
private let dialogPaddingVertical: CGFloat = 20
private let dialogContentSpacing: CGFloat = 16
private let dialogTitleSubtitleSpacing: CGFloat = 8
private let dialogOptionSpacing: CGFloat = 8
private let dialogScrimAlpha: Double = 0.32
private let dialogPresentationDuration: TimeInterval = 0.2

struct OpenCodeDialogOption {
    let title: OpenCodeText
    let enabled: Bool
    let destructive: Bool
    let action: () -> Void

    init(title: OpenCodeText, enabled: Bool = true, destructive: Bool = false, action: @escaping () -> Void) {
        self.title = title
        self.enabled = enabled
        self.destructive = destructive
        self.action = action
    }
}

enum OpenCodeDialogNoteTone {
    /// What else happens, such as sessions that stay.
    case info
    /// What is lost, such as uncommitted changes.
    case warning
}

/// A callout under the subtitle of a confirmation.
struct OpenCodeDialogNote: Hashable {
    let text: OpenCodeText
    var tone: OpenCodeDialogNoteTone = .info
}

struct OpenCodeDialogTextField {
    var text: Binding<String>
    var hint: OpenCodeText = .empty
    var accessibilityLabel: OpenCodeText?
    var kind: OpenCodeTextInputKind = .text
    var enabled = true
    var errorMessage: OpenCodeText?

    init(
        text: Binding<String>,
        hint: OpenCodeText = .empty,
        accessibilityLabel: OpenCodeText? = nil,
        kind: OpenCodeTextInputKind = .text,
        enabled: Bool = true,
        errorMessage: OpenCodeText? = nil
    ) {
        self.text = text
        self.hint = hint
        self.accessibilityLabel = accessibilityLabel
        self.kind = kind
        self.enabled = enabled
        self.errorMessage = errorMessage
    }
}

struct OpenCodeDialog: ViewModifier {
    @Binding var isPresented: Bool
    let title: OpenCodeText
    let subtitle: OpenCodeText?
    let primaryOption: OpenCodeDialogOption
    let secondaryOption: OpenCodeDialogOption
    let textField: OpenCodeDialogTextField?
    var notes: [OpenCodeDialogNote] = []

    func body(content: Content) -> some View {
        content.background {
            OpenCodeDialogOverlayHost(
                isPresented: isPresented,
                card: OpenCodeDialogCard(
                    title: title,
                    subtitle: subtitle,
                    primaryOption: primaryOption,
                    secondaryOption: secondaryOption,
                    textField: textField,
                    notes: notes
                ),
                onDismiss: { isPresented = false }
            )
        }
    }
}

/// Window-level scrim and fade shared by Dialog and Modal; `card` is the centered content.
struct OpenCodeDialogOverlayHost<Card: View>: UIViewRepresentable {
    let isPresented: Bool
    let card: Card
    let onDismiss: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onDismiss: onDismiss)
    }

    func makeUIView(context: Context) -> UIView {
        let view = UIView(frame: .zero)
        view.isUserInteractionEnabled = false
        return view
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.update(
            isPresented: isPresented,
            card: card,
            hostView: uiView
        )
    }

    final class Coordinator {
        private let onDismiss: () -> Void
        private var overlayController: OpenCodeOverlayHostingController<OpenCodeDialogOverlayContent<Card>>?
        private var isAnimatingOut = false

        init(onDismiss: @escaping () -> Void) {
            self.onDismiss = onDismiss
        }

        func update(
            isPresented: Bool,
            card: Card,
            hostView: UIView
        ) {
            guard let window = hostView.window ?? UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene })
                .flatMap(\.windows)
                .first(where: \.isKeyWindow)
            else {
                return
            }

            let content = OpenCodeDialogOverlayContent(card: card, onDismiss: onDismiss)

            if isPresented {
                isAnimatingOut = false
                if let overlayController {
                    overlayController.rootView = content
                    overlayController.view.frame = window.bounds
                    OpenCodeWindowOverlayRegistry.shared.attach(overlayController.view)
                    OpenCodeOverlayEscape.register(self, layer: overlayController.layer, dismiss: onDismiss)
                } else {
                    let controller = OpenCodeOverlayHostingController(rootView: content)
                    controller.view.backgroundColor = .clear
                    controller.view.frame = window.bounds
                    controller.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
                    controller.view.alpha = 0
                    // A bottom sheet below is modal too; without this VoiceOver stays in the sheet.
                    controller.view.accessibilityViewIsModal = true
                    window.addSubview(controller.view)
                    OpenCodeWindowOverlayRegistry.shared.attach(controller.view)
                    overlayController = controller
                    OpenCodeOverlayEscape.register(self, layer: controller.layer, dismiss: onDismiss)
                    controller.takeEscapeFocusIfFree()
                    UIView.animate(withDuration: dialogPresentationDuration) {
                        controller.view.alpha = 1
                    }
                }
            } else if overlayController != nil, !isAnimatingOut {
                dismissOverlay()
            }
        }

        private func dismissOverlay() {
            guard let overlayController else { return }
            OpenCodeWindowOverlayRegistry.shared.detach(overlayController.view)
            OpenCodeOverlayEscape.unregister(self)
            overlayController.resignFirstResponder()
            isAnimatingOut = true
            UIView.animate(withDuration: dialogPresentationDuration, animations: {
                overlayController.view.alpha = 0
            }, completion: { [weak self] _ in
                overlayController.view.removeFromSuperview()
                self?.overlayController = nil
                self?.isAnimatingOut = false
            })
        }
    }
}

struct OpenCodeDialogOverlayContent<Card: View>: View {
    let card: Card
    let onDismiss: () -> Void

    @State private var keyboardOverlap: CGFloat = 0

    var body: some View {
        GeometryReader { geometry in
            ZStack {
                Color.black.opacity(dialogScrimAlpha)
                    .ignoresSafeArea()
                    .contentShape(Rectangle())
                    .onTapGesture(perform: onDismiss)

                card
                    .padding(.horizontal, 24)
                    .frame(maxWidth: dialogMaxWidth + 48)
                    .padding(.bottom, keyboardOverlap)
                    .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .center)
            }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillChangeFrameNotification)) { notification in
                keyboardOverlap = KeyboardOverlap.amount(
                    from: notification,
                    in: geometry.frame(in: .global)
                )
            }
            .onReceive(NotificationCenter.default.publisher(for: UIResponder.keyboardWillHideNotification)) { _ in
                KeyboardOverlap.noteHidden()
                keyboardOverlap = 0
            }
            .animation(.easeOut(duration: 0.25), value: keyboardOverlap)
        }
        .openCodeLibraryTheme()
    }
}

/// The dialog's centered card; captures draw it inside `OpenCodeDialogOverlayContent` in place.
struct OpenCodeDialogCard: View {
    let title: OpenCodeText
    let subtitle: OpenCodeText?
    let primaryOption: OpenCodeDialogOption
    let secondaryOption: OpenCodeDialogOption
    let textField: OpenCodeDialogTextField?
    let notes: [OpenCodeDialogNote]

    var body: some View {
        VStack(alignment: .leading, spacing: dialogContentSpacing) {
            VStack(alignment: .leading, spacing: dialogTitleSubtitleSpacing) {
                Text(openCode: title)
                    .font(OpenCodeTypography.title)
                    .foregroundStyle(OpenCodeColors.textStrong)
                    .frame(maxWidth: .infinity, alignment: .leading)

                if let subtitle, !subtitle.isEmpty {
                    Text(openCode: subtitle)
                        .font(OpenCodeTypography.bodySecondary)
                        .foregroundStyle(OpenCodeColors.textBase)
                        .frame(maxWidth: .infinity, alignment: .leading)
                }
            }

            if !notes.isEmpty {
                VStack(alignment: .leading, spacing: dialogOptionSpacing) {
                    ForEach(notes, id: \.self) { note in
                        OpenCodeInlineNotice(
                            message: note.text,
                            tone: note.tone == .warning ? .error : .neutral,
                            variant: .banner
                        )
                        .fixedSize(horizontal: false, vertical: true)
                    }
                }
            }

            if let textField {
                OpenCodeTextInput(
                    text: textField.text,
                    hint: textField.hint,
                    accessibilityLabel: textField.accessibilityLabel,
                    kind: textField.kind,
                    enabled: textField.enabled,
                    errorMessage: textField.errorMessage
                )
            }

            HStack(spacing: dialogOptionSpacing) {
                OpenCodeButton(
                    variant: .fullWidthText(title: secondaryOption.title),
                    enabled: secondaryOption.enabled,
                    contrast: .low,
                    action: secondaryOption.action
                )
                .frame(maxWidth: .infinity)

                OpenCodeButton(
                    variant: .fullWidthText(title: primaryOption.title),
                    enabled: primaryOption.enabled,
                    contrast: primaryOption.destructive ? .destructive : .high,
                    action: primaryOption.action
                )
                .frame(maxWidth: .infinity)
            }
            .openCodeFocusGroup(.horizontal)
        }
        .padding(.horizontal, dialogPaddingHorizontal)
        .padding(.vertical, dialogPaddingVertical)
        .frame(maxWidth: dialogMaxWidth)
        // The shadow is the card's alone: on the whole view each button casts it onto the card too.
        .background {
            RoundedRectangle(cornerRadius: dialogCornerRadius)
                .fill(OpenCodeColors.surfaceBase)
                .shadow(color: .black.opacity(0.18), radius: 16, y: 8)
        }
        // As one container: on the loose stack each child was modal, and the last hid the others.
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isModal)
    }
}

extension View {
    func openCodeDialog(
        isPresented: Binding<Bool>,
        title: OpenCodeText,
        subtitle: OpenCodeText? = nil,
        primaryOption: OpenCodeDialogOption,
        secondaryOption: OpenCodeDialogOption,
        textField: OpenCodeDialogTextField? = nil,
        notes: [OpenCodeDialogNote] = []
    ) -> some View {
        modifier(
            OpenCodeDialog(
                isPresented: isPresented,
                title: title,
                subtitle: subtitle,
                primaryOption: primaryOption,
                secondaryOption: secondaryOption,
                textField: textField,
                notes: notes
            )
        )
    }
}

#Preview("Notes") {
    Color.clear
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .openCodeDialog(
            isPresented: .constant(true),
            title: "Remove worktree?",
            subtitle: "Deletes the folder on the server.",
            primaryOption: OpenCodeDialogOption(title: "Remove anyway", destructive: true, action: {}),
            secondaryOption: OpenCodeDialogOption(title: "Cancel", action: {}),
            notes: [
                OpenCodeDialogNote(text: "3 uncommitted changes will be lost.", tone: .warning),
                OpenCodeDialogNote(text: "1 session uses this worktree. It stays on Home but can't run here again."),
            ]
        )
        .openCodeTheme()
}

#Preview("Confirmation") {
    Color.clear
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .openCodeDialog(
            isPresented: .constant(true),
            title: "Clear all data?",
            subtitle: "This cannot be undone.",
            primaryOption: OpenCodeDialogOption(title: "Clear", action: {}),
            secondaryOption: OpenCodeDialogOption(title: "Cancel", action: {})
        )
        .openCodeTheme()
}

#Preview("Form") {
    Color.clear
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .openCodeDialog(
            isPresented: .constant(true),
            title: "Rename session",
            primaryOption: OpenCodeDialogOption(title: "Save", action: {}),
            secondaryOption: OpenCodeDialogOption(title: "Cancel", action: {}),
            textField: OpenCodeDialogTextField(
                text: .constant("Importing icons"),
                hint: "Title"
            )
        )
        .openCodeTheme()
}
