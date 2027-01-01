import SwiftUI

/// What a row with `press: ground` draws round its content: its card, the ground of a selected one, and the same ground, a little weaker,
/// while it is pressed.
struct DSRowGround {
    let radius: CGFloat
    /// How far the ground stays inside the row.
    let inset: CGSize
    /// Of a card, and of a selected row.
    let fill: Color?
    let line: Color?
    /// How far the line lies outside the edge.
    let lineOutset: CGFloat
    let pressed: Color
    /// The same ground while a row that was held grows and goes back.
    let popped: Color
    let pressScale: CGFloat
    /// The size a row that was held grows to for a moment.
    let pop: CGFloat?
    /// How strong `disabledPart` is while disabled. Nil is as the style dims, which is all of it.
    let disabled: CGFloat?
    let disabledPart: DisabledPart

    enum DisabledPart: String, CaseIterable { case words, leading, row }

    init(_ style: DSComponentStyle, _ theme: DSTheme, isSelected: Bool, hasFooter: Bool) {
        let isCard = style.option("container") == "card"
        radius = style.radius(isCard ? "containerRadius" : "selectedRadius")
        inset = CGSize(width: style.between("selectedX") ?? 0, height: style.between("selectedY") ?? 0)
        fill = isSelected ? theme.colors.surface : isCard ? theme.colors[.surfaceQuiet] : nil
        // With a footer the card is round both.
        line = isCard && !hasFooter ? theme.colors[.borderSoft] : nil
        lineOutset = style.rowLineOutset(theme.stroke.thin)
        pressed = theme.colors.surface.opacity(style.between("pressStrength") ?? 1)
        popped = theme.colors.surface.opacity(style.between("popStrength") ?? 0)
        pressScale = style.between("pressScale") ?? theme.motion.pressScale
        pop = style.between("pop")
        let isFaint = style.option("disabledLook") == "faint"
        disabled = isFaint ? style.between("disabled") ?? 1 : nil
        disabledPart = isFaint ? style.option("disabledPart", as: DisabledPart.self) : .row
    }
}

private extension DSComponentStyle {
    /// `strokePlace: edge`: half of a card's line lies outside.
    func rowLineOutset(_ line: CGFloat) -> CGFloat { option("strokePlace") == "edge" ? line / 2 : 0 }
}

private struct DSRowGroundModifier: ViewModifier {
    let ground: DSRowGround
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        let shape = DSBoxShape(radius: ground.radius).like(theme)
        let strength: Double = isEnabled || skips ? 1 : ground.disabled.map(Double.init) ?? theme.state.disabledOpacity
        let wordStrength: CGFloat? = switch ground.disabledPart {
        case .words: CGFloat(strength)
        case .leading: 1
        case .row: theme.drawsAsSystem ? nil : 1
        }
        content
            // Without the card. What leads the row is the row's own to weaken.
            .modifier(DSPartStrength(strength: wordStrength))
            .background { if let fill = ground.fill { shape.fill(fill).modifier(DSGroundInset(inset: ground.inset)) } }
            .overlay {
                if let line = ground.line {
                    shape.inset(by: -ground.lineOutset).strokeBorder(line, lineWidth: theme.stroke.thin).allowsHitTesting(false).accessibilityHidden(true)
                }
            }
            .opacity(ground.disabledPart == .row ? strength : 1)
            .environment(\.dsSkipsDimming, skips || !isEnabled)
    }
}

/// Nil for a part that is never weakened by itself: a strength of 1 still moves what is centred between two pixels in it.
struct DSPartStrength: ViewModifier {
    let strength: CGFloat?

    func body(content: Content) -> some View { if let strength { content.opacity(strength) } else { content } }
}

private struct DSGroundInset: ViewModifier {
    let inset: CGSize

    func body(content: Content) -> some View { content.padding(.horizontal, inset.width).padding(.vertical, inset.height).allowsHitTesting(false).accessibilityHidden(true) }
}

extension View {
    /// For a row that is not pressed.
    func dsRowGround(_ ground: DSRowGround) -> some View { modifier(DSRowGroundModifier(ground: ground)) }
}

struct DSRowGroundStyle: ButtonStyle {
    let ground: DSRowGround
    /// Counts how often the row was held.
    let holds: Int

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSRowGroundBody(ground: ground, holds: holds, label: configuration.label, isDown: $0) }
    }
}

/// A screen reader frames a selected row round its ground.
private struct DSGroundFrame: ViewModifier {
    let inset: CGSize

    func body(content: Content) -> some View {
        if inset == .zero { content } else { content.contentShape(.accessibility, DSInsetRect(inset: inset)) }
    }
}

private struct DSInsetRect: Shape {
    let inset: CGSize

    func path(in rect: CGRect) -> Path { Path(rect.insetBy(dx: inset.width, dy: inset.height)) }
}

private struct DSRowGroundBody<Label: View>: View {
    let ground: DSRowGround
    let holds: Int
    let label: Label
    let isDown: Bool
    /// The finger is still down after the row was held, which is no press any more.
    @State private var wasHeld = false
    @State private var size: CGFloat = 1
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.isFocused) private var isFocused
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    var body: some View {
        let isPressed = isDown && isEnabled && !wasHeld, style = theme.component("listItem")
        label
            .dsRowGround(ground)
            .background {
                if isPressed || size != 1 {
                    DSBoxShape(radius: ground.radius).like(theme).fill(isPressed ? ground.pressed : ground.popped).modifier(DSGroundInset(inset: ground.inset))
                }
            }
            .scaleEffect(isPressed ? ground.pressScale : size)
            .animation(reducesMotion ? nil : style.animation("press", or: theme.motion.animation(.quick)), value: isPressed)
            .overlay {
                Color.clear.dsFocusRing(radius: ground.radius, isFocused: isFocused).modifier(DSGroundInset(inset: ground.inset))
            }
            .contentShape(Rectangle())
            .modifier(DSGroundFrame(inset: ground.fill == nil ? .zero : ground.inset))
            .focusEffectDisabled()
            .onChange(of: isDown) { if !isDown { wasHeld = false } }
            .task(id: holds) { await popped() }
    }

    private func popped() async {
        guard holds > 0 else { return }
        wasHeld = isDown
        guard let pop = ground.pop, !reducesMotion else { return }
        let style = theme.component("listItem")
        size = ground.pressScale
        withAnimation(style.animation("pop", or: theme.motion.animation(.quick))) { size = pop }
        // A second hold starts again from the size it finds.
        do { try await Task.sleep(for: .seconds(theme.style.moves["listItem"]?["settle"]?.after ?? 0.1)) } catch { return }
        withAnimation(style.animation("settle", or: theme.motion.animation(.standard))) { size = 1 }
    }
}

/// A row with what stands under it, in one card where it has one.
struct DSRowFrame<Row: View>: View {
    let footer: AnyView
    let style: DSComponentStyle
    let row: Row
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let isCard = style.option("container") == "card", shape = DSBoxShape(radius: style.radius("containerRadius")).like(theme), line = theme.stroke.thin
        VStack(spacing: 0) {
            row
            divider(line)
                .padding(.horizontal, style.between("footerInset") ?? (isCard ? 0 : theme.space.lg))
                .accessibilityHidden(true)
            footer
                .padding(.horizontal, style.between("footerPadX") ?? theme.space.lg)
                .padding(.vertical, style.between("footerPadY") ?? theme.space.md)
                .frame(maxWidth: .infinity, alignment: .leading)
        }
        .background { if isCard { shape.fill(theme.colors[.surfaceQuiet]).accessibilityHidden(true) } }
        .clipShape(shape)
        .overlay {
            if isCard { shape.inset(by: -style.rowLineOutset(line)).strokeBorder(theme.colors[.borderSoft], lineWidth: line).allowsHitTesting(false).accessibilityHidden(true) }
        }
    }

    /// The system's own divider is a pixel thick, and thicker at the large text sizes.
    @ViewBuilder private func divider(_ line: CGFloat) -> some View {
        if style.option("footerStroke") == "system" {
            Divider().overlay(theme.colors[.borderSoft])
        } else {
            Rectangle().fill(theme.colors[.borderSoft]).frame(height: line)
        }
    }
}
