import SwiftUI

/// `marks` joins the rows by a line with a round mark for each, as the stops of a trip.
public enum DSFieldGroupRail: String, CaseIterable, Sendable { case none, marks }

/// One row of a Field Group: a Text Input, or a Select of the `field` shape, with an accessibility label of its own. An `error` stands in
/// words under the box and is read with this field.
public struct DSGroupField {
    let error: String?
    let view: AnyView

    @MainActor public init(error: String? = nil, @ViewBuilder field: () -> some View) {
        self.error = error
        view = AnyView(field())
    }
}

/// Two or more fields that are filled in together, joined in one box: from and to, a first and a last day. The box has the ground, the
/// corners and the line, and one line goes round all of it while any of them is in use.
public struct DSFieldGroup: View {
    public typealias Rail = DSFieldGroupRail

    enum Divider: String, CaseIterable { case inset, full, none }
    private enum StartMark: String, CaseIterable { case text, accent }

    private let fields: [DSGroupField]
    private let rail: Rail
    private let label: String?
    @DSFieldTheme private var theme
    @Environment(\.dsTheme) private var outside
    @Environment(\.dsFormContext) private var form
    @Environment(\.accessibilityVoiceOverEnabled) private var hasVoiceOver

    /// `accessibilityLabel` names the group, and is not needed inside a Form Field.
    public init(fields: [DSGroupField], rail: Rail = .none, accessibilityLabel: String? = nil) {
        self.fields = fields
        self.rail = rail
        label = accessibilityLabel
    }

    public var body: some View {
        let style = theme.component("fieldGroup"), outset = style.space("outset")
        let group = VStack(alignment: .leading, spacing: theme.component("formField").space("gap")) {
            box(style).padding(.horizontal, -outset)
            ForEach(fields.indices, id: \.self) { if let error = fields[$0].error { note(error) } }
        }
        .dsDimsWhenDisabled()
        // Full Keyboard Access passes over a text field in a group, so there is one only for VoiceOver.
        if hasVoiceOver {
            group.accessibilityElement(children: .contain).accessibilityLabel(label ?? form?.label ?? "").accessibilityHint(form?.isError == true ? "" : form?.note ?? "")
        } else {
            group
        }
    }

    private func context(_ field: DSGroupField) -> DSFormContext { Self.context(field.error, in: form) }

    /// An error of the Form Field is about every field that has none of its own. Its helper is read once, with the group.
    static func context(_ error: String?, in form: DSFormContext?) -> DSFormContext {
        DSFormContext(label: nil, note: error ?? (form?.isError == true ? form?.note : nil), isError: error != nil, requirement: form?.requirement)
    }

    private func box(_ style: DSComponentStyle) -> some View {
        let look = DSFieldLook(group: style)
        return VStack(spacing: 0) {
            ForEach(fields.indices, id: \.self) { index in
                let place = DSGroupRow(isFirst: index == 0, isLast: index == fields.count - 1, hasRail: rail == .marks)
                HStack(spacing: 0) {
                    if rail == .marks { mark(style, look, place) }
                    fields[index].view
                        .environment(\.dsFieldRow, place)
                        .environment(\.dsFormContext, context(fields[index]))
                }
                .overlay(alignment: .top) { if index > 0 { line(style, look) } }
            }
        }
        .overlayPreferenceValue(DSFieldRowStatus.self) { rows in
            let isWrong = rows.isActive ? rows.isActiveError : rows.isError
            DSFieldEdge(look: look, status: DSFieldStatus(isActive: rows.isActive, isError: isWrong || form?.isError == true)).dsAnimates(.quick, value: rows.isActive)
        }
        .modifier(DSBoxModifier(box: DSBox(look.fill(theme), radius: look.radius).solid(in: outside), isPressed: false, hovers: false))
        .environment(\.dsTheme, theme)
        // Only the buttons beside a field give way for it.
        .environment(\.dsIconGrowth, nil)
        .preference(key: DSHasField.self, value: true)
    }

    @ViewBuilder private func line(_ style: DSComponentStyle, _ look: DSFieldLook) -> some View {
        let divider = style.option("divider", as: Divider.self)
        if divider != .none {
            let isInset = divider == .inset
            DSScaledStart(units: rail == .marks && isInset ? theme.size.iconSm : 0, padding: isInset ? DSGroupRow.start(look, theme, hasRail: rail == .marks) : 0) {
                Rectangle().fill(theme.colors.border).frame(height: theme.stroke.hairline)
            }
            .padding(.trailing, isInset ? look.padX : 0)
            .allowsHitTesting(false)
            .accessibilityHidden(true)
        }
    }

    /// A ring in the middle of its row, joined to those of the rows before and after.
    private func mark(_ style: DSComponentStyle, _ look: DSFieldLook, _ row: DSGroupRow) -> some View {
        let isAccent = row.isFirst && style.option("startMark", as: StartMark.self) == .accent
        return VStack(spacing: 0) {
            joint(isShown: !row.isFirst)
            DSRailMark(color: isAccent ? theme.colors.accentText : theme.colors.text)
            joint(isShown: !row.isLast)
        }
        .padding(.leading, look.padX)
        // A field without padding of its own stands a small step from it.
        .padding(.trailing, look.padX > 0 ? 0 : theme.space.sm)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }

    private func joint(isShown: Bool) -> some View {
        Rectangle().fill(isShown ? theme.colors.text : .clear).frame(width: theme.stroke.thin).frame(maxHeight: .infinity)
    }

    private func note(_ error: String) -> some View {
        let text = theme.component("formField").text("helperText")
        return HStack(alignment: .top, spacing: theme.space.xs) {
            DSErrorMark(text: text)
            DSWords(error, text)
        }
        .foregroundStyle(outside.content(.dangerText, .word))
        .accessibilityElement(children: .combine)
    }
}

private struct DSRailMark: View {
    let color: Color
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    var body: some View {
        Circle().strokeBorder(color, lineWidth: theme.size.iconSm * 0.34 * scale).dsIconFrame(theme.size.iconSm)
    }
}

/// Starts after `padding` and a glyph of `units`, which grows with the text.
private struct DSScaledStart<Content: View>: View {
    let units: CGFloat
    let padding: CGFloat
    @ViewBuilder let content: Content
    @DSIconScale private var scale

    var body: some View { content.padding(.leading, padding + units * scale) }
}

/// Where a field stands in its group. The group has the ground, the line and the corners.
struct DSGroupRow {
    let isFirst: Bool
    let isLast: Bool
    let hasRail: Bool

    /// The room before the words of a row, without the mark itself.
    @MainActor static func start(_ look: DSFieldLook, _ theme: DSTheme, hasRail: Bool) -> CGFloat {
        hasRail ? look.padX + (look.padX > 0 ? look.padX : theme.space.sm) : look.padX
    }

    /// A box with the corners of the group that this row reaches.
    func box(_ fill: DSFillStyle, radius: CGFloat) -> DSBox {
        var box = DSBox(fill, radius: isFirst || isLast ? radius : 0)
        if !isFirst { box.squareEdges.insert(.top) }
        if !isLast { box.squareEdges.insert(.bottom) }
        if hasRail { box.squareEdges.insert(.leading) }
        return box
    }
}

/// What the box has to know of the fields in it.
struct DSFieldRowStatus: PreferenceKey {
    struct Value: Equatable {
        var isActive = false
        var isError = false
        /// Whether the one in use is wrong.
        var isActiveError = false
    }

    static var defaultValue: Value { Value() }
    static func reduce(value: inout Value, nextValue: () -> Value) {
        let next = nextValue()
        value = Value(isActive: value.isActive || next.isActive, isError: value.isError || next.isError, isActiveError: value.isActiveError || next.isActiveError)
    }
}

extension EnvironmentValues {
    @Entry var dsFieldRow: DSGroupRow?
}

extension View {
    /// Large words in a row keep room above and below.
    @ViewBuilder func dsRowRoom(_ row: DSGroupRow?) -> some View { if row == nil { self } else { modifier(DSRowRoom()) } }
}

private struct DSRowRoom: ViewModifier {
    @Environment(\.dsTheme) private var theme
    func body(content: Content) -> some View { content.padding(.vertical, theme.space.sm) }
}
