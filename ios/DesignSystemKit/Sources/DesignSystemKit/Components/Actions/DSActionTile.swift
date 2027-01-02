import SwiftUI

/// A tile with an icon and a label, used in grids of actions. It takes its parent's width, and in a Grid
/// the height of its row.
public struct DSActionTile: View {
    public enum Layout: String, CaseIterable, Sendable { case stacked, inline }

    private let glyph: DSGlyph
    private let glyphFill: DSIcon.Fill
    private let source: DSImageSource?
    private let label: String
    private let caption: String?
    private let layout: Layout
    private let isSelected: Bool
    private let action: () -> Void
    private let trailing: DSEndPart?
    private let labelMaxLines: Int?
    private let spoken: String?
    private let badge: AnyView?
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsFillsCell) private var fillsCell
    @Environment(\.isEnabled) private var isEnabled
    @DSDrawnTextSize private var dynamicTypeSize
    @DSIconScale private var iconScale
    @DSTextScale private var lineHeight

    /// `source` is a picture in place of the glyph, in the `inline` layout. `trailing` is one part at the end of that layout: a button that does
    /// something else than the tile, or an Icon, which is small and only shows something. `badge` stands in the top corner of the `stacked`
    /// layout and says nothing by itself: put it into `accessibilityLabel`, which takes the place of label and caption for VoiceOver.
    public init<Trailing: View, Badge: View>(
        _ glyph: DSGlyph = .image,
        glyphFill: DSIcon.Fill = .outline,
        source: DSImageSource? = nil,
        label: String,
        labelMaxLines: Int? = nil,
        caption: String? = nil,
        layout: Layout = .stacked,
        isSelected: Bool = false,
        accessibilityLabel: String? = nil,
        action: @escaping () -> Void,
        @ViewBuilder trailing: () -> Trailing = { EmptyView() },
        @ViewBuilder badge: () -> Badge = { EmptyView() }
    ) {
        self.labelMaxLines = labelMaxLines
        spoken = accessibilityLabel
        self.badge = dsSlot(badge())
        self.glyph = glyph
        self.glyphFill = glyphFill
        self.source = source
        self.label = label
        self.caption = caption
        self.layout = layout
        self.isSelected = isSelected
        self.action = action
        self.trailing = DSEndPart(trailing())
    }

    public var body: some View {
        Button(action: action) {
            switch layout {
            case .stacked: stacked
            case .inline: if trailing != nil { ended(isFront: false) } else if let source { pictured(source) } else { inline }
            }
        }
        .buttonStyle(DSPressableStyle(box: box, look: press))
        .transformEnvironment(\.dsSkipsDimming) { if isQuiet { $0 = true } }
        .modifier(DSOwnLabel(label: spoken))
        .dsHooksFocus(radius: box.radius, activate: action)
        .accessibilityAddTraits(isSelected ? .isSelected : [])
        // Over the tile and not in it, so each is a button of its own, and VoiceOver comes to the tile first.
        .modifier(DSUnderPart(isOn: layout == .inline && trailing != nil, part: ended(isFront: true)))
    }

    /// The inline layout with a part at its end. The tile draws all but that part, and in front of it is the same layout with only that part.
    @ViewBuilder private func ended(isFront: Bool) -> some View {
        if let trailing {
            let height = max(theme.size.touch, lineHeight(theme.type.label))
            let row = DSTileRow(
                gap: source == nil ? theme.space.md : theme.space.sm, below: theme.space.sm, step: theme.space.xs,
                start: source == nil ? theme.space.md : theme.size.touch + theme.space.sm, end: theme.space.md,
                padY: source == nil ? theme.space.md : theme.space.xs, isButton: !trailing.isIcon
            ) {
                Group {
                    if source == nil { DSIcon(glyph, size: .large, fill: glyphFill).layoutValue(key: DSFieldPart.self, value: .lead) }
                    words.layoutValue(key: DSFieldPart.self, value: .words)
                    if isSelected { DSIcon(.check, size: .small).layoutValue(key: DSFieldPart.self, value: .after) }
                }
                .opacity(isFront ? 0 : 1).allowsHitTesting(!isFront).accessibilityHidden(isFront)
                trailing.view
                    .environment(\.dsEndPlace, DSEndPlace(height: height, edge: theme.space.md, step: theme.space.xs))
                    .environment(\.dsGlyphSide, theme.size.iconSm)
                    .environment(\.dsGlyphInk, isSelected ? box.fill.content : theme.colors.textMuted)
                    .opacity(isFront ? 1 : 0).allowsHitTesting(isFront && !trailing.isIcon)
                    .accessibilityHidden(!isFront || trailing.isIcon)
                    .environment(\.dsHoldsRoomOnly, !isFront)
                    .layoutValue(key: DSFieldPart.self, value: .trailing)
            }
            .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
            if let source, !isFront {
                row.background(alignment: .leading) { DSBarePicture(source: source).frame(width: theme.size.touch).clipped() }
                    .clipShape(dsShape(box.radius))
            } else {
                row
            }
        }
    }

    private var style: DSComponentStyle { theme.component("actionTile") }

    /// `disabledLook: quiet`: the ground stays, and what is on it is weaker.
    private var isQuiet: Bool { !isEnabled && style.option("disabledLook") == "quiet" }

    private var press: DSPressLook {
        guard style.option("press") == "ground" else { return DSPressLook(scale: style.between("pressScale")) }
        return DSPressLook(move: style.animation("press", or: theme.motion.animation(.standard)), ground: theme.colors[.surfacePressed], hasTint: false, scale: style.between("pressScale"))
    }

    private var stacked: some View {
        let top = style.between("padTop") ?? theme.space.md, bottom = style.between("padBottom") ?? theme.space.md, side = style.between("padX") ?? theme.space.md
        return words
            .padding(.top, theme.size.iconLg * iconScale + theme.space.md)
            .frame(
                maxWidth: .infinity,
                minHeight: (style.between("minHeight") ?? theme.size.row * 2) - top - bottom,
                maxHeight: fillsCell ? .infinity : nil,
                alignment: .bottomLeading
            )
            .overlay(alignment: .topLeading) { DSIcon(glyph, size: .large, fill: glyphFill).environment(\.dsGlyphInk, isQuiet ? quietColors.glyph : nil) }
            .overlay(alignment: .topTrailing) { if isSelected { DSIcon(.check, size: .small) } }
            .padding(.top, top).padding(.bottom, bottom).padding(.horizontal, side)
            .overlay(alignment: .topTrailing) { if let badge, !isSelected { badge.padding(theme.space.md).accessibilityHidden(true) } }
            .opacity(isQuiet ? style.between("disabled") ?? theme.state.disabledOpacity : 1)
    }

    private var quietColors: (words: Color, glyph: Color) {
        style.option("disabledColor") == "muted" ? (theme.colors.textMuted, theme.colors.textMuted) : (theme.colors[.textDisabled], theme.colors[.glyphMuted])
    }

    private var inline: some View {
        HStack(spacing: theme.space.md) {
            DSIcon(glyph, size: .large, fill: glyphFill)
            words.frame(maxWidth: .infinity, alignment: .leading)
            if isSelected { DSIcon(.check, size: .small) }
        }
        .padding(theme.space.md)
        .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
    }

    /// The words set the height and the picture stands behind their start, as tall as the tile.
    private func pictured(_ source: DSImageSource) -> some View {
        HStack(spacing: theme.space.sm) {
            words.frame(maxWidth: .infinity, alignment: .leading)
            if isSelected { DSIcon(.check, size: .small) }
        }
        .padding(.vertical, theme.space.xs)
        .padding(.leading, theme.size.touch + theme.space.sm)
        .padding(.trailing, theme.space.md)
        .frame(minHeight: theme.size.touch, maxHeight: fillsCell ? .infinity : nil)
        .background(alignment: .leading) {
            DSBarePicture(source: source).frame(width: theme.size.touch).clipped()
        }
        .clipShape(dsShape(box.radius))
    }

    private var words: some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            DSText(label, role: DSTextRole(rawValue: style.option("labelText")) ?? .label)
                .lineLimit(labelMaxLines ?? (source == nil || layout == .stacked || dynamicTypeSize.isAccessibilitySize ? nil : 2))
            if let caption { DSText(caption, role: .caption, tone: isSelected ? .default : .muted) }
        }
        .multilineTextAlignment(.leading)
        // Never cut short by a rounded height at large text sizes.
        .fixedSize(horizontal: false, vertical: true)
        .dsAsksForWords((labelMaxLines == nil ? [(label, style.text("labelText"))] : []) + (caption.map { [($0, theme.type.caption)] } ?? []))
    }

    private var box: DSBox {
        let stroke = style.stroke("stroke")
        var fill = theme.fill(isSelected ? .tonal : style.fill("fill"), tone: isSelected ? .accent : .neutral, stroke: stroke)
        if isSelected, stroke > 0 { fill.border = theme.marks.accentText }
        if isQuiet { fill.content = quietColors.words }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation")).filledExactly
    }
}

/// The caller's words in place of what a control says by itself.
struct DSOwnLabel: ViewModifier {
    let label: String?

    func body(content: Content) -> some View { if let label { content.accessibilityLabel(label) } else { content } }
}

private struct DSUnderPart<Part: View>: ViewModifier {
    let isOn: Bool
    let part: Part

    func body(content: Content) -> some View {
        if isOn {
            content.accessibilitySortPriority(1).overlay { part }.accessibilityElement(children: .contain)
        } else {
            content
        }
    }
}

/// An inline tile with a part at its end: beside the words, or below them at the end when the words would get too narrow or one of them would
/// break.
private struct DSTileRow: Layout {
    static let least: CGFloat = 96

    let gap: CGFloat
    let below: CGFloat
    let step: CGFloat
    let start: CGFloat
    let end: CGFloat
    let padY: CGFloat
    /// A button may stand in the padding above and below it.
    let isButton: Bool

    private func plan(_ subviews: Subviews, width: CGFloat) -> (frames: [CGRect], height: CGFloat) {
        func indices(_ part: DSFieldPart.Part) -> [Int] { subviews.indices.filter { subviews[$0][DSFieldPart.self] == part } }
        let sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        let inner = max(0, width - start - end)
        let taken = (indices(.lead) + indices(.after)).map { sizes[$0].width + gap }.reduce(0, +)
        var frames = sizes.map { CGRect(origin: .zero, size: $0) }
        guard let words = indices(.words).first, let last = indices(.trailing).first else { return (frames, 0) }
        let least = max(Self.least, subviews[words].sizeThatFits(ProposedViewSize(width: 0, height: nil)).width)
        let isBelow = inner - taken - gap - sizes[last].width < least - 0.01
        let room = max(0, inner - taken - (isBelow ? 0 : gap + sizes[last].width))
        frames[words].size = CGSize(width: room, height: subviews[words].sizeThatFits(ProposedViewSize(width: room, height: nil)).height)
        let line = (indices(.lead) + indices(.after) + [words]).map { frames[$0].height }.max() ?? 0
        let endPad = isButton ? step : padY
        let height = isBelow ? padY + line + below + sizes[last].height + endPad : max(line + padY * 2, sizes[last].height + endPad * 2)
        let middle = isBelow ? padY + line / 2 : height / 2
        var x = start
        for index in indices(.lead) + [words] + indices(.after) {
            frames[index].origin = CGPoint(x: x, y: middle - frames[index].height / 2)
            x += frames[index].width + gap
        }
        if isBelow, sizes[last].width > inner { frames[last].size = subviews[last].sizeThatFits(ProposedViewSize(width: inner, height: nil)) }
        frames[last].origin = CGPoint(x: width - end - frames[last].width, y: isBelow ? padY + line + below : middle - frames[last].height / 2)
        return (frames, height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + gap * CGFloat(max(0, subviews.count - 1)) + start + end
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? ideal
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width), top = bounds.minY + max(0, bounds.height - plan.height) / 2
        for (view, frame) in zip(subviews, plan.frames) {
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: top + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
