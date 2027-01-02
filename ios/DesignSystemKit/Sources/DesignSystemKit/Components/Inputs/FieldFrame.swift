import SwiftUI

/// The settings every field shares: Text Input, Text Area, Search Field and Select.
struct DSFieldLook {
    enum Field: String, CaseIterable { case outlined, filled, underlined, inverse }
    enum Ground: String, CaseIterable { case auto, surface, bg, deep }
    enum FocusColor: String, CaseIterable { case focus, accent }

    let field: Field
    private(set) var radius: CGFloat
    let stroke: CGFloat
    let focusStroke: CGFloat
    let height: CGFloat
    var padX: CGFloat
    let text: DSTextStyle
    /// Whether other components stand in it, such as chips.
    var isGround = false
    /// What lies under the text, in place of the ground of `field`.
    var ground = Ground.auto
    /// The line of a `filled` field at rest.
    private(set) var line = DSColorRole.border
    private(set) var placeholder = DSColorRole.textMuted
    /// The colour of the line while the field is in use.
    private(set) var focusColor = FocusColor.focus

    /// For one cell of a Code Input, which has no padding of its own.
    init(cell style: DSComponentStyle) {
        self.init(style, field: style.option("field", as: Field.self), focusStroke: style.stroke("focusStroke"), padX: 0, text: style.text("text"))
    }

    /// For `textInput` and the components that extend it.
    init(input style: DSComponentStyle) {
        self.init(style, field: style.option("field", as: Field.self), focusStroke: style.stroke("focusStroke"), padX: style.space("padX"), text: style.text("text"))
        focusColor = style.option("focusColor", as: FocusColor.self)
        readColors(style)
    }

    /// For the box of a Field Group and the rows in it. It is as round as one row can be, and without a ground its text starts at its edge.
    init(group style: DSComponentStyle) {
        self.init(input: style)
        radius = min(radius, height / 2)
        if field == .underlined { padX = 0 }
    }

    private mutating func readColors(_ style: DSComponentStyle) {
        ground = style.option("fieldFill", as: Ground.self)
        line = DSColorRole(rawValue: style.option("lineColor")) ?? line
        placeholder = DSColorRole(rawValue: style.option("placeholderColor")) ?? placeholder
    }

    func fill(_ theme: DSTheme) -> DSFillStyle {
        let theme = isGround ? theme.grounds : theme
        var fill: DSFillStyle
        switch field {
        case .outlined: fill = theme.fill(.surface)
        case .filled: fill = theme.fill(.sunken)
        case .underlined: return theme.fill(.ghost)
        case .inverse: return theme.fill(.inverse)
        }
        switch ground {
        case .auto: break
        case .surface: fill.background = theme.colors.surface
        case .bg: fill.background = theme.colors.bg
        case .deep: fill.background = theme.colors.bgDeep
        }
        return fill
    }

    /// Search Field has no settings for focus stroke, padding and text; the spec names them.
    /// A quiet one is `filled` in every style and has corners and a height of its own.
    init(search theme: DSTheme, isQuiet: Bool = false) {
        let style = theme.component("searchField")
        let field = isQuiet ? .filled : style.option("field", as: Field.self)
        let isUnderlined = field == .underlined
        self.init(
            style, field: field, focusStroke: theme.stroke.thick, padX: isUnderlined ? 0 : theme.space.md, text: theme.type.body,
            radius: isQuiet ? "quietRadius" : "radius", height: isQuiet ? "quietHeight" : "height"
        )
        readColors(style)
    }

    /// With a part at its end the field can get two lines high. Then it has the corners of one line.
    func holding(_ trailing: DSEndPart?) -> DSFieldLook {
        var look = self
        if trailing != nil { look.radius = min(radius, height / 2) }
        return look
    }

    private init(
        _ style: DSComponentStyle, field: Field, focusStroke: CGFloat, padX: CGFloat, text: DSTextStyle,
        radius radiusKey: String = "radius", height heightKey: String = "height"
    ) {
        self.field = field
        radius = field == .underlined ? 0 : style.radius(radiusKey)
        stroke = style.stroke("stroke")
        height = style.size(heightKey)
        self.focusStroke = focusStroke
        self.padX = padX
        self.text = text
    }
}

/// The theme inside a field. On glass a field has a solid fill of its own, so nothing in it stands on the glass.
@propertyWrapper
struct DSFieldTheme: DynamicProperty {
    @Environment(\.dsTheme) private var theme

    var wrappedValue: DSTheme { theme.offGlass }
}

struct DSFieldStatus {
    var isActive = false
    var isError = false
    var isReadOnly = false
    var isPressed = false
    /// A field that opens something is a button. One for text does not answer a pointer.
    var isButton = false
    /// Its content fades by itself, since something in it does not.
    var fadesApart = false
}

extension View {
    /// The field's fill and line around its content. The line lies over the edge, so a thicker one on
    /// focus moves nothing.
    func dsFieldFrame(_ look: DSFieldLook, _ status: DSFieldStatus) -> some View {
        modifier(DSFieldFrame(look: look, status: status))
    }

    /// A tap anywhere in the field that no control takes, such as on its padding.
    func dsFieldTap(_ action: @escaping () -> Void) -> some View { modifier(DSFieldTap(action: action)) }
}

private struct DSFieldTap: ViewModifier {
    let action: () -> Void
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content
            .dsTouchTarget()
            .onTapGesture(perform: action)
    }
}

private struct DSFieldFrame: ViewModifier {
    let look: DSFieldLook
    let status: DSFieldStatus
    @DSFieldTheme private var theme
    @Environment(\.dsTheme) private var outside
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skipsDimming
    @Environment(\.dsFieldRow) private var row

    private var strength: Double { status.fadesApart && !isEnabled && !skipsDimming ? theme.state.disabledOpacity : 1 }

    func body(content: Content) -> some View {
        if let row { inGroup(content, row) } else { alone(content) }
    }

    /// The box of the group has the ground, the corners and the line. A press stays inside its corners.
    private func inGroup(_ content: Content, _ row: DSGroupRow) -> some View {
        content
            .padding(.horizontal, look.padX)
            .frame(maxWidth: .infinity, minHeight: look.height)
            .modifier(DSBoxModifier(box: row.box(theme.fill(.ghost), radius: look.radius), isPressed: status.isPressed, hovers: status.isButton))
            .environment(\.dsTheme, theme)
            .preference(key: DSFieldRowStatus.self, value: DSFieldRowStatus.Value(isActive: status.isActive, isError: status.isError, isActiveError: status.isActive && status.isError))
    }

    private func alone(_ content: Content) -> some View {
        content
            .padding(.horizontal, look.padX)
            .frame(maxWidth: .infinity, minHeight: look.height)
            .overlay { DSFieldEdge(look: look, status: status).opacity(strength) }
            .modifier(DSBoxModifier(box: DSBox(fill, radius: look.radius).solid(in: outside), isPressed: status.isPressed, hovers: status.isButton))
            .environment(\.dsTheme, theme)
            .overlay {
                // `focus` can match the inverse fill, so this field has the ring outside itself instead of a line.
                if look.field == .inverse { Color.clear.dsFocusRing(radius: look.radius, isFocused: status.isActive).allowsHitTesting(false) }
            }
            .dsAnimates(.quick, value: status.isActive)
            .dsFocusMark(.whole)
            // Only the buttons beside a field give way for it.
            .environment(\.dsIconGrowth, nil)
            .preference(key: DSHasField.self, value: true)
    }

    private var fill: DSFillStyle {
        var fill = wholeFill
        if strength < 1 { fill.background = fill.background?.opacity(strength) }
        return fill
    }

    private var wholeFill: DSFillStyle {
        status.isReadOnly ? theme.fill(.ghost) : look.fill(theme)
    }
}

/// The line of a field, at rest and in every state.
struct DSFieldEdge: View {
    let look: DSFieldLook
    let status: DSFieldStatus
    @DSFieldTheme private var theme

    var body: some View {
        let width = lineWidth
        if width > 0 {
            DSFieldLine(radius: look.radius, isUnderline: look.field == .underlined, width: width)
                .stroke(lineColor, style: StrokeStyle(lineWidth: width, dash: status.isReadOnly ? [width * 3, width * 3] : []))
                .allowsHitTesting(false)
                .accessibilityHidden(true)
        }
    }

    private var lineColor: Color {
        if status.isError { return theme.colors.danger }
        if status.isActive { return look.focusColor == .accent ? theme.colors.accent : theme.colors.focus }
        if status.isReadOnly { return theme.colors.textSubtle }
        return look.field == .filled ? theme.colors[look.line] : theme.colors.borderControl
    }

    private var lineWidth: CGFloat {
        if look.field == .inverse { return 0 }
        if status.isActive { return look.focusStroke }
        if status.isError { return max(look.stroke, theme.stroke.thin) }
        if status.isReadOnly { return theme.stroke.thin }
        return look.field == .filled ? look.stroke : max(look.stroke, theme.stroke.thin)
    }
}

/// The outline of a field, or only its bottom edge, drawn inside the bounds.
private struct DSFieldLine: Shape {
    let radius: CGFloat
    let isUnderline: Bool
    let width: CGFloat

    func path(in rect: CGRect) -> Path {
        guard isUnderline else { return dsShape(radius).inset(by: width / 2).path(in: rect) }
        return Path { path in
            path.move(to: CGPoint(x: rect.minX, y: rect.maxY - width / 2))
            path.addLine(to: CGPoint(x: rect.maxX, y: rect.maxY - width / 2))
        }
    }
}

/// Empties a field. It keeps its place while there is nothing to clear.
struct DSFieldClearButton: View {
    @Binding var text: String
    let label: String
    /// `textMuted` when nil.
    var color: Color?
    /// Draws a disc with the cross cut out of it, its edge this far from the end of the space the button is given.
    var discInset: CGFloat?
    let onClear: () -> Void
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    var body: some View {
        Group {
            // Only its place: VoiceOver still finds a button that is hidden.
            if text.isEmpty { Color.clear.dsIconFrame(theme.size.iconLg).allowsHitTesting(false) } else { button }
        }
        .padding(.trailing, discInset.map { $0 - (theme.size.iconLg - theme.size.iconSm) / 2 * scale } ?? 0)
    }

    @ViewBuilder private var button: some View {
        var fill = theme.fill(.ghost)
        let _ = fill.content = color ?? theme.colors.textMuted
        Button {
            text = ""
            onClear()
        } label: {
            glyph.dsIconFrame(theme.size.iconLg)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: theme.shape.full)))
        .environment(\.dsPreviewState, nil)
        .accessibilityLabel(label)
    }

    @ViewBuilder private var glyph: some View {
        let cross = DSIcon(.close, size: .small)
        if discInset == nil {
            cross
        } else {
            // What the field is filled with shows through the cross.
            Circle().dsIconFrame(theme.size.iconSm).overlay { cross.blendMode(.destinationOut) }.compositingGroup()
        }
    }
}

extension DSTheme {
    func placeholder(_ text: String, _ look: DSFieldLook, color: Color? = nil) -> Text { Text(text).foregroundStyle(color ?? colors[look.placeholder]) }
}
