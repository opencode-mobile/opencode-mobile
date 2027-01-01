import SwiftUI

/// The button style behind every pressable component. It draws the box and adds the style's press
/// behaviour, the disabled opacity, the focus ring and the smallest touch target.
public struct DSPressableStyle: ButtonStyle {
    let box: DSBox
    var mark: DSCornerMark?
    var look = DSPressLook()
    /// How strong it is while disabled, where that is not the style's.
    var disabledOpacity: CGFloat?
    /// Disabled, its parts fade each by itself and not as one picture.
    var fadesInParts = false
    /// It answers, and a screen reader frames it, only where its words or its glyph are.
    var framesWords = false

    public func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSPressableBody(box: box, label: configuration.label, isPressed: $0, mark: mark, look: look, disabledOpacity: disabledOpacity, fadesInParts: fadesInParts, framesWords: framesWords) }
    }
}

public extension ButtonStyle where Self == DSPressableStyle {
    static func dsPressable(_ box: DSBox) -> DSPressableStyle { DSPressableStyle(box: box) }
}

/// What a component does while pressed that the style's own press does not.
struct DSPressLook {
    /// How it moves. Nil is over `quick`.
    var move: Animation?
    /// The fill and the line change to these.
    var ground: Color?
    var line: Color?
    /// Whether it has the style's tint.
    var hasTint = true
    /// The tint stays under what the control holds, whatever `state.pressPlace` says.
    var isUnder = false
    /// How strong all of it is.
    var strength: CGFloat?
    /// The size it goes to.
    var scale: CGFloat?
    /// Its size while nobody presses it, for one that is smaller while it is disabled, and how it goes from one to the other.
    var rest: CGFloat?
    var settle: Animation?
    /// Its parts are pressed one by one and have the tint. The whole only shrinks, fades or sinks.
    var isOfParts = false
    /// Its strength and its size are those of what stands on the box, which stays as it is.
    var isOnContent = false
}

struct DSPressableBody<Label: View>: View {
    let box: DSBox
    let label: Label
    let isPressed: Bool
    var mark: DSCornerMark?
    var look = DSPressLook()
    var disabledOpacity: CGFloat?
    var fadesInParts = false
    var framesWords = false
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        label
            .modifier(DSPressContent(look: look.isOnContent ? look : nil, isPressed: isPressed))
            .dsDimsWhenDisabled(box.isGlass, to: disabledOpacity, isOneDrawing: fadesInParts)
            .modifier(DSBoxModifier(box: box, isPressed: isPressed, look: look.isOnContent ? DSPressLook(move: look.move, hasTint: look.hasTint, isUnder: look.isUnder) : look, scales: !look.isOnContent, mark: mark, framesWords: framesWords))
            .dsFocusRing(radius: box.radius, squareEdges: box.squareEdges, isFocused: isFocused)
            .dsDimsWhenDisabled(!box.isGlass, to: disabledOpacity, isOneDrawing: fadesInParts)
            .modifier(DSTouchPlace(isWords: framesWords))
            .focusEffectDisabled()
    }
}

private struct DSPressContent: ViewModifier {
    let look: DSPressLook?
    let isPressed: Bool
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View {
        if let look {
            content.scaleEffect(isPressed ? look.scale ?? 1 : 1).opacity(isPressed ? look.strength ?? 1 : 1)
                .animation(reducesMotion ? nil : look.move, value: isPressed)
        } else { content }
    }
}

/// The view's bounds, grown to the smallest touch size without changing the layout.
public struct DSTouchTarget: Shape {
    let minimum: CGFloat
    /// How far it may grow past each side, so targets that lie close together meet halfway.
    let reach: CGSize
    /// The same towards the start, when that differs.
    var startReach: CGFloat?

    public init(minimum: CGFloat, reach: CGSize = .dsUnlimited) {
        self.minimum = minimum
        self.reach = reach
    }

    public func path(in rect: CGRect) -> Path {
        func growth(_ length: CGFloat, _ limit: CGFloat) -> CGFloat { max(0, min(limit, (minimum - length) / 2)) }
        let end = growth(rect.width, reach.width), tall = growth(rect.height, reach.height)
        let start = startReach.map { max(0, min($0, minimum - rect.width - end)) } ?? end
        return Path(CGRect(x: rect.minX - start, y: rect.minY - tall, width: rect.width + start + end, height: rect.height + tall * 2))
    }
}

public extension CGSize {
    static var dsUnlimited: CGSize { CGSize(width: CGFloat.infinity, height: CGFloat.infinity) }
}

extension CGSize {
    func within(_ limit: CGSize) -> CGSize { CGSize(width: min(width, limit.width), height: min(height, limit.height)) }
}

/// What a screen reader calls a control. Said from outside, it frames the whole control; the words or the glyph inside say it themselves for one
/// that is framed by them.
struct DSCalled: ViewModifier {
    let label: String?

    func body(content: Content) -> some View { if let label { content.accessibilityLabel(label) } else { content } }
}

/// See `DSPressableStyle.framesWords`.
private struct DSTouchPlace: ViewModifier {
    let isWords: Bool

    func body(content: Content) -> some View { if isWords { content } else { content.dsTouchTarget() } }
}

private struct DSTouchTargetModifier: ViewModifier {
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsTouchReach) private var reach
    @Environment(\.dsTouchReachStart) private var startReach
    @Environment(\.dsTouchLimit) private var limit

    func body(content: Content) -> some View {
        var target = DSTouchTarget(minimum: theme.size.touch, reach: reach.within(limit))
        target.startReach = startReach.map { min($0, limit.width) }
        return content.contentShape(target)
    }
}

extension View {
    /// Makes this view at least the style's `touch` size to the finger, whatever its drawn size.
    func dsTouchTarget() -> some View { modifier(DSTouchTargetModifier()) }

    /// For a container that lays controls `gap` apart: their touch targets grow up to the middle of the gap.
    func dsTouchGap(horizontal: CGFloat = .infinity, vertical: CGFloat = .infinity) -> some View {
        environment(\.dsTouchReach, CGSize(width: max(0, horizontal / 2), height: max(0, vertical / 2)))
    }
}

/// A state the playground shows without anyone touching the control. `committed` is for Swipe Actions, `pulling`, `armed`
/// and `refreshing` are for Pull to Refresh.
public enum DSPreviewState: Sendable { case pressed, focused, committed, pulling, armed, refreshing }

extension EnvironmentValues {
    @Entry var dsPreviewState: DSPreviewState?
    @Entry var dsTouchReach = CGSize.dsUnlimited
    /// Set by the host. A container's own `dsTouchGap` does not lift it.
    @Entry var dsTouchLimit = CGSize.dsUnlimited
    /// Set once a container has dimmed its content, or when it must not be dimmed.
    @Entry var dsSkipsDimming = false
}

public extension View {
    /// Shows components inside in a state nobody put them in. For the playground and captures only.
    func dsPreviewState(_ state: DSPreviewState?) -> some View { environment(\.dsPreviewState, state) }

    /// Controls inside take a touch no further than this outside what they draw. It is for a host whose own content lies close to them.
    /// `.zero` is exactly what is drawn, which may be smaller than the style's `touch`.
    func dsTouchLimit(_ limit: CGSize) -> some View { environment(\.dsTouchLimit, limit) }

    /// The keyboard focus ring around a shape of `radius`. Buttons get it from `dsPressable`; a text
    /// field passes its own `@FocusState`.
    func dsFocusRing(radius: CGFloat, squareEdges: Edge.Set = [], isFocused: Bool) -> some View {
        modifier(DSFocusRingModifier(radius: radius, squareEdges: squareEdges, isFocused: isFocused))
    }

    /// The style's disabled opacity while `isEnabled` is false. Nested components dim only once.
    func dsDimsWhenDisabled() -> some View { dsDimsWhenDisabled(true, to: nil) }

    /// Takes no input while `isBusy`, without looking disabled.
    func dsBusy(_ isBusy: Bool) -> some View { modifier(DSBusyModifier(isBusy: isBusy)) }
}

extension View {
    /// Faint glass would show the page sharply, so a surface that is glass dims what stands on it and not itself.
    /// `opacity` is for a component with a strength of its own, else it is the style's. `isOneDrawing` is for a part with nothing that shows
    /// through itself, or that fades part by part: it needs no layer, which would move it by a part of a pixel.
    func dsDimsWhenDisabled(_ isOn: Bool = true, to opacity: CGFloat? = nil, isOneDrawing: Bool = false) -> some View {
        modifier(DSDisabledModifier(isOn: isOn, opacity: opacity, isOneDrawing: isOneDrawing))
    }

    /// `press: system`: the platform's own plain button, which fades what it holds while pressed and when disabled. This is what it holds.
    func dsInSystemButton(radius: CGFloat) -> some View { modifier(DSInSystemButton(radius: radius)) }

    /// One layer, or the parts of a faint view show through each other. Glass in a layer has nothing behind it to show.
    @ViewBuilder func dsLayer(isGlass: Bool) -> some View { if isGlass { self } else { compositingGroup() } }

    /// For a button that is waiting. It keeps keyboard focus, which a disabled one would lose, shows no press and is read out
    /// as in progress. The button itself leaves its action out.
    func dsLoading(_ isLoading: Bool) -> some View { modifier(DSLoadingModifier(isLoading: isLoading)) }
}

private struct DSFocusRingModifier: ViewModifier {
    let radius: CGFloat
    let squareEdges: Edge.Set
    let isFocused: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsRingIsInside) private var isInside
    @Environment(\.dsRingIsTheHosts) private var isTheHosts

    func body(content: Content) -> some View {
        content.overlay {
            if isFocused || previewState == .focused, !isTheHosts {
                let outset = isInside ? 0 : theme.state.focusOffset + theme.state.focusWidth
                DSBoxShape(radius: radius == 0 ? 0 : radius + outset, squareEdges: squareEdges).like(theme)
                    .strokeBorder(theme.component("focusRing").color("color"), lineWidth: theme.state.focusWidth)
                    .padding(-outset)
                    .allowsHitTesting(false)
                    .accessibilityHidden(true)
            }
        }
    }
}

private struct DSInSystemButton: ViewModifier {
    let radius: CGFloat
    @Environment(\.isFocused) private var isFocused

    func body(content: Content) -> some View { content.dsFocusRing(radius: radius, isFocused: isFocused).dsTouchTarget().focusEffectDisabled() }
}

private struct DSDisabledModifier: ViewModifier {
    let isOn: Bool
    let opacity: CGFloat?
    let isOneDrawing: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        content
            .environment(\.dsSkipsDimming, skips || isOn && !isEnabled)
            .dsLayer(isGlass: !isOn || isOneDrawing)
            .opacity(!isOn || isEnabled || skips ? 1 : opacity.map(Double.init) ?? theme.state.disabledOpacity)
    }
}

private struct DSLoadingModifier: ViewModifier {
    let isLoading: Bool

    func body(content: Content) -> some View {
        content
            .environment(\.dsIsLoading, isLoading)
            .overlay {
                // A touch goes no further: not to the button, and not to a row under it.
                if isLoading { Color.clear.contentShape(Rectangle()).onTapGesture {}.accessibilityHidden(true) }
            }
            .accessibilityValue(isLoading ? Self.word : "")
            .onChange(of: isLoading) { if isLoading { AccessibilityNotification.Announcement(Self.word).post() } }
    }

    /// The system's own words for it, in its language: the library has none.
    private static var word: String {
        #if os(iOS)
            UIActivityIndicatorView(style: .medium).accessibilityLabel ?? ""
        #else
            ""
        #endif
    }
}

private struct DSBusyModifier: ViewModifier {
    let isBusy: Bool
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        content.disabled(isBusy).environment(\.dsSkipsDimming, skips || isBusy)
    }
}
