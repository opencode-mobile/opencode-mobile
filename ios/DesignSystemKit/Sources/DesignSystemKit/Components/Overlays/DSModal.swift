import SwiftUI

/// A page over the app for one task, closed when it is done. This is the open modal with its scrim; it fills the view
/// it is in, which has to clip it. Screens open one with `dsModal(isPresented:)`.
public struct DSModal<Content: View, Action: View>: View {
    public typealias Leading = DSModalLeading
    private enum Cover: String, CaseIterable { case full, card }
    private enum TitleText: String, CaseIterable { case auto, heading, bodyStrong, label }

    private let title: String
    private let leading: Leading
    private let leadingLabel: String
    private let look: DSModalLook?
    private let barAction: DSBarAction?
    private let actions: [DSOverlayAction]
    private let onDismiss: () -> Void
    private let action: Action
    private let headEnd: [DSBarAction]
    private let foot: AnyView?
    private let content: Content
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsOverlayPhase) private var phase

    /// - Parameters:
    ///   - leadingLabel: What VoiceOver reads for the leading button, which closes the modal.
    ///   - barAction: One icon button at the end of the bar.
    ///   - headEnd: One to three icon buttons at the end of the bar, in place of `barAction` and `action`.
    ///   - actions: Buttons at the foot. Each runs and closes. A form has these or one action in the bar, not both.
    ///   - action: One compact Button at the end of the bar, in place of `barAction`. It closes the modal itself.
    ///   - foot: Stays in view under the part that scrolls, above the `actions`.
    public init<Foot: View>(
        _ title: String,
        leading: Leading = .close,
        leadingLabel: String,
        look: DSModalLook? = nil,
        barAction: DSBarAction? = nil,
        headEnd: [DSBarAction] = [],
        actions: [DSOverlayAction] = [],
        onDismiss: @escaping () -> Void = {},
        @ViewBuilder action: () -> Action = { EmptyView() },
        @ViewBuilder content: () -> Content,
        @ViewBuilder foot: () -> Foot = { EmptyView() }
    ) {
        self.title = title
        self.leading = leading
        self.leadingLabel = leadingLabel
        self.look = look
        self.barAction = barAction
        self.actions = actions
        self.onDismiss = onDismiss
        self.action = action()
        self.content = content()
        self.headEnd = headEnd
        self.foot = Foot.self == EmptyView.self ? nil : AnyView(foot())
    }

    public var body: some View {
        let style = theme.grounds.component("modal", look: look)
        let isCard = style.option("cover", as: Cover.self) == .card
        let fill = style.option("fill") == "quiet" ? theme.grounds.colors[.surfaceQuiet] : style.color("fill")
        GeometryReader { area in
            // The card runs on below the edge, so only its top corners show.
            let overhang = area.safeAreaInsets.bottom + style.radius("radius").rounded(.up)
            let above = isCard ? max(0, theme.space.xl - area.safeAreaInsets.top) : 0
            DSOverlayLayer(
                scrim: theme.colors.scrim, alignment: .bottom, transition: .move(edge: .bottom).combined(with: .offset(y: overhang + area.safeAreaInsets.top)),
                onTapOutside: nil, onEscape: onDismiss, isInstantWhenReduced: true
            ) {
                // One tree for both, so what is typed stays when the style changes.
                panel(style, top: isCard ? theme.space.sm : 0, room: max(0, area.size.height - above))
                    .padding(.bottom, isCard ? overhang : 0)
                    .background { fill.ignoresSafeArea(edges: isCard ? [] : .all) }
                    .clipShape(DSOptionalClip(shape: isCard ? dsShape(style.radius("radius")) : nil))
                    .padding(.bottom, isCard ? -overhang : 0)
                    .frame(maxWidth: isCard ? widest : .infinity)
                    .padding(.top, above)
            }
        }
    }

    private var widest: CGFloat { theme.size.touch * 14 }

    private func panel(_ style: DSComponentStyle, top: CGFloat, room: CGFloat) -> some View {
        let padX = style.space("padX")
        return DSOverlayColumn(room: room, label: title, hugs: false) {
            bar(style)
            .environment(\.dsPageMargin, padX)
            .environment(\.dsTheme, barTheme(style))
            .environment(\.dsScreenIsScrolled, false)
            .padding(.top, top)
        } content: {
            VStack(alignment: .leading, spacing: 0) { content }
                .frame(maxWidth: widest, alignment: .leading)
                .padding(.top, theme.space.md)
                .padding(.horizontal, padX)
                .padding(.bottom, theme.space.xl)
                .frame(maxWidth: .infinity)
                .environment(\.dsScreenMargin, padX)
                .environment(\.dsBleed, 0)
                .background { if phase == .shown { DSFirstFieldFocus() } }
        } foot: {
            if !actions.isEmpty || foot != nil { buttons(padX).frame(maxWidth: .infinity) }
        }
        .scrollDismissesKeyboard(.interactively)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(title)
    }

    private func bar(_ style: DSComponentStyle) -> DSTopBar {
        var bar = DSTopBar(
            title, leading: leading == .close ? .close : .back, leadingLabel: leadingLabel, actions: headEnd.isEmpty ? barAction.map { [$0] } ?? [] : headEnd,
            onLeading: onDismiss, actionsContent: { if headEnd.isEmpty { action } }
        )
        bar.hasTopGap = style.option("cover", as: Cover.self) == .full
        bar.titleText = switch style.option("titleText", as: TitleText.self) {
        case .auto: nil
        case .heading: theme.type.heading
        case .bodyStrong: theme.type.bodyStrong
        case .label: theme.type.label
        }
        return bar
    }

    private func barTheme(_ style: DSComponentStyle) -> DSTheme {
        let theme = theme.overriding("topBar", ["fill": "transparent", "titleAlign": style.option("titleAlign")])
        return headEnd.isEmpty ? theme : theme.overriding("topBar", ["actionMaterial": "solid"])
    }

    private func buttons(_ padX: CGFloat) -> some View {
        VStack(spacing: theme.space.sm) {
            foot.frame(maxWidth: .infinity)
            ForEach(actions.indices, id: \.self) { actions[$0].button(or: .primary, width: .fill, onDismiss: onDismiss) }
        }
        .frame(maxWidth: widest)
        .padding(.top, theme.space.sm)
        .padding(.horizontal, padX)
        .padding(.bottom, theme.space.xl)
    }
}

public enum DSModalLeading: String, CaseIterable, Sendable { case close, back }

public extension View {
    /// Opens a Modal over the window. Its leading button, its foot actions and Escape close it; a tap outside does not,
    /// since a form could be lost. Focus goes to the first field of the content.
    func dsModal(
        isPresented: Binding<Bool>,
        title: String,
        leading: DSModalLeading = .close,
        leadingLabel: String,
        look: DSModalLook? = nil,
        barAction: DSBarAction? = nil,
        headEnd: [DSBarAction] = [],
        actions: [DSOverlayAction] = [],
        @ViewBuilder action: @escaping () -> some View = { EmptyView() },
        @ViewBuilder content: @escaping () -> some View,
        @ViewBuilder foot: @escaping () -> some View = { EmptyView() }
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .slow, isInstantWhenReduced: true) {
            DSModal(
                title, leading: leading, leadingLabel: leadingLabel, look: look, barAction: barAction, headEnd: headEnd, actions: actions,
                onDismiss: { isPresented.wrappedValue = false }, action: action, content: content, foot: foot
            )
        })
    }
}

/// Puts the cursor in the first text field that lies in the place of this view.
private struct DSFirstFieldFocus: View {
    var body: some View {
        #if os(iOS)
            DSFirstFieldFinder().accessibilityHidden(true)
        #endif
    }
}

#if os(iOS)
    private struct DSFirstFieldFinder: UIViewRepresentable {
        func makeUIView(context _: Context) -> Finder { Finder() }
        func updateUIView(_: Finder, context _: Context) {}

        final class Finder: UIView {
            override func didMoveToWindow() {
                super.didMoveToWindow()
                isUserInteractionEnabled = false
                // The fields come into the window with this view, in no known order.
                Task { [weak self] in self?.focusFirstField() }
            }

            private func focusFirstField() {
                guard let window, let root = sequence(first: self as UIResponder, next: \.next).first(where: { $0 is UIViewController }) as? UIViewController
                else { return }
                let area = convert(bounds, to: window)
                fields(in: root.view)
                    .map { ($0, $0.convert($0.bounds, to: window)) }
                    // A page behind the modal is disabled, and so are its fields.
                    .filter { $0.0.canBecomeFirstResponder && $0.1.intersects(area) }
                    .min { ($0.1.minY, $0.1.minX) < ($1.1.minY, $1.1.minX) }?
                    .0.becomeFirstResponder()
            }

            private func fields(in view: UIView) -> [UIView] {
                if let field = view as? UITextField { return field.isEnabled && field.isUserInteractionEnabled ? [field] : [] }
                if let field = view as? UITextView { return field.isEditable ? [field] : [] }
                return view.subviews.flatMap(fields)
            }
        }
    }
#endif
