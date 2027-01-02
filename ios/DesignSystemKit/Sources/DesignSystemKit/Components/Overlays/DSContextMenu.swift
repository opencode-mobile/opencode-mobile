import SwiftUI
#if canImport(UIKit)
    import UIKit
#endif

/// A menu for one thing on the page, drawn as a Menu unless the style says otherwise. This is the open menu under its
/// `target`, in place. Screens give one to a List Item, a Card or a Media Tile with `dsContextMenu(sections:)`.
public struct DSContextMenu<Target: View>: View {
    private let sections: [[DSMenu.Item]]
    private let target: Target
    @State private var reach: CGFloat = 0
    @Environment(\.dsTheme) private var theme

    public init(_ sections: [[DSMenu.Item]], @ViewBuilder target: () -> Target) {
        self.sections = sections
        self.target = target()
    }

    public var body: some View {
        let isRaised = theme.liftsContextTarget
        VStack(alignment: .leading, spacing: theme.space.xs) {
            target
                .dsPreviewState(isRaised ? nil : .pressed)
                .dsPressIsOnlyTint(!isRaised)
                .onPreferenceChange(DSRowReach.self) { reach in Task { @MainActor in self.reach = reach } }
                .modifier(DSLifted(isOn: isRaised, reach: reach))
            DSContextMenu.menu(sections) {}.padding(.leading, -reach)
        }
        .background {
            if isRaised { theme.colors.scrim.padding(-1000).accessibilityHidden(true).allowsHitTesting(false) }
        }
    }

    fileprivate static func menu(_ sections: [[DSMenu.Item]], onDismiss: @escaping () -> Void) -> DSMenu {
        var menu = DSMenu(sections, onDismiss: onDismiss)
        menu.component = "contextMenu"
        return menu
    }
}

public extension View {
    /// Gives this view a Context Menu: a press of half a second, a secondary click, and Shift+F10 or the menu key while it
    /// has keyboard focus open it. For VoiceOver every action is a custom action of the view itself.
    ///
    /// It must not be the only way to an action: a page behind the view, or a button in sight, offers the same ones.
    /// `accessibilityHint` says that there is a menu. `isPresented` lets a screen open it by itself.
    func dsContextMenu(
        _ sections: [[DSMenu.Item]], isPresented: Binding<Bool>? = nil, accessibilityHint: String = "", dismissLabel: String? = nil
    ) -> some View {
        modifier(DSContextMenuPresenter(sections: sections, target: AnyView(self), external: isPresented, hint: accessibilityHint, dismissLabel: dismissLabel))
    }
}

extension EnvironmentValues {
    /// The labels of the custom actions a container already gives VoiceOver, so a menu inside does not repeat them.
    @Entry var dsSpokenActions: Set<String> = []
}

private extension View {
    /// For what stands in its place while its menu is open.
    func dsPressIsOnlyTint(_ isOn: Bool) -> some View { transformEnvironment(\.dsTheme) { if isOn { $0.pressIsOnlyTint = true } } }
}

private extension DSTheme {
    var liftsContextTarget: Bool { component("contextMenu").option("lift") == "raised" }
}

/// The thing a menu belongs to, over the dimmed page: on a fill of its own with the corners and shadow of the menu.
private struct DSLifted: ViewModifier {
    let isOn: Bool
    /// How far the thing draws past its own sides.
    let reach: CGFloat
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        if isOn {
            let style = theme.component("contextMenu")
            content
                .padding(.horizontal, reach)
                .dsBox(DSBox(theme.grounds.fill(.raised), radius: style.radius("radius"), elevation: style.elevation("elevation"), clipsContent: true))
                .padding(.horizontal, -reach)
        } else {
            content
        }
    }
}

private struct DSContextMenuPresenter: ViewModifier {
    let sections: [[DSMenu.Item]]
    /// The view the menu belongs to, to draw once more over the scrim.
    let target: AnyView
    let external: Binding<Bool>?
    let hint: String
    let dismissLabel: String?
    @State private var ownIsPresented = false
    @State private var anchor = CGRect.zero
    @State private var reach: CGFloat = 0
    @State private var hasFocus = false
    /// Counts the long presses, for the feedback of the device.
    @State private var holds = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsSpokenActions) private var spokenActions
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges

    private var isPresented: Binding<Bool> { external ?? $ownIsPresented }

    func body(content: Content) -> some View {
        let anchor = anchor, reach = reach, isRaised = theme.liftsContextTarget
        content
            .dsPreviewState(isPresented.wrappedValue && !isRaised ? .pressed : previewState)
            .dsPressIsOnlyTint(isPresented.wrappedValue && !isRaised)
            .onGeometryChange(for: CGRect.self) { $0.frame(in: .global) } action: { self.anchor = $0 }
            .onPreferenceChange(DSRowReach.self) { reach in Task { @MainActor in self.reach = reach } }
            .modifier(DSHoldGesture {
                holds += 1
                open()
            } onSecondaryClick: { open() })
            .dsHaptic(.held, holds)
            .dsKeyboardFocus { hasFocus = $0 }
            .dsKeys([DSKey(.dsF10, modifiers: .shift, action: open), DSKey(.dsMenu, action: open)], isOn: hasFocus)
            .accessibilityHint(hint)
            .accessibilityActions {
                ForEach(Array(spoken.enumerated()), id: \.offset) { Button($1.label, action: $1.action) }
            }
            .modifier(DSOverlayPresenter(isPresented: isPresented, speed: .quick, isInstantWhenReduced: true) {
                DSContextMenuStage(sections: sections, anchor: anchor, reach: reach, dismissLabel: dismissLabel, onDismiss: { isPresented.wrappedValue = false }) {
                    if isRaised {
                        target
                            .environment(\.dsGroupCorner, groupCorner)
                            .environment(\.dsGroupHasEdges, groupHasEdges)
                            .modifier(DSLifted(isOn: true, reach: reach))
                    }
                }
            })
    }

    private var spoken: [DSMenu.Item] { sections.flatMap(\.self).filter { $0.isEnabled && !spokenActions.contains($0.label) } }

    private func open() { isPresented.wrappedValue = true }
}

private struct DSContextMenuStage<Target: View>: View {
    let sections: [[DSMenu.Item]]
    /// In window coordinates.
    let anchor: CGRect
    /// How far the thing draws past its own sides. The menu lines up with what is drawn.
    let reach: CGFloat
    let dismissLabel: String?
    let onDismiss: () -> Void
    @ViewBuilder let target: Target
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection

    var body: some View {
        GeometryReader { area in
            let origin = area.frame(in: .global).origin
            let anchor = anchor.offsetBy(dx: -origin.x, dy: -origin.y)
            let isRightToLeft = layoutDirection == .rightToLeft
            DSOverlayLayer(
                scrim: theme.liftsContextTarget ? theme.colors.scrim : .clear, alignment: .topLeading, transition: .opacity,
                onTapOutside: onDismiss, onEscape: onDismiss, dismissLabel: dismissLabel, isInstantWhenReduced: true
            ) {
                ZStack {
                    DSPinnedLayout(frame: anchor, isRightToLeft: isRightToLeft) { target }
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                    DSAnchoredRoomLayout(
                        placement: DSAnchoredPlacement(edge: .bottom, alignment: .start, gap: theme.space.xs, margin: theme.space.xs, isRightToLeft: isRightToLeft),
                        anchor: anchor.insetBy(dx: -reach, dy: 0), limit: DSMenuLimit(theme, window: area.windowHeight)
                    ) {
                        DSContextMenu<EmptyView>.menu(sections, onDismiss: onDismiss)
                    }
                }
            }
        }
    }
}

/// Puts its child exactly in `frame`, counted from the left of the area.
private struct DSPinnedLayout: Layout {
    let frame: CGRect
    let isRightToLeft: Bool

    func sizeThatFits(proposal: ProposedViewSize, subviews _: Subviews, cache _: inout ()) -> CGSize { proposal.replacingUnspecifiedDimensions() }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let x = isRightToLeft ? bounds.width - frame.maxX : frame.minX
        for child in subviews { child.place(at: CGPoint(x: bounds.minX + x, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size)) }
    }
}

extension KeyEquivalent {
    /// The function key and the menu key, by the characters the system gives them.
    static let dsF10 = KeyEquivalent("\u{F70D}")
    static let dsMenu = KeyEquivalent("\u{10}")
}

/// A press of half a second, or a click with the secondary button. Moving first cancels the press, so a scroll or a swipe
/// never counts, and letting go of a held button afterwards is not a tap.
private struct DSHoldGesture: ViewModifier {
    let onHold: () -> Void
    let onSecondaryClick: () -> Void

    private static let time = 0.5
    private static let slip: CGFloat = 10

    func body(content: Content) -> some View {
        let held = content.highPriorityGesture(LongPressGesture(minimumDuration: Self.time, maximumDistance: Self.slip).onEnded { _ in onHold() })
        held.modifier(DSSecondaryClicks(action: onSecondaryClick))
    }
}

struct DSSecondaryClicks: ViewModifier {
    let action: () -> Void

    func body(content: Content) -> some View {
        #if os(iOS)
            if #available(iOS 18, *) { content.gesture(DSSecondaryClick(action: action)) } else { content }
        #else
            content
        #endif
    }
}

#if os(iOS)
    @available(iOS 18, *)
    private struct DSSecondaryClick: UIGestureRecognizerRepresentable {
        let action: () -> Void

        func makeUIGestureRecognizer(context _: Context) -> UITapGestureRecognizer {
            let recognizer = UITapGestureRecognizer()
            recognizer.buttonMaskRequired = .secondary
            recognizer.allowedTouchTypes = [UITouch.TouchType.indirectPointer.rawValue as NSNumber]
            return recognizer
        }

        func handleUIGestureRecognizerAction(_: UITapGestureRecognizer, context _: Context) { action() }
    }
#endif
