import SwiftUI

/// A short message that appears above the content and goes away by itself. This is only the bar:
/// `DSSnackbarHost` shows, times and removes messages. Only the action takes taps; the rest lets them through
/// to what is under it.
public struct DSSnackbar: View {
    public enum Tone: String, CaseIterable, Sendable { case neutral, success, danger }
    public enum Phase: String, CaseIterable, Sendable { case entering, shown, leaving }
    public enum Action: String, CaseIterable, Sendable { case none, button }

    private let message: String
    private let action: Action
    private let actionLabel: String
    private let onAction: () -> Void
    private let tone: Tone
    private let phase: Phase
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom

    /// `phase` holds the bar at one end of its movement, for previews.
    public init(
        _ message: String,
        tone: Tone = .neutral,
        action: Action = .none,
        actionLabel: String = "",
        phase: Phase = .shown,
        onAction: @escaping () -> Void = {}
    ) {
        self.message = message
        self.tone = tone
        self.action = action
        self.actionLabel = actionLabel
        self.onAction = onAction
        self.phase = phase
    }

    public var body: some View {
        let style = theme.component("snackbar")
        let word = style.fill("fill")
        let fill = theme.grounds.fill(word, stroke: style.stroke("stroke"))
        let isGlass = style.isGlass("material", in: glassRoom), inside = isGlass ? theme.onGlass : theme
        HStack(spacing: theme.space.md) {
            if tone != .neutral { chip.allowsHitTesting(false) }
            DSBannerWords(gap: theme.space.md, lineGap: theme.space.sm, least: theme.size.touch * 2, hugs: true, reach: theme.space.sm) {
                Text(message).dsTextStyle(theme.type.body).allowsHitTesting(false)
                DSLongestWord(message, theme.type.body)
                if action == .button { button(color: word == .surface ? inside.colors.accentText : fill.content, inside) }
            }
        }
        .padding(.vertical, theme.space.sm)
        .padding(.horizontal, theme.space.lg)
        .frame(minHeight: theme.size.controlLg)
        .dsBox(DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation"), takesTaps: false).glass(isGlass, holds: .words))
        .accessibilityElement(children: .contain)
        .modifier(DSSnackbarPosition(phase: phase))
    }

    private var chip: some View {
        DSIcon(tone == .success ? .check : .close, size: .small)
            .scaleEffect(0.85)
            .dsIconFrame(theme.size.iconLg)
            .dsBox(DSBox(theme.fill(.solid, tone: tone == .success ? .success : .danger), radius: theme.shape.full))
            .accessibilityHidden(true)
    }

    private func button(color: Color, _ theme: DSTheme) -> some View {
        let fill = theme.fill(theme.component("button").fill("tertiaryFill")).recoloured(color)
        return DSMessageButton(label: actionLabel, fill: fill, padX: theme.space.sm, action: onAction)
    }
}

/// Where a bar is on its way in or out. The shift is in heights of the bar.
struct DSSnackbarPosition: ViewModifier {
    let shift: CGFloat
    let opacity: Double
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom

    init(shift: CGFloat, opacity: Double) {
        self.shift = shift
        self.opacity = opacity
    }

    fileprivate init(phase: DSSnackbar.Phase) {
        switch phase {
        case .entering: (shift, opacity) = (0.6, 0.6)
        case .shown: (shift, opacity) = (0, 1)
        case .leaving: (shift, opacity) = (0.3, 0.3)
        }
    }

    func body(content: Content) -> some View {
        // One layer, or the shadow shows through a fading bar.
        content.dsLayer(isGlass: theme.component("snackbar").isGlass("material", in: glassRoom)).visualEffect { [shift, opacity] view, proxy in
            view.offset(y: proxy.size.height * shift).opacity(opacity)
        }
    }
}
