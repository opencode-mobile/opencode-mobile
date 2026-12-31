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
    let pressed: Color
    let pressScale: CGFloat
    /// The size a row that was held grows to for a moment.
    let pop: CGFloat?
    /// How strong all of it is while disabled. Nil is as the style dims.
    let disabled: CGFloat?

    init(_ style: DSComponentStyle, _ theme: DSTheme, isSelected: Bool, hasFooter: Bool) {
        let isCard = style.option("container") == "card"
        radius = style.radius(isCard ? "containerRadius" : "selectedRadius")
        inset = CGSize(width: style.between("selectedX") ?? 0, height: style.between("selectedY") ?? 0)
        fill = isSelected ? theme.colors.surface : isCard ? theme.colors[.surfaceQuiet] : nil
        // With a footer the card is round both.
        line = isCard && !hasFooter ? theme.colors[.borderSoft] : nil
        pressed = theme.colors.surface.opacity(style.between("pressStrength") ?? 1)
        pressScale = style.between("pressScale") ?? theme.motion.pressScale
        pop = style.between("pop")
        disabled = style.option("disabledLook") == "faint" ? style.between("disabled") ?? 1 : nil
    }
}

private struct DSRowGroundModifier: ViewModifier {
    let ground: DSRowGround
    @Environment(\.dsTheme) private var theme
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skips

    func body(content: Content) -> some View {
        let shape = DSBoxShape(radius: ground.radius).like(theme)
        content
            .background { if let fill = ground.fill { shape.fill(fill).modifier(DSGroundInset(inset: ground.inset)) } }
            .overlay {
                if let line = ground.line {
                    shape.inset(by: -theme.stroke.thin / 2).strokeBorder(line, lineWidth: theme.stroke.thin).allowsHitTesting(false).accessibilityHidden(true)
                }
            }
            .opacity(isEnabled || skips ? 1 : ground.disabled ?? theme.state.disabledOpacity)
            .environment(\.dsSkipsDimming, skips || !isEnabled)
    }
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
                    DSBoxShape(radius: ground.radius).like(theme).fill(ground.pressed.opacity(isPressed ? 1 : 0.6)).modifier(DSGroundInset(inset: ground.inset))
                }
            }
            .scaleEffect(isPressed ? ground.pressScale : size)
            .animation(reducesMotion ? nil : style.animation("press", or: theme.motion.animation(.quick)), value: isPressed)
            .overlay {
                Color.clear.dsFocusRing(radius: ground.radius, isFocused: isFocused).modifier(DSGroundInset(inset: ground.inset))
            }
            .contentShape(Rectangle())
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
            Rectangle().fill(theme.colors[.borderSoft]).frame(height: line)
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
            if isCard { shape.inset(by: -line / 2).strokeBorder(theme.colors[.borderSoft], lineWidth: line).allowsHitTesting(false).accessibilityHidden(true) }
        }
    }
}
