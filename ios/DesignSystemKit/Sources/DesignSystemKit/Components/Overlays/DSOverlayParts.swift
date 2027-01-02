import SwiftUI

/// One button of a Bottom Sheet or Dialog. It runs its action and closes the overlay.
public struct DSOverlayAction {
    let label: String
    let emphasis: DSButton.Emphasis?
    let action: () -> Void

    /// Without an `emphasis` the overlay picks one that fits the button's place.
    public init(_ label: String, emphasis: DSButton.Emphasis? = nil, action: @escaping () -> Void = {}) {
        self.label = label
        self.emphasis = emphasis
        self.action = action
    }
}

/// The actions of an overlay that has a leading one: it at the start, the others at the end, or on a line below.
struct DSLeadingActions: View {
    let leading: DSOverlayAction
    let actions: [DSOverlayAction]
    let onDismiss: () -> Void

    var body: some View {
        DSSplitRow { button(leading) } end: { ForEach(actions.indices, id: \.self) { button(actions[$0]) } }
    }

    private func button(_ action: DSOverlayAction) -> DSButton { action.button(or: .secondary, size: .compact, onDismiss: onDismiss) }
}

extension DSOverlayAction {
    @MainActor func button(or emphasis: DSButton.Emphasis, size: DSButton.Size = .regular, width: DSButton.Width = .hug, onDismiss: @escaping () -> Void) -> DSButton {
        DSButton(label, emphasis: self.emphasis ?? emphasis, size: size, width: width) {
            action()
            onDismiss()
        }
    }

    /// With an emphasis of its own when it names none.
    func with(_ emphasis: DSButton.Emphasis) -> DSOverlayAction { DSOverlayAction(label, emphasis: self.emphasis ?? emphasis, action: action) }
}

/// Where an overlay is between closed and open.
enum DSOverlayPhase {
    /// Drawn in place, as the playground does. Nothing moves and nothing blocks the screen.
    case still
    case hidden, shown
}

extension EnvironmentValues {
    @Entry var dsOverlayPhase = DSOverlayPhase.still
}

/// The scrim and the panel on it. The panel enters and leaves with `transition`.
struct DSOverlayLayer<Panel: View>: View {
    let scrim: Color
    let alignment: Alignment
    let transition: AnyTransition
    /// Runs for a tap outside the panel. Nil when the user has to answer first.
    let onTapOutside: (() -> Void)?
    /// Runs for the Escape key and VoiceOver's escape gesture.
    let onEscape: () -> Void
    /// What VoiceOver reads for the area outside. Without it that area is silent, and the escape gesture closes.
    var dismissLabel: String?
    /// Whether a drag outside, which would scroll the page, closes it as a tap does.
    var closesOnDrag = false
    /// With reduced motion the panel is there at once, and does not fade.
    var isInstantWhenReduced = false
    /// How fast the scrim fades, when that is not the panel's own speed.
    var scrimSpeed: DSMotion.Speed?
    /// How much of the end of the area the scrim leaves free.
    var freeEnd: CGFloat?
    @ViewBuilder let panel: Panel
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsOverlayPhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack(alignment: alignment) {
            if phase != .hidden {
                // The free end takes no taps either.
                scrimLayer.padding(.bottom, freeEnd ?? 0).transition(scrimSpeed.map { .opacity.animation(isInstantWhenReduced && reduceMotion ? nil : theme.motion.animation($0)) } ?? .opacity)
                panel.transition(!reduceMotion ? transition : isInstantWhenReduced ? .identity : .opacity)
            }
            if phase != .still {
                Button("", action: onEscape)
                    .keyboardShortcut(.cancelAction)
                    .frame(width: 0, height: 0)
                    .opacity(0)
                    .accessibilityHidden(true)
            }
        }
        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: alignment)
        .accessibilityAction(.escape, onEscape)
    }

    @ViewBuilder private var scrimLayer: some View {
        let color = scrim.ignoresSafeArea(edges: freeEnd == nil ? .all : [.top, .horizontal]).contentShape(Rectangle())
        if let onTapOutside {
            color.onTapGesture(perform: onTapOutside)
                .gesture(DragGesture().onChanged { _ in onTapOutside() }, including: closesOnDrag ? .all : .subviews)
                .dsTakesSideDrags(closesOnDrag)
                .accessibilityElement()
                .accessibilityLabel(dismissLabel ?? "")
                .accessibilityAddTraits(.isButton)
                .accessibilitySortPriority(-1)
                .accessibilityHidden(dismissLabel == nil)
                // Only for VoiceOver. With Full Keyboard Access it would be the one stop and keep Tab off the panel.
                .accessibilityRespondsToUserInteraction(false)
        } else {
            color.accessibilityHidden(true)
        }
    }
}

/// Shows an overlay over the whole window, or inside the `dsOverlayHost` around. Over the window the system's
/// full screen cover gives the modal behaviour; it is clear and does not animate, so all that shows is the
/// overlay itself.
struct DSOverlayPresenter<Overlay: View>: ViewModifier {
    @Binding var isPresented: Bool
    let speed: DSMotion.Speed
    /// With reduced motion it opens and closes at once.
    var isInstantWhenReduced = false
    /// Shown by the Screen Scaffold around, when it has a Tab Bar, which stays in use.
    var isAboveBar = false
    @ViewBuilder let overlay: () -> Overlay
    @State private var isMounted = false
    /// Whether this is attached to a Screen Scaffold with a Tab Bar, and not to something in its page.
    @State private var isRoundBar = false
    @Namespace private var id
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsHasOverlayHost) private var hasHost
    @Environment(\.dsHasBarForSheet) private var hasBar
    @Environment(\.dsOverlayPane) private var pane

    func body(content: Content) -> some View {
        host(content)
            .onChange(of: isPresented, initial: true) { if isPresented { mount(true) } }
            .onChange(of: isMounted) { if !isMounted, isPresented { isPresented = false } }
    }

    /// The scaffold inside shows the sheet.
    private var goesInside: Bool { isAboveBar && !hasBar && isRoundBar }

    @ViewBuilder private func host(_ content: Content) -> some View {
        let stage = DSOverlayStage(
            isPresented: $isPresented, speed: speed, isInstantWhenReduced: isInstantWhenReduced, isModal: !hasHost && !(isAboveBar && hasBar) && !goesInside,
            unmount: { mount(false) }, overlay: overlay
        )
            // Not inside the surface it was opened from, which may be glass.
            .environment(\.dsTheme, theme.offGlass)
            .environment(\.dsIsInPage, false)
            .dsTheme(style: theme.style, themeID: theme.colorTheme.id, dark: theme.isDark)
        let sheet = DSBarSheets.Sheet(overlay: DSHostedOverlay(id: id, view: AnyView(stage), pane: nil)) { isPresented = false }
        if isAboveBar, hasBar {
            content.transformPreference(DSBarSheets.self) { sheets in
                if isMounted { sheets.append(sheet) }
            }
        } else if isAboveBar {
            alone(
                content.environment(\.dsSheetsFromOutside, isMounted && isRoundBar ? [sheet] : [])
                    .onPreferenceChange(DSBarsForSheets.self) { bars in Task { @MainActor in isRoundBar = bars == 1 } },
                stage
            )
        } else {
            alone(content, stage)
        }
    }

    /// Over the window or in the host around, unless a scaffold inside shows it.
    @ViewBuilder private func alone(_ content: some View, _ stage: some View) -> some View {
        let isHere = isMounted && !goesInside
        if hasHost {
            content.transformPreference(DSHostedOverlays.self) { overlays in
                if isHere { overlays.append(DSHostedOverlay(id: id, view: AnyView(stage), pane: pane)) }
            }
        } else {
            #if os(iOS)
                content.fullScreenCover(isPresented: Binding { isHere } set: { if !$0, !goesInside { isMounted = false } }) { stage.presentationBackground(.clear) }
            #else
                content.overlay { if isHere { stage } }
            #endif
        }
    }

    private func mount(_ mounted: Bool) {
        var transaction = Transaction()
        transaction.disablesAnimations = true
        withTransaction(transaction) { isMounted = mounted }
    }
}

/// Animates the overlay in once it is on screen, and out before it leaves.
private struct DSOverlayStage<Overlay: View>: View {
    @Binding var isPresented: Bool
    let speed: DSMotion.Speed
    let isInstantWhenReduced: Bool
    /// Hides everything outside the overlay from VoiceOver. A host hides only its own content.
    let isModal: Bool
    let unmount: () -> Void
    @ViewBuilder let overlay: () -> Overlay
    @State private var isShown = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        overlay()
            .environment(\.dsOverlayPhase, isShown ? .shown : .hidden)
            // It lies over the panes and the side of the screen that opened it.
            .environment(\.dsPaneBack, nil).environment(\.dsPaneIsAlone, false).environment(\.dsHasSide, false)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityElement(children: .contain)
            .accessibilityAddTraits(isModal ? .isModal : [])
            .onChange(of: isPresented, initial: true) { animate() }
    }

    private func animate() {
        withAnimation(isInstantWhenReduced && reduceMotion ? nil : theme.motion.animation(speed), completionCriteria: .logicallyComplete) {
            isShown = isPresented
        } completion: {
            // It may have been opened again while it was leaving.
            if !isPresented { unmount() }
        }
    }
}

/// Gives its one child the size it wants, up to `maxWidth` and the offered space. A scroll view inside
/// is as tall as its content until that no longer fits.
struct DSHug: Layout {
    var minWidth: CGFloat = 0
    var maxWidth: CGFloat = .infinity
    var maxHeight: CGFloat = .infinity
    var fillsWidth = false

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard let child = subviews.first else { return .zero }
        let room = min(maxWidth, proposal.asksForLeast ? max(minWidth, child.leastWidth) : proposal.width ?? maxWidth)
        let width = fillsWidth && room.isFinite
            ? room
            : min(max(minWidth, child.sizeThatFits(.unspecified).width.rounded(.up)), room)
        let height = child.sizeThatFits(ProposedViewSize(width: width, height: nil)).height
        return CGSize(width: width, height: min(height, proposal.height ?? height, maxHeight))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}

/// Where a menu or tooltip goes next to the element it belongs to.
struct DSAnchoredPlacement {
    enum Alignment { case start, center, end }

    let edge: VerticalEdge
    let alignment: Alignment
    /// Between the element and the overlay.
    let gap: CGFloat
    /// Kept free at the edges of the area.
    let margin: CGFloat
    let isRightToLeft: Bool

    /// The overlay's top left corner. It changes sides when only the other one has room, and stays inside `area`.
    func origin(of size: CGSize, anchor: CGRect, in area: CGRect) -> CGPoint {
        let above = anchor.minY - gap - size.height
        let below = anchor.maxY + gap
        let fitsAbove = above >= area.minY
        let fitsBelow = below + size.height <= area.maxY
        let y = switch edge {
        case .top: fitsAbove || !fitsBelow ? above : below
        case .bottom: fitsBelow || !fitsAbove ? below : above
        }
        return CGPoint(x: left(of: size.width, anchor: anchor, in: area), y: max(area.minY, min(y, area.maxY - size.height)))
    }

    /// Where an overlay goes that is made shorter when it has no room: on its own edge when it fits there, else on the
    /// other one, else on the side with more room, as tall as that is. `endInset` is the room it leaves at the edge of the area, `gap` without one.
    /// It is never made lower than `least`, also where that leaves the area.
    func frame(of size: CGSize, anchor: CGRect, in area: CGRect, endInset: CGFloat? = nil, least: CGFloat = 0) -> CGRect {
        let taken = gap + (endInset ?? gap)
        let above = max(0, anchor.minY - area.minY - taken), below = max(0, area.maxY - anchor.maxY - taken)
        let own = edge == .top ? above : below, other = edge == .top ? below : above
        let isOnOwnEdge = size.height <= own || size.height > other && own >= other
        let height = min(size.height, max(least, isOnOwnEdge ? own : other))
        let isAbove = (edge == .top) == isOnOwnEdge
        return CGRect(
            x: left(of: size.width, anchor: anchor, in: area), y: isAbove ? anchor.minY - gap - height : anchor.maxY + gap,
            width: size.width, height: height
        )
    }

    /// How tall an overlay that is made shorter may be.
    func room(anchor: CGRect, in area: CGRect) -> CGFloat { max(0, anchor.minY - area.minY - gap * 2, area.maxY - anchor.maxY - gap * 2) }

    private func left(of width: CGFloat, anchor: CGRect, in area: CGRect) -> CGFloat {
        let x = switch alignment {
        case .center: anchor.midX - width / 2
        case .start: isRightToLeft ? anchor.maxX - width : anchor.minX
        case .end: isRightToLeft ? anchor.minX : anchor.maxX - width
        }
        return max(area.minX + margin, min(x, area.maxX - margin - width))
    }
}

/// Places its one child next to `anchor`, in an area as large as it is offered.
struct DSAnchoredLayout: Layout {
    let placement: DSAnchoredPlacement
    /// In the area's coordinates, counted from the left.
    let anchor: CGRect

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard let child = subviews.first else { return }
        let width = max(0, bounds.width - placement.margin * 2)
        let room = ProposedViewSize(width: width, height: bounds.height)
        let size = child.sizeThatFits(room)
        var origin = placement.origin(of: size, anchor: anchor, in: CGRect(origin: .zero, size: bounds.size))
        // Layouts count from the leading edge, the anchor from the left.
        if placement.isRightToLeft { origin.x = bounds.width - origin.x - size.width }
        child.place(at: CGPoint(x: bounds.minX + origin.x, y: bounds.minY + origin.y), proposal: ProposedViewSize(size))
    }
}

extension GeometryProxy {
    /// The height of the window of an overlay that keeps inside the safe areas.
    var windowHeight: CGFloat { size.height + safeAreaInsets.top + safeAreaInsets.bottom }
}

/// How tall a menu may get. A Context Menu has that of Menu.
struct DSMenuLimit: Equatable {
    private enum Tallest: String, CaseIterable { case share, room }

    /// A share of the whole window, with what the system's bars cover. Without end where the menu may have all the room on its side.
    let height: CGFloat
    /// How far the menu stays from the edge it grows towards.
    let endInset: CGFloat
    /// One item, which a menu always shows.
    let least: CGFloat

    init(_ theme: DSTheme, window: CGFloat) {
        let style = theme.component("menu")
        height = switch style.option("tallest", as: Tallest.self) {
        case .share: window * (style.between("tallestShare") ?? 0.6)
        case .room: .infinity
        }
        least = style.size("itemHeight")
        endInset = style.between("endInset") ?? theme.space.xs
    }
}

/// As `DSAnchoredLayout`, for a child that scrolls when neither side of the anchor has room for all of it.
struct DSAnchoredRoomLayout: Layout {
    let placement: DSAnchoredPlacement
    /// In the area's coordinates, counted from the left.
    let anchor: CGRect
    /// Nil lets the child take all the room on its side.
    var limit: DSMenuLimit?
    var matchesAnchorWidth = false

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard let child = subviews.first else { return }
        let width = max(0, bounds.width - placement.margin * 2)
        var size = child.sizeThatFits(ProposedViewSize(width: matchesAnchorWidth ? min(width, anchor.width) : width, height: nil))
        if let limit { size.height = min(size.height, limit.height) }
        var frame = placement.frame(of: size, anchor: anchor, in: CGRect(origin: .zero, size: bounds.size), endInset: limit?.endInset, least: limit?.least ?? 0)
        if placement.isRightToLeft { frame.origin.x = bounds.width - frame.maxX }
        child.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
    }
}
