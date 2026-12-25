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
    private let actions: [DSOverlayAction]
    private let dismissLabel: String?
    private let onDismiss: () -> Void
    @Environment(\.dsTheme) private var theme

    /// - Parameters:
    ///   - message: The catalogue's `body`.
    ///   - dismissLabel: What VoiceOver reads for the area outside a `confirm` dialog, which closes it.
    ///   - actions: The main one last. It is `danger` in a `destructive` dialog, the others are secondary.
    public init(
        _ title: String,
        message: String,
        kind: Kind = .alert,
        actions: [DSOverlayAction],
        dismissLabel: String? = nil,
        onDismiss: @escaping () -> Void = {}
    ) {
        self.title = title
        self.message = message
        self.kind = kind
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
    }

    private func panel(_ style: DSComponentStyle, isCentered: Bool) -> some View {
        let alignment: Alignment = isCentered ? .center : .leading
        return VStack(alignment: alignment.horizontal, spacing: theme.space.sm) {
            Text(title)
                .dsTextStyle(style.text("titleText"))
                .fixedSize(horizontal: false, vertical: true)
                .layoutPriority(1)
                .accessibilityAddTraits(.isHeader)
            DSHug(fillsWidth: true) {
                ScrollView {
                    DSText(message, tone: .muted).frame(maxWidth: .infinity, alignment: alignment)
                }
                .scrollBounceBehavior(.basedOnSize)
            }
            buttons(style, isCentered: isCentered)
                .dsTouchGap(horizontal: theme.space.md, vertical: theme.space.md)
                .padding(.top, theme.space.md)
                .fixedSize(horizontal: false, vertical: true)
                .layoutPriority(1)
        }
        .multilineTextAlignment(isCentered ? .center : .leading)
        .padding(theme.space.xl)
        .frame(maxWidth: theme.size.touch * 8, alignment: alignment)
        .dsBox(DSBox(
            theme.fill(.raised, stroke: style.stroke("stroke")),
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
            ViewThatFits(in: .horizontal) {
                HStack(spacing: theme.space.md) {
                    ForEach(actions.indices, id: \.self) { button($0, size: .compact, width: isCentered ? .fill : .hug) }
                }
                .frame(maxWidth: .infinity, alignment: isCentered ? .center : .trailing)
                stack(size: .compact)
            }
        }
    }

    private func stack(size: DSButton.Size) -> some View {
        VStack(spacing: theme.space.md) {
            ForEach(actions.indices.reversed(), id: \.self) { button($0, size: size, width: .fill) }
        }
    }

    private func button(_ index: Int, size: DSButton.Size, width: DSButton.Width) -> some View {
        let action = actions[index]
        let isMain = index == actions.count - 1
        let emphasis: DSButton.Emphasis = isMain ? (kind == .destructive ? .danger : .primary) : .secondary
        return DSButton(action.label, emphasis: action.emphasis ?? emphasis, size: size, width: width) {
            action.action()
            onDismiss()
        }
    }
}

public extension View {
    /// Opens a Dialog over the window. Its buttons and Escape close it; a tap on the scrim only closes a `confirm`.
    func dsDialog(
        isPresented: Binding<Bool>,
        title: String,
        message: String,
        kind: DSDialog.Kind = .alert,
        actions: [DSOverlayAction],
        dismissLabel: String? = nil
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .standard) {
            DSDialog(title, message: message, kind: kind, actions: actions, dismissLabel: dismissLabel) { isPresented.wrappedValue = false }
        })
    }
}
