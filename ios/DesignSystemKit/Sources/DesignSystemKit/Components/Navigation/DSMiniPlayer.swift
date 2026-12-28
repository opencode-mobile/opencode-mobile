import SwiftUI

/// One button of a Mini Player. `label` is what VoiceOver reads.
public struct DSMiniPlayerAction {
    let glyph: DSGlyph
    let glyphFill: DSIcon.Fill
    let label: String
    let action: () -> Void

    public init(_ glyph: DSGlyph, glyphFill: DSIcon.Fill = .outline, label: String, action: @escaping () -> Void) {
        self.glyph = glyph
        self.glyphFill = glyphFill
        self.label = label
        self.action = action
    }
}

/// A strip above the bottom bar with what is playing and its main controls. It goes in the `strip` slot of a Screen
/// Scaffold and is pressable as a whole, apart from its actions.
///
/// It is as tall as its picture and padding at every text size. When its words get too narrow, actions go from the
/// end, except the last; when their two lines are too tall, the subtitle goes. VoiceOver still reads it.
public struct DSMiniPlayer: View {
    private enum Fill: String, CaseIterable { case raised, surface, sunken, inverse }
    private enum Place: String, CaseIterable { case inset, bottom, top }
    private enum Track: String, CaseIterable { case bar, line }

    private let source: DSImageSource
    private let title: String
    private let subtitle: String?
    private let actions: [DSMiniPlayerAction]
    private let progress: Double?
    private let label: String?
    private let action: () -> Void
    @State private var isPressed = false
    @State private var isFocused = false
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom

    /// The least width of the words.
    private static let words: CGFloat = 96
    /// How strong the subtitle is on `inverse`, which has no colour role for it.
    private static let inverseMuted = 0.7

    /// - Parameters:
    ///   - progress: From 0 to 1. Without it there is no bar.
    ///   - actions: One to three. The last one is the main one and always shows.
    ///   - accessibilityLabel: Takes the place of the title and the subtitle for VoiceOver, so it says what is playing too.
    ///   - action: Runs for a tap on the strip outside its actions.
    public init(
        _ title: String,
        subtitle: String? = nil,
        source: DSImageSource,
        progress: Double? = nil,
        actions: [DSMiniPlayerAction],
        accessibilityLabel: String? = nil,
        action: @escaping () -> Void
    ) {
        self.title = title
        self.subtitle = subtitle
        self.source = source
        self.progress = progress
        self.actions = actions
        label = accessibilityLabel
        self.action = action
    }

    public var body: some View {
        let style = theme.component("miniPlayer")
        let fill = theme.grounds.fill(self.fill(style), stroke: style.stroke("stroke"))
        let isGlass = style.isGlass("material", in: glassRoom)
        let box = DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation")).glass(isGlass, holds: .words)
        let muted = self.fill(style) == .inverse ? fill.content.opacity(Self.inverseMuted) : (isGlass ? theme.onGlass : theme).colors.textMuted
        let padding = style.space("padding")
        DSPressPhase(isPressed: isPressed) { isPressed in
            ViewThatFits(in: .horizontal) {
                line(style, fill, muted, actions)
                if actions.count > 2 { line(style, fill, muted, shown(2)) }
                if actions.count > 1 { line(style, fill, muted, shown(1)) }
            }
            .padding(.horizontal, padding)
            .frame(maxWidth: .infinity)
            .frame(height: style.size("pictureSize") + padding * 2)
            .background { strip(box) }
            .modifier(MiniPlayerProgress(bar: bar(style), alignment: place(style) == .top ? .top : .bottom, box: box, inset: place(style) == .inset ? padding : nil))
            .dsDimsWhenDisabled(box.isGlass)
            .modifier(DSBoxModifier(box: box, isPressed: isPressed))
            .dsFocusRing(radius: box.radius, isFocused: isFocused)
            .dsDimsWhenDisabled(!box.isGlass)
            .animation(theme.motion.animation(.quick), value: isPressed)
        }
        .accessibilityElement(children: .contain)
        .layoutValue(key: DSStripMargin.self, value: style.space("inset"))
    }

    /// The first actions and the last one, `count` in all.
    private func shown(_ count: Int) -> [DSMiniPlayerAction] { actions.prefix(count - 1) + actions.suffix(1) }

    private func fill(_ style: DSComponentStyle) -> DSFill {
        switch style.option("fill", as: Fill.self) {
        case .raised: .raised
        case .surface: .surface
        case .sunken: .sunken
        case .inverse: .inverse
        }
    }

    private func place(_ style: DSComponentStyle) -> Place { style.option("progress", as: Place.self) }

    private func bar(_ style: DSComponentStyle) -> DSProgressBar? {
        guard let progress else { return nil }
        var bar = DSProgressBar(value: progress, accessibilityLabel: title)
        bar.own = DSProgressBar.Own(
            thickness: style.option("progressTrack", as: Track.self) == .line ? theme.stroke.thick : nil,
            radius: place(style) == .inset ? nil : 0, tone: style.tone("progressColor")
        )
        return bar
    }

    /// Behind everything else, so it gets the taps that no action takes.
    private func strip(_ box: DSBox) -> some View {
        Button(action: action) { Color.clear }
            .buttonStyle(MiniPlayerStripStyle(shape: dsShape(box.radius), isPressed: $isPressed, isFocused: $isFocused))
            .accessibilityLabel(label ?? [title, subtitle].compactMap(\.self).joined(separator: ", "))
            .accessibilitySortPriority(2)
    }

    private func line(_ style: DSComponentStyle, _ fill: DSFillStyle, _ muted: Color, _ actions: [DSMiniPlayerAction]) -> some View {
        let gap = style.space("gap"), picture = style.size("pictureSize"), side = style.size("actionSize")
        return HStack(spacing: gap) {
            DSBarePicture(source: source).frame(width: picture, height: picture).clipShape(dsShape(style.radius("pictureRadius")))
            words(style, fill, muted)
                .frame(minWidth: Self.words, idealWidth: Self.words, maxWidth: .infinity, alignment: .leading)
                // The strip's height, also when the actions are taller.
                .frame(height: picture + style.space("padding") * 2)
                .allowsHitTesting(false)
                .accessibilityHidden(true)
            HStack(spacing: 0) {
                ForEach(actions.indices, id: \.self) { button(actions[$0], side: side, color: fill.content) }
            }
            .dsTouchGap(horizontal: 0)
            // The strip does not grow, so its buttons do not either. The words get the room.
            .dynamicTypeSize(...DynamicTypeSize.large)
            .environment(\.dsPreviewState, nil)
            .accessibilitySortPriority(1)
        }
    }

    private func words(_ style: DSComponentStyle, _ fill: DSFillStyle, _ muted: Color) -> some View {
        let name = Text(title).dsTextStyle(style.text("titleText")).foregroundStyle(fill.content)
        return ViewThatFits(in: .vertical) {
            if let subtitle {
                VStack(alignment: .leading, spacing: 0) {
                    name
                    Text(subtitle).dsTextStyle(style.text("subtitleText")).foregroundStyle(muted)
                }
            }
            name
        }
        .lineLimit(1)
        // Twice the usual size is all that a strip of this height holds.
        .dynamicTypeSize(...DynamicTypeSize.accessibility2)
    }

    private func button(_ item: DSMiniPlayerAction, side: CGFloat, color: Color) -> DSIconButton {
        var button = DSIconButton(item.glyph, glyphFill: item.glyphFill, accessibilityLabel: item.label, emphasis: .tertiary, action: item.action)
        button.cell = (side, color)
        return button
    }
}

/// The bar along an edge of the strip. It takes no taps.
private struct MiniPlayerProgress: ViewModifier {
    let bar: DSProgressBar?
    let alignment: Alignment
    let box: DSBox
    /// From both sides. Nil runs along the whole edge, where the strip's corners cut the bar off.
    let inset: CGFloat?

    func body(content: Content) -> some View {
        content.overlay {
            if let bar {
                Color.clear
                    .overlay(alignment: alignment) { bar.padding(.horizontal, inset ?? 0) }
                    .clipShape(dsShape(inset == nil ? box.radius : 0))
                    .allowsHitTesting(false)
            }
        }
    }
}

/// Draws nothing: the whole strip shows the press and the focus of the button behind it.
private struct MiniPlayerStripStyle: ButtonStyle {
    let shape: DSBoxShape
    @Binding var isPressed: Bool
    @Binding var isFocused: Bool

    func makeBody(configuration: Configuration) -> some View {
        MiniPlayerStrip(label: configuration.label, isFocused: $isFocused)
            .contentShape(shape)
            .focusEffectDisabled()
            .onChange(of: configuration.isPressed) { isPressed = $1 }
    }
}

private struct MiniPlayerStrip<Label: View>: View {
    let label: Label
    @Binding var isFocused: Bool
    @Environment(\.isFocused) private var hasFocus

    var body: some View { label.onChange(of: hasFocus) { isFocused = $1 } }
}
