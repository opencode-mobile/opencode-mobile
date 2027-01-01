import SwiftUI

/// Picks one of two to five views or modes.
public struct DSSegmentedControl<Value: Hashable>: View {
    public typealias Width = DSSegmentedControlWidth
    public typealias SegmentContent = DSSegmentedControlContent

    private let segments: [DSInputOption<Value>]
    @Binding private var selection: Value
    private let width: Width
    private let content: SegmentContent
    private let label: String
    /// Counts what the person changed.
    @State private var changes = 0
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.accessibilityReduceMotion) private var reducesMotion
    @Namespace private var thumb
    @DSTextScale private var lineHeight
    @DSIconScale private var iconScale

    /// With `content: .icon` a segment without an icon shows its label.
    public init(
        _ segments: [DSInputOption<Value>],
        selection: Binding<Value>,
        width: Width = .hug,
        content: SegmentContent = .label,
        accessibilityLabel: String
    ) {
        self.segments = segments
        _selection = selection
        self.width = width
        self.content = content
        label = accessibilityLabel
    }

    public var body: some View {
        let line = max(lineHeight(theme.component("segmentedControl").text("text")), theme.size.iconMd * iconScale)
        let look = DSSegmentLook(theme, line: line), stacked = DSSegmentLook(theme, line: line, isStacked: true)
        DSSegmentsSize(spacing: look.spacing, padding: look.pad + look.line, least: theme.size.touch, fillsWidth: width == .fill) {
            if look.shrinks {
                track(look) { HStack(spacing: look.spacing) { buttons(look) }.frame(height: look.height) }
            } else {
                ViewThatFits(in: .horizontal) {
                    track(look) { DSSegmentColumns(spacing: look.spacing) { buttons(look) } }
                    // Labels that do not fit side by side with their words whole stand under each other.
                    track(stacked) { VStack(spacing: stacked.spacing) { buttons(stacked) } }
                }
            }
            ForEach(segments) { DSSegmentFace(option: $0, content: content, isSelected: false, look: look).padding(.horizontal, theme.space.md) }
                .hidden().accessibilityHidden(true)
        }
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
        .dsTicks("segmentedControl", changes)
    }

    private func change(to new: Value) {
        guard new != selection else { return }
        selection = new
        changes += 1
    }

    private func track(_ look: DSSegmentLook, @ViewBuilder _ segments: () -> some View) -> some View {
        segments()
            .dsTouchGap(horizontal: look.isStacked ? .infinity : 0, vertical: look.isStacked ? 0 : .infinity)
            .padding(look.pad + look.line)
            .dsBox(DSBox(look.track, radius: look.radius).filledExactly)
            .animation(look.slides && !reducesMotion ? look.thumbMove : nil, value: selection)
            .dsDimsWhenDisabled(to: theme.component("segmentedControl").between("disabled"), isOneDrawing: look.isSystem)
    }

    private func buttons(_ look: DSSegmentLook) -> some View {
        ForEach(Array(segments.enumerated()), id: \.element.id) { index, segment in button(segment, at: index, look) }
    }

    private func button(_ segment: DSInputOption<Value>, at index: Int, _ look: DSSegmentLook) -> some View {
        let isSelected = segment.value == selection
        let position = DSSegmentPosition(isFirst: index == 0, isLast: index == segments.count - 1)
        func drawn(_ phase: DSControlPhase) -> some View {
            DSSegment(option: segment, content: content, isSelected: isSelected, position: position, look: look, phase: phase, thumb: thumb)
        }
        return Group {
            if look.isSystem {
                Button { change(to: segment.value) } label: { drawn(DSControlPhase(isPressed: false, isFocused: false)).dsInSystemButton(radius: look.selected.radius) }.buttonStyle(.plain)
            } else {
                Button { change(to: segment.value) } label: { EmptyView() }.buttonStyle(DSControlStyle { drawn($0) })
            }
        }
            // A state shown in the playground belongs to the first segment that is not selected.
            .environment(\.dsPreviewState, segment.value == segments.first { $0.value != selection }?.value ? previewState : nil)
            .accessibilityLabel(segment.spoken)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
            .accessibilityIdentifier(segment.identifier ?? "")
            .dsHooksFocus(radius: look.selected.radius) { change(to: segment.value) }
    }
}

public enum DSSegmentedControlWidth: String, CaseIterable, Sendable { case hug, fill }
public enum DSSegmentedControlContent: String, CaseIterable, Sendable { case label, icon }

struct DSSegmentPosition {
    let isFirst: Bool
    let isLast: Bool
}

@MainActor
struct DSSegmentLook {
    enum Indicator: String, CaseIterable { case raised, solid, outline, underline }
    enum Track: String, CaseIterable { case sunken, outline, none }

    let indicator: Indicator
    let track: DSFillStyle
    let radius: CGFloat
    /// The track's border.
    let line: CGFloat
    /// Between the track's border and the segments.
    let pad: CGFloat
    let height: CGFloat
    let text: DSTextStyle
    let selected: DSBox
    let unselected: DSBox
    /// Solid cells in an outlined track share their edges, like a table row.
    let isAttached: Bool
    /// The segments stand under each other.
    let isStacked: Bool
    /// One height, and labels that get smaller where they do not fit.
    let shrinks: Bool
    /// The platform's own plain button round each segment.
    let isSystem: Bool
    /// The thumb slides to another segment.
    let slides: Bool
    let thumbMove: Animation?
    /// Of the colour of a label, which goes with the thumb.
    let labelMove: Animation?
    let countColor: Color
    /// The same on the chosen segment, and the colour of its dot.
    let selectedCount, selectedDot: Color
    /// The blur under the thumb, for a style with one of its own.
    let shadowBlur: CGFloat?

    /// `line` is the height of one line of a label, or of its icon.
    init(_ theme: DSTheme, line lineOfLabel: CGFloat, isStacked: Bool = false) {
        let style = theme.component("segmentedControl"), usual = style.between("height") ?? style.size("height")
        let stroke = style.stroke("stroke")
        let kind = style.option("track", as: Track.self)
        indicator = style.option("indicator", as: Indicator.self)
        self.isStacked = isStacked
        shrinks = style.option("overflow") == "shrink"
        isSystem = style.option("press") == "system"
        slides = indicator == .raised && style.option("thumbMotion") == "slide"
        thumbMove = style.animation("thumb", or: theme.motion.animation(seconds: style.between("slide").map { $0 / 1000 } ?? theme.motion.seconds(.standard)))
        labelMove = slides ? thumbMove : theme.motion.animation(.quick)
        countColor = style.color("countColor")
        shadowBlur = style.between("shadow")
        text = style.text("text")
        isAttached = kind == .outline && indicator == .solid
        switch kind {
        case .sunken: track = theme.fill(.sunken, stroke: stroke)
        case .outline: track = theme.fill(.outline, stroke: stroke)
        case .none: track = theme.fill(.ghost)
        }
        line = track.border == nil ? 0 : track.borderWidth
        pad = kind == .none || isAttached || indicator == .underline ? 0 : style.between("inset") ?? theme.space.xxs
        height = isStacked ? theme.size.touch : usual - 2 * (pad + line)
        radius = isStacked
            ? min(style.radius("radius"), usual / 2)
            : DSBox.radius(style.radius("radius"), oneLine: max(height, lineOfLabel + 2 * theme.space.xxs) + 2 * (pad + line))

        let fill: DSFill = switch indicator {
        case .raised: style.fill("thumbFill")
        case .solid: .solid
        case .outline: .outline
        case .underline: .ghost
        }
        let inner = isAttached || indicator == .underline ? 0 : max(0, radius - line - pad)
        // Solid segments have no border of their own: the track draws the lines.
        var plate = theme.selected(theme.fill(fill, tone: .primary, stroke: indicator == .solid ? 0 : stroke))
        // In dark a raised ground is often no lighter than the track, and would look sunken. A shadow would show through this one.
        let isLit = indicator == .raised && fill == .raised && theme.isDark && !theme.isOnGlass
        if isLit { plate.background = theme.colors.text.opacity(Self.lit) }
        // That ground is lighter than the one the quiet colours are made for.
        selectedCount = isLit ? plate.content : countColor
        selectedDot = !isLit || theme.isSeen(.accent, onText: Self.lit, over: kind == .sunken ? .surfaceSunken : nil) ? theme.colors.accent : plate.content
        selected = DSBox(plate, radius: inner, elevation: indicator == .raised && !isLit ? theme.elevation.low : .none)
        var quiet = theme.fill(.ghost)
        quiet.content = theme.colors.textMuted
        unselected = DSBox(quiet, radius: inner)
    }

    /// How much of the text's colour the chosen segment has over the track in dark.
    private static let lit = 0.12

    var spacing: CGFloat { isAttached ? line : 0 }

    /// The corners of an attached cell that touch the track's corners.
    func corners(_ position: DSSegmentPosition) -> UnevenRoundedRectangle {
        let inner = max(0, radius - line)
        let start = position.isFirst ? inner : 0
        let end = position.isLast ? inner : 0
        return UnevenRoundedRectangle(
            topLeadingRadius: start, bottomLeadingRadius: isStacked ? end : start,
            bottomTrailingRadius: end, topTrailingRadius: isStacked ? start : end,
            style: dsCornerStyle(inner, in: CGSize(width: CGFloat.infinity, height: height))
        )
    }
}

private struct DSSegment<Value: Hashable>: View {
    let option: DSInputOption<Value>
    let content: DSSegmentedControlContent
    let isSelected: Bool
    let position: DSSegmentPosition
    let look: DSSegmentLook
    let phase: DSControlPhase
    let thumb: Namespace.ID
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        let isApart = look.slides, box = isSelected ? look.selected : look.unselected
        cell
            .modifier(DSBoxModifier(box: isSelected && isApart ? DSBox(.plain(box.fill.content), radius: box.radius) : box, isPressed: phase.isPressed, scales: !look.isSystem))
            .background {
                // One thumb for all segments, which goes from the last to the new one.
                if isSelected, isApart {
                    DSSegmentThumb(box: box, blur: look.shadowBlur ?? box.elevation.blur)
                        .matchedGeometryEffect(id: "thumb", in: thumb)
                }
            }
            .modifier(DSSegmentClip(corners: look.isAttached ? look.corners(position) : nil))
            .overlay(alignment: look.isStacked ? .top : .leading) {
                if look.isAttached, !position.isFirst {
                    // In the gap before the cell.
                    Rectangle().fill(theme.colors.borderStrong)
                        .frame(width: look.isStacked ? nil : look.line, height: look.isStacked ? look.line : nil)
                        .offset(x: look.isStacked ? 0 : -look.line, y: look.isStacked ? -look.line : 0)
                }
            }
            .dsFocusRing(radius: box.radius, isFocused: phase.isFocused)
            // A label changes with the thumb that comes to it.
            .animation(reducesMotion ? nil : look.labelMove, value: isSelected)
    }

    @ViewBuilder private var cell: some View {
        if look.shrinks {
            DSSegmentFace(option: option, content: content, isSelected: isSelected, look: look)
                .padding(.horizontal, theme.space.sm)
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .overlay(alignment: .bottom) { underline }
        } else {
            growing
        }
    }

    @ViewBuilder private var underline: some View {
        if isSelected, look.indicator == .underline {
            Rectangle().fill(theme.colors.primary).frame(height: theme.stroke.thick)
        }
    }

    private var growing: some View {
        DSSegmentCell(padding: theme.space.xs, padY: theme.space.xxs, least: CGSize(width: theme.size.touch, height: look.height)) {
            DSSegmentFace(option: option, content: content, isSelected: isSelected, look: look)
            if content == .label || option.icon == nil { DSLongestWord(option.label, look.text) }
        }
        .overlay(alignment: .bottom) { underline }
    }
}

/// One shape with the system's own shadow. Where the style does not draw as the system, it does not show through a faded thumb.
private struct DSSegmentThumb: View {
    let box: DSBox
    let blur: CGFloat
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled

    var body: some View {
        if theme.drawsAsSystem { bordered } else { bordered.dsLayer(isGlass: isEnabled) }
    }

    @ViewBuilder private var bordered: some View {
        if let border = box.fill.border { thumb.overlay { shape.strokeBorder(border, lineWidth: box.fill.borderWidth) } } else { thumb }
    }

    private var shape: DSBoxShape { dsShape(box.radius).like(theme) }

    private var thumb: some View {
        shape.fill(box.fill.background ?? .clear)
            .shadow(color: theme.colors.shadow.opacity(box.elevation.opacity), radius: blur / 2, x: box.elevation.x, y: box.elevation.y)
    }
}

private struct DSSegmentFace<Value: Hashable>: View {
    let option: DSInputOption<Value>
    let content: DSSegmentedControlContent
    let isSelected: Bool
    let look: DSSegmentLook
    @Environment(\.dsTheme) private var theme

    var body: some View {
        // Between the label, the count and the dot, and the dot itself.
        let step: CGFloat = 6
        if option.count == nil, !option.isUnseen {
            label
        } else {
            HStack(spacing: step) {
                label
                if let count = option.count {
                    DSWords(String(count), look.text).monospacedDigit().lineLimit(1).foregroundStyle(isSelected ? look.selectedCount : look.countColor).fixedSize()
                }
                if option.isUnseen { Circle().fill(isSelected ? look.selectedDot : theme.colors.accent).frame(width: step, height: step) }
            }
        }
    }

    @ViewBuilder private var label: some View {
        if content == .icon, let icon = option.icon {
            DSIcon(icon)
        } else {
            DSWords(option.label, look.text).multilineTextAlignment(look.shrinks ? .leading : .center)
                .lineLimit(look.shrinks ? 1 : nil).minimumScaleFactor(look.shrinks ? 0.8 : 1)
        }
    }
}

/// A label in the middle of its segment, which fills its place and never gets narrower than its longest word.
private struct DSSegmentCell: Layout {
    /// The least room beside the label.
    let padding: CGFloat
    let padY: CGFloat
    let least: CGSize

    private func height(_ subviews: Subviews, width: CGFloat) -> CGFloat {
        max(least.height, subviews[0].sizeThatFits(ProposedViewSize(width: max(0, width - 2 * padding), height: nil)).height + 2 * padY)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let word = (subviews.count > 1 ? subviews[1] : subviews[0]).sizeThatFits(.unspecified).width
        let natural = subviews[0].sizeThatFits(.unspecified).width
        let asked = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? natural + 2 * padding
        let width = max(least.width, word + 2 * padding, asked), height = height(subviews, width: width)
        return CGSize(width: width, height: max(height, proposal.height.flatMap { $0.isFinite ? $0 : nil } ?? 0))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let room = ProposedViewSize(width: max(0, bounds.width - 2 * padding), height: nil)
        subviews[0].place(at: CGPoint(x: bounds.midX, y: bounds.midY), anchor: .center, proposal: room)
        for word in subviews.dropFirst() { word.place(at: bounds.origin, proposal: .unspecified) }
    }
}

/// Columns that share the whole width. One with a longer word takes what it needs and the
/// others share the rest. Asked for no width in particular it gives the least it can do with.
struct DSSegmentColumns: Layout {
    let spacing: CGFloat

    /// Nil when they do not fit.
    static func widths(least: [CGFloat], in room: CGFloat) -> [CGFloat]? {
        guard least.reduce(0, +) <= room + 0.01 else { return nil }
        var fixed = Set<Int>()
        while true {
            let share = (room - fixed.map { least[$0] }.reduce(0, +)) / CGFloat(max(1, least.count - fixed.count))
            let wider = least.indices.filter { !fixed.contains($0) && least[$0] > share + 0.01 }
            if wider.isEmpty { return least.indices.map { fixed.contains($0) ? least[$0] : share } }
            fixed.formUnion(wider)
        }
    }

    private func gaps(_ subviews: Subviews) -> CGFloat { spacing * CGFloat(max(0, subviews.count - 1)) }
    private func least(_ subviews: Subviews) -> [CGFloat] { subviews.map { $0.sizeThatFits(ProposedViewSize(width: 0, height: nil)).width } }

    private func columns(_ subviews: Subviews, width: CGFloat) -> [CGFloat] {
        let least = least(subviews)
        return Self.widths(least: least, in: width - gaps(subviews)) ?? least
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? least(subviews).reduce(0, +) + gaps(subviews)
        let heights = zip(subviews, columns(subviews, width: width)).map { $0.sizeThatFits(ProposedViewSize(width: $1, height: nil)).height }
        return CGSize(width: width, height: heights.max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        var x = bounds.minX
        for (view, width) in zip(subviews, columns(subviews, width: bounds.width)) {
            view.place(at: CGPoint(x: x, y: bounds.minY), proposal: ProposedViewSize(width: width, height: bounds.height))
            x += width + spacing
        }
    }
}

/// The control, then its labels with their full padding. They say how wide a control wants to be that hugs its content.
private struct DSSegmentsSize: Layout {
    let spacing, padding: CGFloat
    /// The least width of a segment.
    let least: CGFloat
    let fillsWidth: Bool

    private func width(_ proposal: CGFloat?, _ subviews: Subviews) -> CGFloat {
        let count = CGFloat(subviews.count - 1), widest = subviews.dropFirst().map { $0.sizeThatFits(.unspecified).width }.reduce(least, max)
        let ideal = widest * count + spacing * max(0, count - 1) + 2 * padding
        guard let proposal, proposal.isFinite else { return ideal }
        return fillsWidth ? proposal : min(proposal, ideal)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        subviews[0].sizeThatFits(ProposedViewSize(width: width(proposal.width, subviews), height: nil))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
        for label in subviews.dropFirst() { label.place(at: bounds.origin, proposal: .unspecified) }
    }
}

private struct DSSegmentClip: ViewModifier {
    let corners: UnevenRoundedRectangle?

    func body(content: Content) -> some View {
        if let corners { content.clipShape(corners) } else { content }
    }
}
