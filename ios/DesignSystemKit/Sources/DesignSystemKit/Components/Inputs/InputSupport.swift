import SwiftUI

/// One choice in a Radio Group, Segmented Control, Chips or Select.
public struct DSInputOption<Value: Hashable>: Identifiable {
    public let value: Value
    public let label: String
    public let icon: DSGlyph?
    /// A dot in place of the icon, for a label with a colour of its own. Chips draw it.
    public let dot: Color?
    /// A number after the label, and a dot after that for something new, which a screen reader hears as `unseenLabel`.
    /// Segmented Control draws them.
    public let count: Int?
    public let isUnseen: Bool
    public let unseenLabel: String
    /// For the app's tests.
    public let identifier: String?
    /// Takes the place of all the words a screen reader hears otherwise.
    public let accessibilityLabel: String?
    /// The next four are drawn by Chips.
    public let letter: DSLeadingLetter?
    /// It opens a menu of other values. The menu is the caller's.
    public let opensMenu: Bool
    public let isMenuOpen: Bool
    /// It turns one thing on or off by itself, and is heard as a switch.
    public let isSwitch: Bool
    public var id: Value { value }

    public init(
        _ value: Value, label: String, icon: DSGlyph? = nil, dot: Color? = nil, count: Int? = nil, isUnseen: Bool = false, unseenLabel: String = "",
        identifier: String? = nil, accessibilityLabel: String? = nil, letter: DSLeadingLetter? = nil, opensMenu: Bool = false, isMenuOpen: Bool = false,
        isSwitch: Bool = false
    ) {
        self.count = count
        self.isUnseen = isUnseen
        self.unseenLabel = unseenLabel
        self.identifier = identifier
        self.accessibilityLabel = accessibilityLabel
        self.value = value
        self.label = label
        self.icon = icon
        self.dot = dot
        self.letter = letter
        self.opensMenu = opensMenu
        self.isMenuOpen = isMenuOpen
        self.isSwitch = isSwitch
    }
}

extension DSInputOption {
    var spoken: String {
        accessibilityLabel ?? ([label] + [count.map(String.init), isUnseen ? unseenLabel : nil].compactMap(\.self).filter { !$0.isEmpty }).joined(separator: ", ")
    }
}

public extension DSInputOption where Value == String {
    /// An option whose label is its value.
    init(_ label: String, icon: DSGlyph? = nil, dot: Color? = nil) { self.init(label, label: label, icon: icon, dot: dot) }
}

/// One letter, or an emoji, on a round ground before a label. Its colours stand for what the caller means by it.
public struct DSLeadingLetter {
    let letter: String
    let color, ground: Color
    let isEmoji: Bool

    /// An emoji is drawn as it is, in a size of its own and without `color`.
    public init(_ letter: String, color: Color, ground: Color, isEmoji: Bool = false) {
        self.isEmoji = isEmoji
        self.letter = letter
        self.color = color
        self.ground = ground
    }
}

/// What a Form Field tells the control inside it, or a Field Group a field in it, which has a label of its own.
struct DSFormContext {
    let label: String?
    let note: String?
    let isError: Bool
    /// The word for "required" or "optional".
    let requirement: String?
}

extension EnvironmentValues {
    @Entry var dsFormContext: DSFormContext?
}

/// Press and focus of a control that draws itself, such as a switch.
struct DSControlPhase {
    let isPressed: Bool
    let isFocused: Bool
}

/// A button style for controls whose drawing depends on more than one box. It adds the disabled
/// opacity and the touch target; the drawing shows press and focus on the part they belong to.
struct DSControlStyle<Drawing: View>: ButtonStyle {
    @ViewBuilder let draw: @MainActor (DSControlPhase) -> Drawing

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSControlBody(isPressed: $0, draw: draw) }
    }
}

private struct DSControlBody<Drawing: View>: View {
    let isPressed: Bool
    let draw: @MainActor (DSControlPhase) -> Drawing
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        draw(DSControlPhase(isPressed: isPressed, isFocused: isFocused))
            .dsDimsWhenDisabled()
            .dsTouchTarget()
            .focusEffectDisabled()
    }
}

/// The drawn part of a checkbox or radio button with its label beside it.
struct DSChoiceRow<Indicator: View>: View {
    let label: String
    @ViewBuilder let indicator: Indicator
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsLeadsRow) private var leadsRow

    var body: some View {
        // At the start of a row the title follows the box, not its touch target.
        let minimum = leadsRow ? 0 : theme.size.touch
        HStack(spacing: theme.space.sm) {
            indicator
            if !label.isEmpty {
                DSWords(label, theme.type.body).multilineTextAlignment(.leading)
            }
        }
        .dsLeastFrame(width: minimum, alignment: .leading)
        .frame(minHeight: minimum)
        .dsTouchTarget()
    }
}

extension EnvironmentValues {
    /// Set by a List Item on its leading picture or control.
    @Entry var dsLeadsRow = false
    /// Set by a List Item on its trailing control.
    @Entry var dsEndsRow = false
}

extension View {
    /// Animates changes of `value` with the style's timing, or not at all with Reduce Motion.
    func dsAnimates(_ speed: DSMotion.Speed, value: some Equatable) -> some View {
        modifier(DSAnimates(speed: speed, value: value))
    }

    /// Label and hint of a text control: its own label, else the Form Field's, else the placeholder.
    func dsInputAccessibility(label: String?, placeholder: String = "") -> some View {
        modifier(DSInputAccessibility(label: label, placeholder: placeholder))
    }
}

private struct DSAnimates<Value: Equatable>: ViewModifier {
    let speed: DSMotion.Speed
    let value: Value
    @Environment(\.dsTheme) private var theme
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    func body(content: Content) -> some View {
        content.animation(reducesMotion ? nil : theme.motion.animation(speed), value: value)
    }
}

private struct DSInputAccessibility: ViewModifier {
    let label: String?
    let placeholder: String
    @Environment(\.dsFormContext) private var form

    func body(content: Content) -> some View {
        content
            .accessibilityLabel(label ?? form?.label ?? placeholder)
            .accessibilityHint([
                form?.requirement,
                form?.note,
            ].compactMap(\.self).filter { !$0.isEmpty }.joined(separator: ". "))
    }
}

/// Lays views out in rows and wraps where the width ends.
/// The room after an item of a flow, when it is not the flow's own.
struct DSInputFlowGap: LayoutValueKey {
    static let defaultValue: CGFloat? = nil
}

struct DSInputFlow: Layout {
    let spacing: CGFloat
    let lineSpacing: CGFloat
    /// Whether items stand in the middle of their line and not at its top.
    var isCentered = false

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let frames = frames(subviews, width: proposal.width ?? .infinity)
        return CGSize(width: frames.map(\.maxX).max() ?? 0, height: frames.map(\.maxY).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for (subview, frame) in zip(subviews, frames(subviews, width: proposal.width ?? bounds.width)) {
            subview.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }

    private func frames(_ subviews: Subviews, width: CGFloat) -> [CGRect] {
        var origin = CGPoint.zero
        var frames: [CGRect] = []
        var line = 0
        func endLine() {
            let height = frames[line...].map(\.height).max() ?? 0
            if isCentered { for index in frames.indices[line...] { frames[index].origin.y += (height - frames[index].height) / 2 } }
            origin = CGPoint(x: 0, y: origin.y + height + lineSpacing)
            line = frames.count
        }
        for subview in subviews {
            var size = subview.sizeThatFits(.unspecified)
            if size.width > width { size = subview.sizeThatFits(ProposedViewSize(width: width, height: nil)) }
            if origin.x > 0, origin.x + size.width > width { endLine() }
            frames.append(CGRect(origin: origin, size: size))
            origin.x += size.width + (subview[DSInputFlowGap.self] ?? spacing)
        }
        endLine()
        return frames
    }
}
