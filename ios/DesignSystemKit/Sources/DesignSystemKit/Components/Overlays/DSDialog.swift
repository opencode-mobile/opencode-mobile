import SwiftUI

/// A question or message the user has to answer before going on. This is the open dialog with its
/// scrim; it fills the view it is in. Screens open one with `dsDialog(isPresented:)`.
public struct DSDialog: View {
    public enum Kind: String, CaseIterable, Sendable { case alert, confirm, destructive }
    private enum Align: String, CaseIterable { case start, center }
    private enum Actions: String, CaseIterable { case row, stack }

    private let title: String
    private let message: String
    private let kind: Kind
    private let leadingAction: DSOverlayAction?
    private let actions: [DSOverlayAction]
    private let dismissLabel: String?
    private let onDismiss: () -> Void
    /// Of the area it is in.
    @State private var height: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - message: The catalogue's `body`.
    ///   - leadingAction: One more action for what stands apart from the answer, such as "Discard": at the start of a row
    ///     or at the end of a stack.
    ///   - dismissLabel: What VoiceOver reads for the area outside a `confirm` dialog, which closes it.
    ///   - actions: The main one last. It is `danger` in a `destructive` dialog, the others are secondary.
    public init(
        _ title: String,
        message: String,
        kind: Kind = .alert,
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction],
        dismissLabel: String? = nil,
        onDismiss: @escaping () -> Void = {}
    ) {
        self.title = title
        self.message = message
        self.kind = kind
        self.leadingAction = leadingAction
        self.actions = actions
        self.dismissLabel = dismissLabel
        self.onDismiss = onDismiss
    }

    public var body: some View {
        let style = theme.component("dialog")
        DSOverlayLayer(
            scrim: theme.colors.scrim,
            alignment: .center,
            transition: .opacity.combined(with: .offset(y: theme.space.md)),
            // The other kinds have to be answered.
            onTapOutside: kind == .confirm ? onDismiss : nil,
            onEscape: onDismiss,
            dismissLabel: dismissLabel
        ) {
            panel(style, isCentered: style.option("align", as: Align.self) == .center)
        }
        .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { height = $0 }
    }

    private func panel(_ style: DSComponentStyle, isCentered: Bool) -> some View {
        let alignment: Alignment = isCentered ? .center : .leading
        return DSOverlayColumn(room: max(0, height - (theme.space.xl + theme.space.screen) * 2), label: title, hugs: true) {
            Text(title)
                .dsTitleInk(style.text("titleText"))
                .dsTextStyle(style.text("titleText"))
                .accessibilityAddTraits(.isHeader)
                .frame(maxWidth: .infinity, alignment: alignment)
                .padding(.bottom, theme.space.sm)
        } content: {
            DSText(message, tone: .muted).frame(maxWidth: .infinity, alignment: alignment)
        } foot: {
            buttons(style, isCentered: isCentered)
                .dsTouchGap(horizontal: theme.space.md, vertical: theme.space.md)
                .padding(.top, theme.space.md + theme.space.sm)
        }
        .multilineTextAlignment(isCentered ? .center : .leading)
        .padding(theme.space.xl)
        .frame(maxWidth: theme.size.touch * 8, alignment: alignment)
        .dsBox(DSBox(
            theme.grounds.fill(.raised, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation")
        ))
        .padding(theme.space.screen)
        .accessibilityElement(children: .contain)
    }

    /// A row that does not fit, with long labels or large text, becomes a stack.
    @ViewBuilder private func buttons(_ style: DSComponentStyle, isCentered: Bool) -> some View {
        switch style.option("actions", as: Actions.self) {
        case .stack: stack(size: .regular)
        case .row:
            if let leadingAction {
                DSLeadingActions(leading: leadingAction, actions: answers, onDismiss: onDismiss)
            } else {
                row(isCentered: isCentered)
            }
        }
    }

    private func row(isCentered: Bool) -> some View {
        ViewThatFits(in: .horizontal) {
            HStack(spacing: theme.space.md) {
                ForEach(answers.indices, id: \.self) { button(answers[$0], size: .compact, width: isCentered ? .fill : .hug) }
            }
            .frame(maxWidth: .infinity, alignment: isCentered ? .center : .trailing)
            stack(size: .compact)
        }
    }

    private func stack(size: DSButton.Size) -> some View {
        VStack(spacing: theme.space.md) {
            ForEach(stacked.indices, id: \.self) { button(stacked[$0], size: size, width: .fill) }
        }
    }

    /// The actions with the emphasis of their place. The main one is last.
    private var answers: [DSOverlayAction] {
        actions.enumerated().map { index, action in
            action.with(index < actions.count - 1 ? .secondary : kind == .destructive ? .danger : .primary)
        }
    }

    /// From top to bottom: the main action, the others, then the leading one.
    var stacked: [DSOverlayAction] { answers.reversed() + (leadingAction.map { [$0] } ?? []) }

    private func button(_ action: DSOverlayAction, size: DSButton.Size, width: DSButton.Width) -> DSButton {
        action.button(or: .secondary, size: size, width: width, onDismiss: onDismiss)
    }
}

public extension View {
    /// Opens a Dialog over the window. Its buttons and Escape close it; a tap on the scrim only closes a `confirm`.
    func dsDialog(
        isPresented: Binding<Bool>,
        title: String,
        message: String,
        kind: DSDialog.Kind = .alert,
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction],
        dismissLabel: String? = nil
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .standard) {
            DSDialog(
                title, message: message, kind: kind, leadingAction: leadingAction, actions: actions, dismissLabel: dismissLabel
            ) { isPresented.wrappedValue = false }
        })
    }
}
