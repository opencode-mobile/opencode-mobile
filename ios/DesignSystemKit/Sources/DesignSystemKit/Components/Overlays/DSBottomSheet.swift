import SwiftUI

/// A panel that slides up from the bottom over the screen. This is the open sheet with its scrim; it
/// fills the view it is in, which has to clip it. Screens open one with `dsBottomSheet(isPresented:)`.
public struct DSBottomSheet<Content: View>: View {
    public typealias Detent = DSBottomSheetDetent
    public typealias Edge = DSBottomSheetEdge
    private enum FootPlace: String, CaseIterable { case edge, clear }
    private enum Grabber: String, CaseIterable { case bar, none }

    private let title: String
    private let accessibilityLabel: String?
    private let detent: Detent
    private let edge: Edge
    private let look: DSBottomSheetLook?
    private let leadingAction: DSOverlayAction?
    private let actions: [DSOverlayAction]
    private let dismissLabel: String?
    private let onDismiss: () -> Void
    private let content: Content
    private let headStart: DSBarAction?
    private let headEnd: [DSBarAction]
    private let headEndContent, foot: AnyView?
    /// How far the finger has moved the sheet down, nil when it is not dragged.
    @State private var drag: CGFloat?
    /// Goes back to false when the system cancels the drag too, which `onEnded` does not report.
    @GestureState private var isTouched = false
    @State private var isClosing = false
    /// Where the buttons of the head are, and whether the drag there is began on one.
    @State private var buttonFrames: [DSOverlayHead.Side: CGRect] = [:]
    @State private var isOnButton = false
    @State private var panelHeight: CGFloat = 0
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsOverlayPhase) private var phase
    @Environment(\.dsBarRoom) private var barRoom

    /// - Parameters:
    ///   - title: With an empty one no heading is drawn. When there is no grabber and no button in the head either, there is no
    ///     head, and the sheet cannot be dragged shut.
    ///   - accessibilityLabel: Names a sheet with an empty `title`.
    ///   - edge: `floating` keeps the sheet clear of the edges of the screen. `aboveBar` also puts it above the Tab Bar of the
    ///     Screen Scaffold around, which stays in use when the sheet was opened with `dsBottomSheet`.
    ///   - headStart: One icon button before the title.
    ///   - headEnd: One to three icon buttons after the title, such as a round close button.
    ///   - leadingAction: One more action for what stands apart from the answer, such as "Discard". With it all of them are
    ///     compact and in one row, this one at its start.
    ///   - dismissLabel: What VoiceOver reads for the area outside the sheet, which closes it.
    ///   - foot: Stays in view under the part that scrolls, above the `actions`.
    ///   - headEndContent: One compact Button after the title, in place of `headEnd`.
    public init<Foot: View, HeadEnd: View>(
        _ title: String,
        accessibilityLabel: String? = nil,
        detent: Detent = .content,
        edge: Edge = .attached,
        look: DSBottomSheetLook? = nil,
        headStart: DSBarAction? = nil,
        headEnd: [DSBarAction] = [],
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction] = [],
        dismissLabel: String? = nil,
        onDismiss: @escaping () -> Void = {},
        @ViewBuilder content: () -> Content,
        @ViewBuilder foot: () -> Foot = { EmptyView() },
        @ViewBuilder headEndContent: () -> HeadEnd = { EmptyView() }
    ) {
        self.title = title
        self.accessibilityLabel = accessibilityLabel
        self.detent = detent
        self.look = look
        self.leadingAction = leadingAction
        self.actions = actions
        self.dismissLabel = dismissLabel
        self.onDismiss = onDismiss
        self.content = content()
        self.edge = edge
        self.headStart = headStart
        self.headEnd = headEnd
        self.foot = Foot.self == EmptyView.self ? nil : AnyView(foot())
        self.headEndContent = HeadEnd.self == EmptyView.self ? nil : AnyView(headEndContent())
    }

    public var body: some View {
        let style = theme.component("bottomSheet", look: look)
        GeometryReader { area in
            // The panel runs on below the edge, so only its top corners and border show. One that floats shows them all.
            let isAttached = edge == .attached, bar = edge == .aboveBar ? barRoom : nil
            let overhang = isAttached ? area.safeAreaInsets.bottom + style.radius("radius").rounded(.up) + style.stroke("stroke") : 0
            let inset = isAttached ? 0 : style.space("inset"), isClear = edge == .floating && style.option("foot", as: FootPlace.self) == .clear
            // Clear of where a bar that floats at the foot of the page would stand, whether there is one or not.
            let below = inset + (bar?.height ?? 0) + (isClear ? theme.size.controlLg + inset : 0), leaves = isAttached ? overhang : area.safeAreaInsets.bottom + below
            let height = height(in: area.size.height, below: below)
            DSOverlayLayer(
                scrim: theme.colors.scrim,
                alignment: .bottom,
                transition: .move(edge: .bottom).combined(with: .offset(y: leaves)),
                onTapOutside: onDismiss,
                onEscape: onDismiss,
                dismissLabel: dismissLabel,
                freeEnd: bar?.isDocked == true ? bar?.height : nil
            ) {
                panel(style, room: height ?? max(0, area.size.height - theme.space.xl - below))
                    .frame(height: height)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { panelHeight = $0 }
                    .padding(.bottom, overhang)
                    .dsBox(box(style, clips: !isAttached))
                    .padding(.bottom, -overhang)
                    .frame(maxWidth: theme.size.touch * 12)
                    .offset(y: offset)
                    .padding(.top, theme.space.xl)
                    .padding(.horizontal, inset)
                    .padding(.bottom, below)
            }
            .clipShape(DSAllButEnd(end: bar?.isDocked == true ? bar?.height ?? 0 : -10000))
        }
    }

    private func box(_ style: DSComponentStyle, clips: Bool) -> DSBox {
        DSBox(
            theme.grounds.fill(.raised, stroke: style.stroke("stroke")),
            radius: style.radius("radius"),
            elevation: style.elevation("elevation"),
            clipsContent: clips
        ).glass(style.isGlass("material", in: glassRoom), holds: .words)
    }

    /// Nil lets the content decide.
    private func height(in available: CGFloat, below: CGFloat) -> CGFloat? {
        switch detent {
        case .content: nil
        case .half: min(available / 2, max(0, available - theme.space.xl - below))
        case .full: max(0, available - theme.space.xl - below)
        }
    }

    private func panel(_ style: DSComponentStyle, room: CGFloat) -> some View {
        let hasHead = !title.isEmpty || hasGrabber(style) || hasButtons
        return DSOverlayColumn(room: room, label: name, hugs: detent == .content) {
            if hasHead { head(style) }
        } content: {
            VStack(alignment: .leading, spacing: 0) { content }
                .environment(\.dsSheetMargin, style.space("padX"))
                .frame(maxWidth: .infinity, alignment: .leading)
                .padding(.top, hasHead ? theme.space.xs : theme.space.sm)
                .padding(.horizontal, style.space("padX"))
                .padding(.bottom, theme.space.lg)
                .environment(\.dsPreviewState, nil)
        } foot: {
            if !actions.isEmpty || leadingAction != nil || foot != nil { buttons(style).environment(\.dsPreviewState, nil) }
        }
        .frame(maxWidth: .infinity)
        .accessibilityElement(children: .contain)
        .accessibilityLabel(name)
    }

    private var name: String { title.isEmpty ? accessibilityLabel ?? "" : title }
    private var hasButtons: Bool { headStart != nil || !headEnd.isEmpty || headEndContent != nil }
    private func hasGrabber(_ style: DSComponentStyle) -> Bool { style.option("grabber", as: Grabber.self) == .bar }

    private func head(_ style: DSComponentStyle) -> some View {
        let hasGrabber = hasGrabber(style)
        return VStack(spacing: theme.space.md) {
            if hasGrabber {
                dsShape(theme.shape.full)
                    .fill(isDragging ? theme.colors.textMuted : theme.colors.borderStrong)
                    .frame(width: theme.size.controlSm, height: theme.space.xs)
                    .accessibilityHidden(true)
            }
            if hasButtons {
                DSOverlayHead(
                    title: title, text: style.text("titleText"), start: headStart, end: headEndContent == nil ? headEnd : [], endContent: headEndContent
                ) { side, frame in if drag == nil { buttonFrames[side] = frame } }
            } else if !title.isEmpty {
                Text(title)
                    .dsTitleInk(style.text("titleText"))
                    .dsTextStyle(style.text("titleText"))
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .accessibilityAddTraits(.isHeader)
            }
        }
        .padding(.top, hasGrabber ? theme.space.sm : theme.space.lg)
        .padding(.horizontal, style.space("padX"))
        .padding(.bottom, theme.space.md)
        .contentShape(Rectangle())
        // Dragging the head is for a finger, so the keyboard does not stop there.
        .accessibilityRespondsToUserInteraction(false)
        .gesture(dragging, including: phase == .still ? .subviews : .all)
        .onChange(of: isTouched) {
            guard !isTouched else { return }
            isOnButton = false
            guard !isClosing else { return }
            withAnimation(theme.motion.animation(.standard)) { drag = nil }
        }
    }

    private func buttons(_ style: DSComponentStyle) -> some View {
        VStack(spacing: theme.space.sm) {
            foot.frame(maxWidth: .infinity)
            if let leadingAction {
                DSLeadingActions(leading: leadingAction, actions: actions.map { $0.with(.primary) }, onDismiss: onDismiss)
            } else {
                ForEach(actions.indices, id: \.self) { actions[$0].button(or: .primary, width: .fill, onDismiss: onDismiss) }
            }
        }
        .padding(.top, theme.space.sm)
        .padding(.horizontal, style.space("padX"))
        .padding(.bottom, theme.space.xl)
    }

    // MARK: Dragging

    private var isDragging: Bool { drag != nil || previewState == .pressed }
    private var offset: CGFloat { drag ?? (previewState == .pressed ? theme.size.controlLg : 0) }

    /// Past a quarter of its height, or thrown that far, the sheet closes.
    private var dragging: some Gesture {
        DragGesture(coordinateSpace: .global)
            .updating($isTouched) { _, isTouched, _ in isTouched = true }
            .onChanged { value in
                if drag == nil, buttonFrames.values.contains(where: { $0.contains(value.startLocation) }) { isOnButton = true }
                if !isOnButton { drag = max(0, value.translation.height) }
            }
            .onEnded { value in
                guard !isOnButton, max(value.translation.height, value.predictedEndTranslation.height) > panelHeight / 4 else { return }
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
public enum DSBottomSheetEdge: String, CaseIterable, Sendable { case attached, floating, aboveBar }

public extension View {
    /// Opens a Bottom Sheet over the window. Its buttons, a tap on the scrim, a drag down and Escape close it.
    func dsBottomSheet(
        isPresented: Binding<Bool>,
        title: String,
        accessibilityLabel: String? = nil,
        detent: DSBottomSheetDetent = .content,
        edge: DSBottomSheetEdge = .attached,
        look: DSBottomSheetLook? = nil,
        headStart: DSBarAction? = nil,
        headEnd: [DSBarAction] = [],
        leadingAction: DSOverlayAction? = nil,
        actions: [DSOverlayAction] = [],
        dismissLabel: String? = nil,
        @ViewBuilder content: @escaping () -> some View,
        @ViewBuilder foot: @escaping () -> some View = { EmptyView() },
        @ViewBuilder headEndContent: @escaping () -> some View = { EmptyView() }
    ) -> some View {
        modifier(DSOverlayPresenter(isPresented: isPresented, speed: .slow, isAboveBar: edge == .aboveBar) {
            DSBottomSheet(
                title, accessibilityLabel: accessibilityLabel, detent: detent, edge: edge, look: look, headStart: headStart, headEnd: headEnd, leadingAction: leadingAction, actions: actions,
                dismissLabel: dismissLabel, onDismiss: { isPresented.wrappedValue = false }, content: content, foot: foot, headEndContent: headEndContent
            )
        })
    }
}
