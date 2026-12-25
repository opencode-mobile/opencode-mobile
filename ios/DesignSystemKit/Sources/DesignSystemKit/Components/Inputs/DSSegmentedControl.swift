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
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState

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
        let look = DSSegmentLook(theme)
        DSEqualColumns(spacing: look.isAttached ? look.line : 0, fillsWidth: width == .fill) {
            ForEach(Array(segments.enumerated()), id: \.element.id) { index, segment in
                button(segment, at: index, look)
            }
        }
        .dsTouchGap(horizontal: 0)
        .padding(look.pad + look.line)
        .dsBox(DSBox(look.track, radius: look.radius))
        .accessibilityElement(children: .contain)
        .accessibilityLabel(label)
    }

    private func button(_ segment: DSInputOption<Value>, at index: Int, _ look: DSSegmentLook) -> some View {
        let isSelected = segment.value == selection
        let position = DSSegmentPosition(isFirst: index == 0, isLast: index == segments.count - 1)
        return Button { selection = segment.value } label: { EmptyView() }
            .buttonStyle(DSControlStyle { phase in
                DSSegment(option: segment, content: content, isSelected: isSelected, position: position, look: look, phase: phase)
            })
            // A state shown in the playground belongs to the first segment that is not selected.
            .environment(\.dsPreviewState, segment.value == segments.first { $0.value != selection }?.value ? previewState : nil)
            .accessibilityLabel(segment.label)
            .accessibilityAddTraits(isSelected ? .isSelected : [])
    }
}

public enum DSSegmentedControlWidth: String, CaseIterable, Sendable { case hug, fill }
public enum DSSegmentedControlContent: String, CaseIterable, Sendable { case label, icon }

private struct DSSegmentPosition {
    let isFirst: Bool
    let isLast: Bool
}

@MainActor
private struct DSSegmentLook {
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

    init(_ theme: DSTheme) {
        let style = theme.component("segmentedControl")
        let stroke = style.stroke("stroke")
        let kind = style.option("track", as: Track.self)
        indicator = style.option("indicator", as: Indicator.self)
        radius = style.radius("radius")
        text = style.text("text")
        isAttached = kind == .outline && indicator == .solid
        switch kind {
        case .sunken: track = theme.fill(.sunken, stroke: stroke)
        case .outline: track = theme.fill(.outline, stroke: stroke)
        case .none: track = theme.fill(.ghost)
        }
        line = track.border == nil ? 0 : track.borderWidth
        pad = kind == .none || isAttached || indicator == .underline ? 0 : theme.space.xxs
        height = style.size("height") - 2 * (pad + line)

        let fill: DSFill = switch indicator {
        case .raised: .raised
        case .solid: .solid
        case .outline: .outline
        case .underline: .ghost
        }
        let inner = isAttached || indicator == .underline ? 0 : max(0, radius - line - pad)
        // Solid segments have no border of their own: the track draws the lines.
        selected = DSBox(
            theme.fill(fill, tone: .primary, stroke: indicator == .solid ? 0 : stroke),
            radius: inner,
            elevation: indicator == .raised ? theme.elevation.low : .none
        )
        var quiet = theme.fill(.ghost)
        quiet.content = theme.colors.textMuted
        unselected = DSBox(quiet, radius: inner)
    }

    /// The corners of an attached cell that touch the track's corners.
    func corners(_ position: DSSegmentPosition) -> UnevenRoundedRectangle {
        let inner = max(0, radius - line)
        let start = position.isFirst ? inner : 0
        let end = position.isLast ? inner : 0
        return UnevenRoundedRectangle(
            topLeadingRadius: start, bottomLeadingRadius: start, bottomTrailingRadius: end, topTrailingRadius: end,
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
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let box = isSelected ? look.selected : look.unselected
        cell
            .modifier(DSBoxModifier(box: box, isPressed: phase.isPressed))
            .modifier(DSSegmentClip(corners: look.isAttached ? look.corners(position) : nil))
            .overlay(alignment: .leading) {
                if look.isAttached, !position.isFirst {
                    // In the gap before the cell.
                    HStack(spacing: 0) {
                        Rectangle().fill(theme.colors.borderStrong).frame(width: look.line)
                        Spacer(minLength: 0)
                    }
                    .padding(.leading, -look.line)
                }
            }
            .dsFocusRing(radius: box.radius, isFocused: phase.isFocused)
            .dsAnimates(.quick, value: isSelected)
    }

    private var cell: some View {
        Group {
            if content == .icon, let icon = option.icon {
                DSIcon(icon)
            } else {
                Text(option.label).dsTextStyle(look.text).multilineTextAlignment(.center)
            }
        }
        .padding(.horizontal, theme.space.md)
        .padding(.vertical, theme.space.xxs)
        .frame(minWidth: theme.size.touch, maxWidth: .infinity, minHeight: look.height, maxHeight: .infinity)
        .overlay(alignment: .bottom) {
            if isSelected, look.indicator == .underline {
                Rectangle().fill(theme.colors.primary).frame(height: theme.stroke.thick)
            }
        }
    }
}

private struct DSSegmentClip: ViewModifier {
    let corners: UnevenRoundedRectangle?

    func body(content: Content) -> some View {
        if let corners { content.clipShape(corners) } else { content }
    }
}
