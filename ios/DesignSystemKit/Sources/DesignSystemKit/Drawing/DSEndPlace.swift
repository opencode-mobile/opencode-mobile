import SwiftUI

/// The place at the end of a field or an Action Tile, for the one part that stands there. A button there reads it: how tall it may be and how
/// far it goes into the padding.
struct DSEndPlace {
    /// The height of the field or tile.
    let height: CGFloat
    /// Its padding at the end.
    let edge: CGFloat
    let step: CGFloat
    /// For content without a fill, on a field with a colour of its own.
    var ink: Color?
    /// How far a touch target may grow towards the start.
    var startReach = CGFloat.infinity

    /// A button is never taller.
    var cap: CGFloat { height - step * 2 }

    /// A button's fill here. On an inverse field `primary` can be the colour of the field itself, so the button takes that of its words.
    /// What has no fill has only the colour of the words.
    func worn(_ fill: DSFillStyle, isPrimary: Bool, in theme: DSTheme) -> DSFillStyle {
        guard let ink else { return fill }
        guard fill.background != nil else { return fill.withContent(ink) }
        guard isPrimary else { return fill }
        return DSFillStyle(background: ink, content: theme.colors.surfaceInverse, border: fill.border == nil ? nil : ink, borderWidth: fill.borderWidth)
    }

    /// The button's box with that fill. On an inverse field a see-through one lies over the page's colour, or its glyph could not be read.
    func laid(_ box: DSBox, in theme: DSTheme) -> DSBox {
        guard ink != nil, let background = box.fill.background, background.resolve(in: EnvironmentValues()).opacity < 1 else { return box }
        var box = box
        box.ground = theme.colors.bg
        return box
    }

    /// The padding after a button: one with a shape at rest stands a small step from the end, and the content of a bare one, `inset` inside
    /// it, on the padding.
    func offset(isBare: Bool, inset: CGFloat) -> CGFloat { isBare ? -inset : step - edge }
}

extension DSFillStyle {
    /// Whether nothing shows at rest but the content.
    var isBare: Bool { background == nil && border == nil }
}

/// A button, or only the room it takes, where the button itself is drawn somewhere else.
struct DSButtonOrRoom<Label: View>: View {
    let action: () -> Void
    @ViewBuilder let label: Label
    @Environment(\.dsHoldsRoomOnly) private var holdsRoomOnly

    var body: some View {
        if holdsRoomOnly { label.hidden() } else { Button(action: action) { label } }
    }
}

extension EnvironmentValues {
    @Entry var dsHoldsRoomOnly = false
    @Entry var dsEndPlace: DSEndPlace?
    /// A size for the Icons in a slot that has one, and a colour for all of them.
    @Entry var dsGlyphSide: CGFloat?
    @Entry var dsGlyphInk: Color?
    /// How far touch targets grow towards the start, when that differs from the end.
    @Entry var dsTouchReachStart: CGFloat?
    /// The focus ring lies inside the shape.
    @Entry var dsRingIsInside = false
}

extension View {
    /// Moves a button to its place at the end, and keeps its touch target in the field.
    func dsStands(in place: DSEndPlace?, height: CGFloat, isBare: Bool, inset: CGFloat) -> some View {
        modifier(DSStandsAtEnd(place: place, height: height, offset: place?.offset(isBare: isBare, inset: inset) ?? 0))
    }
}

private struct DSStandsAtEnd: ViewModifier {
    let place: DSEndPlace?
    let height: CGFloat
    let offset: CGFloat

    func body(content: Content) -> some View {
        content
            .transformEnvironment(\.dsTouchReach) {
                if let place { $0 = CGSize(width: max(0, place.edge + offset), height: max(0, (place.height - height) / 2)) }
            }
            .transformEnvironment(\.dsTouchReachStart) { if let place { $0 = place.startReach } }
            .transformEnvironment(\.dsRingIsInside) { if place != nil { $0 = true } }
            .padding(.trailing, offset)
    }
}

/// The part at the end as the caller gave it, or nil when there is none.
struct DSEndPart {
    let view: AnyView
    /// An Icon only shows something: a tap on it is a tap on what it stands in.
    let isIcon: Bool

    @MainActor init?<Part: View>(_ part: Part) {
        guard Part.self != EmptyView.self else { return nil }
        isIcon = Part.self == DSIcon.self
        view = AnyView(part)
    }
}

/// A slot of a component as one view, or nil where nothing was put into it, an `if` without its case included.
@MainActor func dsSlot<Slot: View>(_ slot: Slot) -> AnyView? {
    Slot.self == EmptyView.self || (slot as? any DSMaybeEmpty)?.isEmpty == true ? nil : AnyView(slot)
}

private protocol DSMaybeEmpty { var isEmpty: Bool { get } }
extension Optional: DSMaybeEmpty where Wrapped: View { fileprivate var isEmpty: Bool { self == nil } }

struct DSFieldPart: LayoutValueKey {
    enum Part { case lead, words, after, rule, trailing }
    static let defaultValue = Part.words
}

/// The content of a one-line field: an icon, the text, what belongs to the text, and `trailing` after a line. Without `trailing` it is a
/// plain row.
struct DSFieldContent<Lead: View, Words: View, After: View>: View {
    let look: DSFieldLook
    let trailing: DSEndPart?
    /// Whether a button for the text stands before `trailing`.
    var hasClear = false
    let rule: CGFloat
    @ViewBuilder let lead: Lead
    @ViewBuilder let words: Words
    @ViewBuilder let after: After
    @DSFieldTheme private var theme
    @DSTextScale private var lineHeight

    var body: some View {
        let space = theme.space, height = max(look.height, lineHeight(look.text))
        let layout = trailing == nil ? AnyLayout(HStackLayout(spacing: space.sm)) : AnyLayout(DSFieldRow(gap: space.sm, step: space.xs, height: height, isButton: trailing?.isIcon == false, rule: rule, ruleHeight: theme.size.iconMd))
        layout {
            // The field fades and what stands at its end does not.
            Group {
                lead.layoutValue(key: DSFieldPart.self, value: .lead)
                words.layoutValue(key: DSFieldPart.self, value: .words)
                after.environment(\.dsTouchReachStart, trailing == nil ? nil : .infinity)
                    .transformEnvironment(\.dsTouchReach) { if trailing != nil { $0.width = space.sm / 2 } }
                    .layoutValue(key: DSFieldPart.self, value: .after)
                if trailing != nil, rule > 0 {
                    Rectangle().fill(theme.colors.border).accessibilityHidden(true).allowsHitTesting(false).layoutValue(key: DSFieldPart.self, value: .rule)
                }
            }
            .dsDimsWhenDisabled(trailing != nil)
            if let trailing {
                trailing.view
                    .allowsHitTesting(!trailing.isIcon)
                    .environment(\.isEnabled, true)
                    .environment(\.dsPreviewState, nil)
                    .environment(\.dsGlyphInk, ink)
                    .environment(\.dsEndPlace, DSEndPlace(
                        height: height, edge: look.field == .underlined ? space.xs : look.padX, step: space.xs, ink: ink,
                        startReach: hasClear ? space.sm / 2 : .infinity
                    ))
                    .layoutValue(key: DSFieldPart.self, value: .trailing)
            }
        }
    }

    private var ink: Color? { look.field == .inverse ? theme.colors.textInverse : nil }
}

/// Keeps room for the text beside the part at the end: a Button there drops its label, and one without a glyph goes below the text.
private struct DSFieldRow: Layout {
    static let least: CGFloat = 96

    let gap: CGFloat
    let step: CGFloat
    let height: CGFloat
    /// A button has a small step above and below it.
    let isButton: Bool
    let rule: CGFloat
    let ruleHeight: CGFloat

    private struct Plan {
        var frames: [Int: CGRect] = [:]
        var height: CGFloat = 0
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        func indices(_ part: DSFieldPart.Part) -> [Int] { subviews.indices.filter { subviews[$0][DSFieldPart.self] == part } }
        let fixed = (indices(.lead) + indices(.after)).map { ($0, subviews[$0].sizeThatFits(.unspecified)) }
        let taken = fixed.map { $0.1.width + gap }.reduce(0, +)
        let end = indices(.trailing).first
        var endSize = end.map { subviews[$0].sizeThatFits(.unspecified) } ?? .zero, isBelow = false
        if let end, subviews[end][DSHasLabel.self], width - taken - endSize.width - gap < Self.least {
            if subviews[end][DSLabelDrop.self] == nil { isBelow = true } else { endSize = subviews[end].sizeThatFits(ProposedViewSize(width: 0, height: nil)) }
        }
        let room = max(0, width - taken - (end == nil || isBelow ? 0 : endSize.width + gap))
        let words = indices(.words).map { ($0, CGSize(width: room, height: subviews[$0].sizeThatFits(ProposedViewSize(width: room, height: nil)).height)) }
        let line = (fixed + words).map(\.1.height).max() ?? 0
        let first = isBelow ? max(line, height) : max(line, end == nil ? 0 : endSize.height + (isButton ? step * 2 : 0))
        var plan = Plan(height: first), x: CGFloat = 0
        for (index, size) in indices(.lead).compactMap({ index in fixed.first { $0.0 == index } }) + words + indices(.after).compactMap({ index in fixed.first { $0.0 == index } }) {
            plan.frames[index] = CGRect(origin: CGPoint(x: x, y: (first - size.height) / 2), size: size)
            x += size.width + gap
        }
        guard let end else { return plan }
        if isBelow {
            // A small step under the text, which stands where it does in a field of one line.
            let y = (first + line) / 2 + step
            if endSize.width > width { endSize = subviews[end].sizeThatFits(ProposedViewSize(width: width, height: nil)) }
            plan.frames[end] = CGRect(origin: CGPoint(x: max(0, width - endSize.width), y: y), size: endSize)
            plan.height = max(first, y + endSize.height + step)
        } else {
            plan.frames[end] = CGRect(origin: CGPoint(x: x, y: (first - endSize.height) / 2), size: endSize)
            for index in indices(.rule) {
                plan.frames[index] = CGRect(x: x - gap / 2 - rule / 2, y: (first - ruleHeight) / 2, width: rule, height: ruleHeight)
            }
        }
        return plan
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let shown = subviews.filter { $0[DSFieldPart.self] != .rule }
        let ideal = shown.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + gap * CGFloat(max(0, shown.count - 1))
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? ideal
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        for index in subviews.indices {
            // The line has no place when the part went below or is not there.
            let frame = plan.frames[index] ?? .zero
            subviews[index].place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
