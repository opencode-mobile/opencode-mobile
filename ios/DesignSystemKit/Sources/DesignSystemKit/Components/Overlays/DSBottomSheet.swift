import SwiftUI

/// A panel that slides up from the bottom over the screen. This is the open sheet with its scrim; it
/// fills the view it is in, which has to clip it. Screens open one with `dsBottomSheet(isPresented:)`.
public struct DSBottomSheet<Content: View>: View {
    public typealias Detent = DSBottomSheetDetent
    private enum Grabber: String, CaseIterable { case bar, none }

    private let title: String
    private let detent: Detent
    private let look: DSBottomSheetLook?
    private let leadingAction: DSOverlayAction?
    private let actions: [DSOverlayAction]
    private let dismissLabel: String?
    private let onDismiss: () -> Void
    private let content: Content
    /// How far the finger has moved the sheet down, nil when it is not dragged.
    @State private var drag: CGFloat?
    /// Goes back to false when the system cancels the drag too, which `onEnded` does not report.
    @GestureState private var isTouched = false
    @State private var isClosing = false
    @State private var panelHeight: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsOverlayPhase) private var phase

    /// - Parameters:
    ///   - leadingAction: One more action for what stands apart from the answer, such as "Discard". With it all of them are
    ///     compact and in one row, this one at its start.
    ///   - dismissLabel: What VoiceOver reads for the area outside the sheet, which closes it.
    public init(
        _ title: String,
        detent: Detent = .content,
        look: DSBottomSheetLook? = nil,
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction] = [],
        dismissLabel: String? = nil,
        onDismiss: @escaping () -> Void = {},
        @ViewBuilder content: () -> Content
    ) {
        self.title = title
        self.detent = detent
        self.look = look
        self.leadingAction = leadingAction
        self.actions = actions
        self.dismissLabel = dismissLabel
        self.onDismiss = onDismiss
        self.content = content()
    }

    public var body: some View {
        let style = theme.component("bottomSheet", look: look)
        GeometryReader { area in
            // The panel runs on below the edge, so only its top corners and border show.
            let overhang = area.safeAreaInsets.bottom + style.radius("radius").rounded(.up) + style.stroke("stroke")
            DSOverlayLayer(
                scrim: theme.colors.scrim,
                alignment: .bottom,
                transition: .move(edge: .bottom).combined(with: .offset(y: overhang)),
                onTapOutside: onDismiss,
                onEscape: onDismiss,
                dismissLabel: dismissLabel
            ) {
                panel(style, room: height(in: area.size.height) ?? max(0, area.size.height - theme.space.xl))
                    .frame(height: height(in: area.size.height))
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { panelHeight = $0 }
                    .padding(.bottom, overhang)
                    .dsBox(box(style))
                    .padding(.bottom, -overhang)
                    .frame(maxWidth: theme.size.touch * 12)
                    .offset(y: offset)
                    .padding(.top, theme.space.xl)
            }
        }
    }

    private func box(_ style: DSComponentStyle) -> DSBox {
        DSBox(
            theme.grounds.fill(.raised, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation")
        ).glass(style.isGlass("material", in: glassRoom), holds: .words)
    }

    /// Nil lets the content decide.
    private func height(in available: CGFloat) -> CGFloat? {
        switch detent {
        case .content: nil
        case .half: available / 2
        case .full: max(0, available - theme.space.xl)
        }
    }

    private func panel(_ style: DSComponentStyle, room: CGFloat) -> some View {
        DSOverlayColumn(room: room, label: title, hugs: detent == .content) {
            head(style)
        } content: {
            VStack(alignment: .leading, spacing: 0) { content }
                .environment(\.dsSheetMargin, theme.space.screen)
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, theme.space.xs)
                .padding(.horizontal, theme.space.screen)
                .padding(.bottom, theme.space.lg)
                .environment(\.dsPreviewState, nil)
        } foot: {
            if !actions.isEmpty || leadingAction != nil { buttons.environment(\.dsPreviewState, nil) }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .contain)
    }

    private func head(_ style: DSComponentStyle) -> some View {
        let hasGrabber = style.option("grabber", as: Grabber.self) == .bar
        return VStack(spacing: theme.space.md) {
            if hasGrabber {
                dsShape(theme.shape.full)
                    .fill(isDragging ? theme.colors.textMuted : theme.colors.borderStrong)
                    .frame(width: theme.size.controlSm, height: theme.space.xs)
                    .accessibilityHidden(true)
            }
            Text(title)
                .dsTextStyle(style.text("titleText"))
                .frame(maxWidth: .infinity, alignment: .leading)
                .accessibilityAddTraits(.isHeader)
        }
        .padding(.top, hasGrabber ? theme.space.sm : theme.space.lg)
        .padding(.horizontal, theme.space.screen)
        .padding(.bottom, theme.space.md)
        .contentShape(Rectangle())
        // Dragging the head is for a finger, so the keyboard does not stop there.
        .accessibilityRespondsToUserInteraction(false)
        .gesture(dragging, including: phase == .still ? .subviews : .all)
        .onChange(of: isTouched) {
            guard !isTouched, !isClosing else { return }
            withAnimation(theme.motion.animation(.standard)) { drag = nil }
        }
    }

    private var buttons: some View {
        VStack(spacing: theme.space.sm) {
            if let leadingAction {
                DSLeadingActions(leading: leadingAction, actions: actions.map { $0.with(.primary) }, onDismiss: onDismiss)
            } else {
                ForEach(actions.indices, id: \.self) { actions[$0].button(or: .primary, width: .fill, onDismiss: onDismiss) }
            }
        }
        .padding(.top, theme.space.sm)
        .padding(.horizontal, theme.space.screen)
        .padding(.bottom, theme.space.xl)
    }

    // MARK: Dragging

    private var isDragging: Bool { drag != nil || previewState == .pressed }
    private var offset: CGFloat { drag ?? (previewState == .pressed ? theme.size.controlLg : 0) }

    /// Past a quarter of its height, or thrown that far, the sheet closes.
    private var dragging: some Gesture {
        DragGesture(coordinateSpace: .global)
            .updating($isTouched) { _, isTouched, _ in isTouched = true }
            .onChanged { drag = max(0, $0.translation.height) }
            .onEnded { value in
                guard max(value.translation.height, value.predictedEndTranslation.height) > panelHeight / 4 else { return }
                isClosing = true
                onDismiss()
            }
    }
}

extension EnvironmentValues {
    /// The side padding of the sheet around, which its List Items reach into.
    @Entry var dsSheetMargin: CGFloat = 0
}

public enum DSBottomSheetDetent: String, CaseIterable, Sendable { case content, half, full }

public extension View {
    /// Opens a Bottom Sheet over the window. Its buttons, a tap on the scrim, a drag down and Escape close it.
    func dsBottomSheet(
        isPresented: Binding<Bool>,
        title: String,
        detent: DSBottomSheetDetent = .content,
        look: DSBottomSheetLook? = nil,
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction] = [],
        dismissLabel: String? = nil,
        @ViewBuilder content: @escaping () -> some View
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .slow) {
            DSBottomSheet(
                title, detent: detent, look: look, leadingAction: leadingAction, actions: actions, dismissLabel: dismissLabel,
                onDismiss: { isPresented.wrappedValue = false }, content: content
            )
        })
    }
}
