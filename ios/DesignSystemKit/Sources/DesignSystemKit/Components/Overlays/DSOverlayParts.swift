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
    @ViewBuilder let panel: Panel
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsOverlayPhase) private var phase
    @Environment(\.accessibilityReduceMotion) private var reduceMotion

    var body: some View {
        ZStack(alignment: alignment) {
            if phase != .hidden {
                scrimLayer.transition(.opacity)
                panel.transition(reduceMotion ? .opacity : transition)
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
        let color = scrim.ignoresSafeArea().contentShape(Rectangle())
        if let onTapOutside {
            color.onTapGesture(perform: onTapOutside)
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
    @ViewBuilder let overlay: () -> Overlay
    @State private var isMounted = false
    @Namespace private var id
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsHasOverlayHost) private var hasHost

    func body(content: Content) -> some View {
        host(content)
            .onChange(of: isPresented, initial: true) { if isPresented { mount(true) } }
            .onChange(of: isMounted) { if !isMounted, isPresented { isPresented = false } }
    }

    @ViewBuilder private func host(_ content: Content) -> some View {
        let stage = DSOverlayStage(isPresented: $isPresented, speed: speed, isModal: !hasHost, unmount: { mount(false) }, overlay: overlay)
            .environment(\.dsTheme, theme)
            .dsTheme(style: theme.style, themeID: theme.colorTheme.id, dark: theme.isDark)
        if hasHost {
            content.transformPreference(DSHostedOverlays.self) { overlays in
                if isMounted { overlays.append(DSHostedOverlay(id: id, view: AnyView(stage))) }
            }
        } else {
            #if os(iOS)
                content.fullScreenCover(isPresented: $isMounted) { stage.presentationBackground(.clear) }
            #else
                content.overlay { if isMounted { stage } }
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
    /// Hides everything outside the overlay from VoiceOver. A host hides only its own content.
    let isModal: Bool
    let unmount: () -> Void
    @ViewBuilder let overlay: () -> Overlay
    @State private var isShown = false
    @Environment(\.dsTheme) private var theme

    var body: some View {
        overlay()
            .environment(\.dsOverlayPhase, isShown ? .shown : .hidden)
            .frame(maxWidth: .infinity, maxHeight: .infinity)
            .accessibilityElement(children: .contain)
            .accessibilityAddTraits(isModal ? .isModal : [])
            .onChange(of: isPresented, initial: true) { animate() }
    }

    private func animate() {
        withAnimation(theme.motion.animation(speed), completionCriteria: .logicallyComplete) {
            isShown = isPresented
        } completion: {
            // It may have been opened again while it was leaving.
            if !isPresented { unmount() }
        }
    }
}

// MARK: Host

public extension View {
    /// Sheets, dialogs and menus opened inside stay in this view's area and block only this view, so what is
    /// around it can still be used. Without a host they cover the window, which is right for an app; this is
    /// for showing a whole screen as a part of another, as the playground does.
    func dsOverlayHost() -> some View { modifier(DSOverlayHost()) }
}

private struct DSOverlayHost: ViewModifier {
    @State private var isCovered = false

    func body(content: Content) -> some View {
        content
            .environment(\.dsHasOverlayHost, true)
            .dsBusy(isCovered)
            .accessibilityHidden(isCovered)
            .overlayPreferenceValue(DSHostedOverlays.self) { overlays in
                ZStack { ForEach(overlays) { $0.view } }
                    .onChange(of: overlays.isEmpty, initial: true) { isCovered = !overlays.isEmpty }
            }
    }
}

private struct DSHostedOverlay: Identifiable {
    let id: Namespace.ID
    let view: AnyView
}

private struct DSHostedOverlays: PreferenceKey {
    static var defaultValue: [DSHostedOverlay] { [] }
    static func reduce(value: inout [DSHostedOverlay], nextValue: () -> [DSHostedOverlay]) { value += nextValue() }
}

private extension EnvironmentValues {
    @Entry var dsHasOverlayHost = false
}

/// Gives its one child the size it wants, up to `maxWidth` and the offered space. A scroll view inside
/// is as tall as its content until that no longer fits.
struct DSHug: Layout {
    var minWidth: CGFloat = 0
    var maxWidth: CGFloat = .infinity
    var fillsWidth = false

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        guard let child = subviews.first else { return .zero }
        let room = min(maxWidth, proposal.width ?? maxWidth)
        let width = fillsWidth && room.isFinite
            ? room
            : min(max(minWidth, child.sizeThatFits(.unspecified).width.rounded(.up)), room)
        let height = child.sizeThatFits(ProposedViewSize(width: width, height: nil)).height
        return CGSize(width: width, height: min(height, proposal.height ?? height))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews.first?.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
    }
}

/// Where a menu or tooltip goes next to the element it belongs to.
struct DSAnchoredPlacement {
    enum Alignment { case start, center }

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
        let x = switch alignment {
        case .center: anchor.midX - size.width / 2
        case .start: isRightToLeft ? anchor.maxX - size.width : anchor.minX
        }
        return CGPoint(
            x: max(area.minX + margin, min(x, area.maxX - margin - size.width)),
            y: max(area.minY, min(y, area.maxY - size.height))
        )
    }
}

/// Places its one child next to `anchor`, in an area as large as it is offered.
struct DSAnchoredLayout: Layout {
    let placement: DSAnchoredPlacement
    /// In the area's coordinates, counted from the left.
    let anchor: CGRect
    /// The part of the area's height the child may take. What is longer has to scroll.
    var heightShare: CGFloat = 1
    var matchesAnchorWidth = false

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize {
        proposal.replacingUnspecifiedDimensions()
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        guard let child = subviews.first else { return }
        let width = max(0, bounds.width - placement.margin * 2)
        let room = ProposedViewSize(width: matchesAnchorWidth ? min(width, anchor.width) : width, height: bounds.height * heightShare)
        let size = child.sizeThatFits(room)
        var origin = placement.origin(of: size, anchor: anchor, in: CGRect(origin: .zero, size: bounds.size))
        // Layouts count from the leading edge, the anchor from the left.
        if placement.isRightToLeft { origin.x = bounds.width - origin.x - size.width }
        child.place(at: CGPoint(x: bounds.minX + origin.x, y: bounds.minY + origin.y), proposal: ProposedViewSize(size))
    }
}
