import SwiftUI

/// What marks something new in a place of a Tab Bar or a Navigation Rail: a count, which can be written as a plain number,
/// or a dot. The label is what VoiceOver reads for it, such as "3 new"; a count without one reads its number.
public enum DSTabBarBadge: ExpressibleByIntegerLiteral, Sendable {
    case count(Int, accessibilityLabel: String? = nil)
    case dot(accessibilityLabel: String)

    public init(integerLiteral value: Int) { self = .count(value) }
}

extension DSTabBarBadge {
    var isCount: Bool { if case .count = self { true } else { false } }

    var spoken: String {
        switch self {
        case let .count(count, label): label ?? count.formatted()
        case let .dot(label): label
        }
    }
}

/// One place of a Tab Bar, a Navigation Rail or a Navigation Drawer.
public struct DSTabBarItem<ID: Hashable>: Identifiable {
    public let id: ID
    let glyph: DSGlyph
    let label: String
    let badge: DSTabBarBadge?

    public init(id: ID, glyph: DSGlyph, label: String, badge: DSTabBarBadge? = nil) {
        self.id = id
        self.glyph = glyph
        self.label = label
        self.badge = badge
    }
}

public enum DSTabBarLabels: String, CaseIterable, Sendable { case always, selected, none }

/// The bar at the bottom that switches between the main places of an app.
public struct DSTabBar<ID: Hashable>: View {
    public typealias Item = DSTabBarItem<ID>
    public typealias Labels = DSTabBarLabels

    private let items: [Item]
    @Binding private var selection: ID
    private let labels: Labels
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dsBarPlacement) private var placement
    @Environment(\.dsHidesTabBar) private var isHidden
    @Environment(\.dsClosesSheet) private var closesSheet

    public init(_ items: [Item], selection: Binding<ID>, labels: Labels = .always) {
        self.items = items
        _selection = selection
        self.labels = labels
    }

    public var body: some View {
        // A Navigation Rail beside the screen holds the same places.
        if !isHidden { bar.preference(key: DSStaysUnderKeyboard.self, value: true) }
    }

    /// The same views in every style, so an item keeps the keyboard's focus when the style changes.
    private var bar: some View {
        let style = theme.component("tabBar")
        let stroke = style.stroke("stroke")
        let isPadded = style.option("indicator", as: DSTabBarIndicator.self) == .pill
        let floats = style.option("container", as: DSTabBarContainer.self) == .floating
        let fades = theme.tabBarFades, isGlass = style.isGlass("material", in: glassRoom)
        let padding = isPadded ? theme.space.xs : 0
        let floating = DSBox(fill(style, stroke: stroke), radius: style.radius("radius"), elevation: style.elevation("elevation")).glass(isGlass, holds: labels == .none ? .glyphs : .words)
        return row(spacing: floats ? theme.space.xxs : 0)
            .dsStands(in: floats || fades ? DSBox(.plain(theme.colors.text), radius: 0) : floating)
            .padding(floats ? theme.space.xs : padding)
            // A docked bar runs on under a button beside its items.
            .padding(.vertical, !floats && placement.trailing != nil && !isPadded ? theme.space.xs : 0)
            .padding(.trailing, floats ? 0 : placement.trailing.map { $0 - padding } ?? 0)
            .padding(.top, floats || fades ? 0 : stroke)
            .modifier(DSGroupBox(box: floats ? floating : nil))
            .overlay(alignment: .top) {
                if !floats, !fades, !isGlass, !theme.isOnGlass {
                    Rectangle().fill(theme.colors.border).frame(height: stroke).ignoresSafeArea(edges: .horizontal).accessibilityHidden(true)
                }
            }
            // One shape out to the edges of the screen, or its shadow would show under the items.
            .background {
                if fades {
                    DSTabBarFade()
                } else if !floats {
                    Color.clear.dsBox(DSBox(fill(style), radius: theme.shape.none, elevation: style.elevation("elevation")).glass(isGlass, holds: labels == .none ? .glyphs : .words))
                        .dsGlassStaysBehind()
                        .padding(.bottom, isGlass ? -placement.overhang : 0)
                        .ignoresSafeArea(edges: [.bottom, .horizontal])
                }
            }
            .padding(.leading, floats ? placement.margin : 0)
            .padding(.trailing, floats ? placement.trailing ?? placement.margin : 0)
            .padding(.bottom, floats ? placement.bottomGap : 0)
    }

    private func fill(_ style: DSComponentStyle, stroke: CGFloat = 0) -> DSFillStyle {
        var fill = theme.fill(.surface, stroke: stroke)
        if !theme.isOnGlass { fill.background = style.option("fill", as: DSTabBarFill.self) == .surface ? theme.grounds.colors.surface : theme.colors.bg }
        return fill
    }

    private func row(spacing: CGFloat) -> some View {
        Group {
            if labels == .none {
                places(spacing: spacing, isTight: false)
            } else {
                ViewThatFits(in: .horizontal) {
                    places(spacing: spacing, isTight: false)
                    places(spacing: spacing, isTight: true)
                }
            }
        }
        .fixedSize(horizontal: false, vertical: true)
        // The items share one width, so their labels stop growing before nothing of them is left.
        .dynamicTypeSize(...DynamicTypeSize.accessibility1)
        .animation(theme.motion.animation(.quick), value: selection)
        .accessibilityElement(children: .contain)
        .accessibilityAddTraits(.isTabBar)
        .dsFocusMark(.places)
    }

    /// Where an item shows no label, all stand in the middle.
    private var isLow: Bool { labels == .always && theme.component("tabBar").option("itemPlace", as: DSTabBarItemPlace.self) == .low }

    /// When a label does not fit, only the selected item has one, in the room the others leave.
    private func places(spacing: CGFloat, isTight: Bool) -> some View {
        DSTabPlaces(spacing: spacing) {
            ForEach(Array(items.enumerated()), id: \.element.id) { index, item in
                DSTabBarButton(item: item, isSelected: item.id == selection, labels: isTight ? .selected : labels, isLow: isLow && !isTight) {
                    closesSheet?()
                    selection = item.id
                }
                    .dsPreviewState(previewState, onItem: index)
                    .layoutValue(key: DSTabPlaces.Width.self, value: isTight && item.id != selection ? theme.size.touch * (item.badge?.isCount == true ? 1.5 : 1) : nil)
            }
        }
    }
}

private enum DSTabBarIndicator: String, CaseIterable { case none, pill, bar, block }
enum DSTabBarContainer: String, CaseIterable { case docked, floating }
private enum DSTabBarBehind: String, CaseIterable { case page, fade }
private enum DSTabBarFill: String, CaseIterable { case surface, bg, fade }
private enum DSTabBarGlyphSize: String, CaseIterable { case iconMd, iconLg }
private enum DSTabBarRestText: String, CaseIterable { case same, labelSmall, caption, micro }
private enum DSTabBarItemPlace: String, CaseIterable { case center, low }
private enum DSTabBarGlyphColor: String, CaseIterable { case same, accent, primary }
private enum DSTabBarRestWeight: String, CaseIterable { case same, regular }

extension DSTheme {
    /// Whether the page fades out behind the Tab Bar. A floating one has a fill of its own.
    var tabBarFades: Bool {
        let style = component("tabBar")
        return style.option("fill", as: DSTabBarFill.self) == .fade && style.option("container", as: DSTabBarContainer.self) == .docked
    }
}

extension DSTheme {
    /// Whether the page fades out behind a floating Tab Bar on a Screen Scaffold, and in the gaps round it.
    var pageFadesBehindTabBar: Bool {
        let style = component("tabBar")
        return style.option("behind", as: DSTabBarBehind.self) == .fade && style.option("container", as: DSTabBarContainer.self) == .floating
    }
}

/// The page's end above a bar without a fill. From the bar's top edge down nothing of the page shows.
private struct DSTabBarFade: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let reach = theme.size.touch * 2, color = theme.colors.bgSubtle
        VStack(spacing: 0) {
            LinearGradient(colors: [color.opacity(0), color], startPoint: .top, endPoint: .bottom).frame(height: reach)
            color
        }
        .padding(.top, -reach)
        .ignoresSafeArea(edges: [.bottom, .horizontal])
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// The items beside each other. Those without a width of their own share what is left. Asked for its own width it says how
/// much room every label needs.
struct DSTabPlaces: Layout {
    struct Width: LayoutValueKey { static let defaultValue: CGFloat? = nil }

    let spacing: CGFloat

    func widths(_ own: [CGFloat?], in width: CGFloat) -> [CGFloat] {
        let room = max(0, width - spacing * CGFloat(max(0, own.count - 1))), fixed = own.compactMap(\.self), sum = fixed.reduce(0, +)
        guard fixed.count < own.count else { return own.map { _ in room / CGFloat(max(1, own.count)) } }
        // In a very narrow bar the others give way, and never the selected one.
        let share = room / CGFloat(max(1, own.count)), scale = min(1, share * CGFloat(fixed.count) / max(1, sum))
        let rest = (room - sum * scale) / CGFloat(own.count - fixed.count)
        return own.map { $0.map { $0 * scale } ?? rest }
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified).width }.max() ?? 0
        let width = proposal.width ?? ideal * CGFloat(subviews.count) + spacing * CGFloat(max(0, subviews.count - 1))
        let heights = zip(subviews, widths(subviews.map { $0[Width.self] }, in: width)).map { $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height }
        return CGSize(width: width, height: heights.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (subview, width) in zip(subviews, widths(subviews.map { $0[Width.self] }, in: bounds.width)) {
            subview.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: bounds.height))
            x += width + spacing
        }
    }
}

/// A badge on the glyph of a bar's item never crosses the top of the bar, and the bar does not grow for it. It is never smaller
/// than at the usual text size: without room for that it moves down over the glyph.
struct DSBadgeFit: Equatable {
    /// The room of one item.
    static let space = "dsTabItem"

    let scale, drop: CGFloat

    /// `usual` is the height at the usual text size, and `bottom` how far the badge's lower edge is under the bar's top.
    init(height: CGFloat, usual: CGFloat, bottom: CGFloat) {
        let fitting = min(height, max(usual, bottom))
        scale = height > 0 ? fitting / height : 1
        drop = max(0, fitting - bottom)
    }

    /// How much of a badge is past the end of its item, which is `room` from the badge's start.
    static func overhang(width: CGFloat, room: CGFloat) -> CGFloat { max(0, width - room) }

    /// How far up the glyph a badge's lower edge is. A dot is much lower than a count, so it sits higher to be on the same corner.
    static func lift(isCount: Bool) -> CGFloat { isCount ? 0.4 : 0.65 }
}

private struct DSTabBarButton<ID: Hashable>: View {
    let item: DSTabBarItem<ID>
    let isSelected: Bool
    let labels: DSTabBarLabels
    let isLow: Bool
    let action: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.layoutDirection) private var layoutDirection
    @DSIconScale private var iconScale

    private var style: DSComponentStyle { theme.component("tabBar") }

    var body: some View {
        let colors = DSSelectionColors(style.option("selectedColor", as: DSSelectionColors.Word.self), theme: theme, on: ground, labels == .none ? .glyph : .word)
        let indicator = style.option("indicator", as: DSTabBarIndicator.self)
        let radius = style.radius("radius")
        // A block in a docked bar runs from edge to edge.
        let floats = style.option("container", as: DSTabBarContainer.self) == .floating
        // Without an indicator only the ink says which one is selected, and on glass all ink is one.
        let isMarked = isSelected && indicator == .none && theme.isOnGlass
        let isRound = indicator == .pill || floats || isMarked
        let glyphFill = isMarked ? .solid : isSelected ? style.option("selectedGlyph", as: DSIcon.Fill.self) : .outline
        var box = DSBox(isMarked ? theme.selectedByInk(.plain(colors.line)) : fill(indicator, colors), radius: isRound ? radius : theme.shape.none)
        // In a docked bar it keeps clear of the bar's edges.
        let _ = box.fillInset = isMarked && !floats ? theme.space.xs : 0
        Button(action: action) {
            VStack(spacing: theme.space.xxs) {
                DSIcon(item.glyph, size: glyphSize, fill: glyphFill)
                    .transformEnvironment(\.dsContentColor) { if let color = glyphColor(indicator) { $0 = color } }
                    .overlay(alignment: .bottom) {
                        if hasOnlyAWash(indicator, glyphFill) {
                            Capsule().fill(theme.colors.text).frame(width: theme.size.iconSm, height: theme.stroke.thick)
                                .offset(y: theme.space.xxs + theme.stroke.thick)
                                .accessibilityHidden(true)
                        }
                    }
                    .overlay(alignment: .bottomLeading) {
                        if let badge = item.badge { mark(badge) }
                    }
                if labels == .always || labels == .selected && isSelected {
                    label
                }
            }
            .padding(theme.space.xs)
            .frame(maxWidth: .infinity, minHeight: style.size("height"), maxHeight: .infinity, alignment: isLow ? .bottom : .center)
            .coordinateSpace(.named(DSBadgeFit.space))
            .overlay(alignment: .top) {
                if isSelected, indicator == .bar {
                    dsShape(radius).fill(colors.bar).frame(height: theme.stroke.thick).padding(.horizontal, theme.space.md)
                }
            }
        }
        .buttonStyle(DSInsetPressableStyle(box: box))
        .accessibilityLabel(item.label)
        .accessibilityValue(item.badge?.spoken ?? "")
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        .accessibilityShowsLargeContentViewer { Text(item.label) }
    }

    /// Whether nothing but a wash tells the selected item from the others, which is too faint alone: on glass, without a label, and with a
    /// glyph that looks the same as at rest.
    private func hasOnlyAWash(_ indicator: DSTabBarIndicator, _ glyphFill: DSIcon.Fill) -> Bool {
        guard isSelected, theme.isOnGlass, labels == .none else { return false }
        let isNeutral = indicator == .none || indicator == .pill && style.option("selectedColor", as: DSSelectionColors.Word.self) != .accent
        return isNeutral && !(glyphFill == .solid && theme.changesWhenSolid(item.glyph))
    }

    /// The fill of the bar, which its items stand on. A bar that fades has the page's.
    private var ground: DSColorValue {
        switch style.option("fill", as: DSTabBarFill.self) {
        case .surface: theme.ground(.surface)
        case .bg: theme.ground(.bg)
        case .fade: theme.ground(.bgSubtle)
        }
    }

    private var glyphSize: DSIcon.Size { style.option("glyphSize", as: DSTabBarGlyphSize.self) == .iconLg ? .large : .medium }

    /// A brand colour that is too light for a word can still mark the place. A pill or a block has its own colour on it.
    private func glyphColor(_ indicator: DSTabBarIndicator) -> Color? {
        guard isSelected, indicator == .none || indicator == .bar else { return nil }
        return switch style.option("selectedGlyphColor", as: DSTabBarGlyphColor.self) {
        case .same: nil
        case .accent: theme.colors.accentText
        case .primary: theme.content(theme.ink(.primary, .glyph, on: [ground]), .glyph)
        }
    }

    /// Takes the room of the selected and of the resting label at once, so nothing moves when it is selected.
    private var label: some View {
        let chosen = style.text("text"), isLighter = style.option("restWeight", as: DSTabBarRestWeight.self) == .regular
        let own = switch style.option("restText", as: DSTabBarRestText.self) {
        case .same: chosen
        case .labelSmall: theme.type.labelSmall
        case .caption: theme.type.caption
        case .micro: theme.type.micro
        }
        let rest = isLighter ? own.weighing(400) : own
        return ZStack {
            words(chosen).opacity(isSelected ? 1 : 0).accessibilityHidden(!isSelected)
            if labels == .always { words(rest).opacity(isSelected ? 0 : 1).accessibilityHidden(isSelected) }
        }
    }

    private func words(_ text: DSTextStyle) -> some View { Text(item.label).dsTextStyle(text).lineLimit(1) }

    /// Hangs off the icon's top trailing corner without covering the middle of the glyph.
    private func mark(_ badge: DSTabBarBadge) -> some View {
        let tone = style.option("badgeTone", as: DSBadge.Tone.self), side = glyphSize.length(theme) * iconScale
        let isCount = if case .count = badge { true } else { false }
        // A dot does not grow with the text.
        let usual = isCount ? theme.component("badge").text("text").lineHeight + theme.space.xxs * 2 : .infinity
        return Group {
            switch badge {
            case let .count(count, _): DSBadge(kind: .count, tone: tone, count: count)
            case .dot: DSBadge(tone: tone)
            }
        }
        .fixedSize()
        // It grows with the text only as long as it stays inside the bar, up from its lower corner. A long count that would reach into the
        // next item moves in over its own glyph.
        .visualEffect { [room = roomOverItem, isMirrored = layoutDirection == .rightToLeft] badge, place in
            // SwiftUI turns the effect round in right-to-left, but not the place it is asked for.
            let fit = DSBadgeFit(height: place.size.height, usual: usual, bottom: place.frame(in: .named(DSBadgeFit.space)).maxY + room)
            let item = place.bounds(of: .named(DSBadgeFit.space)), width = place.size.width
            let over = item.map { DSBadgeFit.overhang(width: width * fit.scale, room: isMirrored ? width - $0.minX : $0.maxX) } ?? 0
            return badge.scaleEffect(fit.scale, anchor: .bottomLeading).offset(x: -over, y: fit.drop)
        }
        .padding(.leading, side * 0.75)
        .padding(.bottom, side * DSBadgeFit.lift(isCount: isCount))
        .accessibilityHidden(true)
    }

    /// What the bar has over its items, under its edge or its line.
    private var roomOverItem: CGFloat {
        let floats = style.option("container", as: DSTabBarContainer.self) == .floating
        return floats || style.option("indicator", as: DSTabBarIndicator.self) == .pill ? theme.space.xs : 0
    }

    private func fill(_ indicator: DSTabBarIndicator, _ colors: DSSelectionColors) -> DSFillStyle {
        guard isSelected else { return .plain(style.color("restColor")) }
        return switch indicator {
        case .none, .bar: .plain(colors.line)
        case .pill: colors.pill
        case .block: colors.block
        }
    }
}
