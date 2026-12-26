import SwiftUI

/// The settings every field shares: Text Input, Text Area, Search Field and Select.
struct DSFieldLook {
    enum Field: String, CaseIterable { case outlined, filled, underlined, inverse }

    let field: Field
    let radius: CGFloat
    let stroke: CGFloat
    let focusStroke: CGFloat
    let height: CGFloat
    let padX: CGFloat
    let text: DSTextStyle

    /// For `textInput` and the components that extend it.
    init(input style: DSComponentStyle) {
        self.init(style, field: style.option("field", as: Field.self), focusStroke: style.stroke("focusStroke"), padX: style.space("padX"), text: style.text("text"))
    }

    /// Search Field has no settings for focus stroke, padding and text; the spec names them.
    /// A quiet one is `filled` in every style and has corners of its own.
    init(search theme: DSTheme, isQuiet: Bool = false) {
        let style = theme.component("searchField")
        let field = isQuiet ? .filled : style.option("field", as: Field.self)
        let isUnderlined = field == .underlined
        self.init(
            style, field: field, focusStroke: theme.stroke.thick, padX: isUnderlined ? 0 : theme.space.md, text: theme.type.body,
            radius: isQuiet ? "quietRadius" : "radius"
        )
    }

    private init(_ style: DSComponentStyle, field: Field, focusStroke: CGFloat, padX: CGFloat, text: DSTextStyle, radius key: String = "radius") {
        self.field = field
        radius = field == .underlined ? 0 : style.radius(key)
        stroke = style.stroke("stroke")
        height = style.size("height")
        self.focusStroke = focusStroke
        self.padX = padX
        self.text = text
    }
}

struct DSFieldStatus {
    var isActive = false
    var isError = false
    var isReadOnly = false
    var isPressed = false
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
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        let width = lineWidth
        content
            .padding(.horizontal, look.padX)
            .frame(maxWidth: .infinity, minHeight: look.height)
            .overlay {
                if width > 0 {
                    DSFieldLine(radius: look.radius, isUnderline: look.field == .underlined, width: width)
                        .stroke(lineColor, style: StrokeStyle(lineWidth: width, dash: status.isReadOnly ? [width * 3, width * 3] : []))
                        .allowsHitTesting(false)
                        .accessibilityHidden(true)
                }
            }
            .modifier(DSBoxModifier(box: DSBox(fill, radius: look.radius), isPressed: status.isPressed))
            .overlay {
                // `focus` can match the inverse fill, so this field has the ring outside itself instead of a line.
                if look.field == .inverse { Color.clear.dsFocusRing(radius: look.radius, isFocused: status.isActive).allowsHitTesting(false) }
            }
            .dsAnimates(.quick, value: status.isActive)
    }

    private var fill: DSFillStyle {
        guard !status.isReadOnly else { return theme.fill(.ghost) }
        return switch look.field {
        case .outlined: theme.fill(.surface)
        case .filled: theme.fill(.sunken)
        case .underlined: theme.fill(.ghost)
        case .inverse: theme.fill(.inverse)
        }
    }

    private var lineColor: Color {
        if status.isError { return theme.colors.danger }
        if status.isActive { return theme.colors.focus }
        if status.isReadOnly { return theme.colors.textSubtle }
        return look.field == .filled ? theme.colors.border : theme.colors.borderStrong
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
    let onClear: () -> Void
    @Environment(\.dsTheme) private var theme

    var body: some View {
        var fill = theme.fill(.ghost)
        let _ = fill.content = color ?? theme.colors.textMuted
        Button {
            text = ""
            onClear()
        } label: {
            DSIcon(.close, size: .small).dsIconFrame(theme.size.iconLg)
        }
        .buttonStyle(.dsPressable(DSBox(fill, radius: theme.shape.full)))
        .environment(\.dsPreviewState, nil)
        .opacity(text.isEmpty ? 0 : 1)
        .allowsHitTesting(!text.isEmpty)
        .accessibilityHidden(text.isEmpty)
        .accessibilityLabel(label)
    }
}

extension DSTheme {
    func placeholder(_ text: String, color: Color? = nil) -> Text { Text(text).foregroundStyle(color ?? colors.textMuted) }
}
