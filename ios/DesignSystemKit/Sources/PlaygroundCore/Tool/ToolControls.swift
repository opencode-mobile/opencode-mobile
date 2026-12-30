import DesignSystemKit
import SwiftUI

/// More room for a finger than a control is tall, without taking any from its neighbours at the sides.
public struct ToolReach: Shape {
    private let top, bottom: CGFloat

    public init(top: CGFloat, bottom: CGFloat) {
        self.top = top
        self.bottom = bottom
    }

    public init(_ both: CGFloat) { self.init(top: both, bottom: both) }

    public nonisolated func path(in rect: CGRect) -> Path {
        Path(CGRect(x: rect.minX, y: rect.minY - top, width: rect.width, height: rect.height + top + bottom))
    }
}

/// Nothing round a control until it is pressed.
public struct ToolPress: ButtonStyle {
    /// How far the fill reaches past the label at the sides.
    private let outset: CGFloat
    @Environment(\.isEnabled) private var isEnabled

    public init(outset: CGFloat = 0) { self.outset = outset }

    public func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background {
                if configuration.isPressed { RoundedRectangle(cornerRadius: ToolSize.control).fill(ToolColor.fill).padding(.horizontal, -outset) }
            }
            .opacity(isEnabled ? 1 : 0.4)
    }
}

/// A quiet button: a glyph, words or both.
public struct ToolButton: View {
    private let glyph: DSGlyph?
    private let title: String
    private let showsTitle: Bool
    private let action: () -> Void

    public init(_ title: String, glyph: DSGlyph? = nil, showsTitle: Bool = true, action: @escaping () -> Void) {
        self.title = title
        self.glyph = glyph
        self.showsTitle = showsTitle
        self.action = action
    }

    public var body: some View {
        Button(action: action) {
            HStack(spacing: 6) {
                if let glyph { ToolGlyph(glyph).foregroundStyle(ToolColor.muted) }
                if showsTitle { Text(title).tool(.ui).lineLimit(1) }
            }
            .padding(.horizontal, 8)
            .frame(minWidth: showsTitle ? nil : ToolSize.touch, minHeight: 32)
            .contentShape(ToolReach(6))
        }
        .buttonStyle(ToolPress())
        .accessibilityLabel(title)
    }
}

/// The name of what is chosen and the chevron of its menu.
public struct ToolMenuLabel: View {
    private let title: String
    private let color: ToolColor

    public init(_ title: String, color: ToolColor = .text) {
        self.title = title
        self.color = color
    }

    public var body: some View {
        HStack(spacing: 4) {
            Text(title).tool(.strong, color).lineLimit(1)
            ToolGlyph(.chevronDown, side: ToolSize.chevron).foregroundStyle(ToolColor.muted)
        }
    }
}

/// One of a list of names, by id.
public struct ToolChoice: Identifiable, Equatable, Sendable {
    public let id, name: String
    /// What VoiceOver reads.
    let spoken: String

    public init(id: String, name: String, spoken: String? = nil) {
        self.id = id
        self.name = name
        self.spoken = spoken ?? name
    }
}

/// A menu of the system with the chosen one marked. Choosing that one again counts too.
///
/// `reach` is how much more room a finger gets above and below the label. A menu only opens inside its own frame.
public struct ToolMenu<Label: View>: View {
    private let reach: (top: CGFloat, bottom: CGFloat)
    private let title: String
    private let choices: [ToolChoice]
    private let chosen: String
    private let choose: (String) -> Void
    private let label: Label

    public init(
        _ title: String, choices: [ToolChoice], chosen: String, reach: (top: CGFloat, bottom: CGFloat) = (6, 6), choose: @escaping (String) -> Void,
        @ViewBuilder label: () -> Label
    ) {
        self.title = title
        self.reach = reach
        self.choices = choices
        self.chosen = chosen
        self.choose = choose
        self.label = label()
    }

    public var body: some View {
        Menu {
            ForEach(choices) { choice in
                Toggle(choice.name, isOn: Binding { choice.id == chosen } set: { _ in choose(choice.id) }).accessibilityLabel(choice.spoken)
            }
        } label: {
            label.padding(.top, reach.top).padding(.bottom, reach.bottom).contentShape(Rectangle())
        }
        .menuOrder(.fixed)
        .buttonStyle(.plain)
        .padding(.top, -reach.top)
        .padding(.bottom, -reach.bottom)
        .accessibilityLabel(title)
        .accessibilityValue(choices.first { $0.id == chosen }?.spoken ?? "")
    }
}

/// A name and a field with a line round it that opens a menu.
public struct ToolSelect: View {
    private let label, name, value: String
    private let choices: [ToolChoice]
    private let choose: (String) -> Void

    /// `name` is what VoiceOver reads for `label`.
    public init(label: String, name: String, choices: [ToolChoice], value: String, choose: @escaping (String) -> Void) {
        self.label = label
        self.name = name
        self.choices = choices
        self.value = value
        self.choose = choose
    }

    public var body: some View {
        HStack(spacing: 8) {
            Text(label).tool(.ui, .faint).accessibilityHidden(true)
            ToolMenu(name, choices: choices, chosen: value, choose: choose) {
                ToolMenuLabel(choices.first { $0.id == value }?.name ?? value)
                    .padding(.horizontal, 10)
                    .frame(minHeight: 32)
                    .overlay { RoundedRectangle(cornerRadius: ToolSize.control).strokeBorder(ToolColor.edge) }
            }
        }
        .fixedSize()
    }
}

/// The styles on one track with the chosen one as a raised pill. Its theme is a part of it: in the pill, or on a second row
/// of the same track where the track is as wide as a phone. A style with one theme shows no menu.
public struct ToolStyleTrack: View {
    public enum Form: Sendable { case line, rows }

    private let styles: [ToolChoice]
    private let chosen: String
    private let themes: [ToolChoice]
    private let theme: String
    private let form: Form
    private let fillsWidth: Bool
    private let label: String
    private let chooseStyle: (String) -> Void
    private let chooseTheme: (String) -> Void
    @State private var room: CGFloat = 0
    @Namespace private var pill
    @Environment(\.accessibilityReduceMotion) private var reducesMotion

    public init(
        styles: [ToolChoice], chosen: String, themes: [ToolChoice], theme: String, form: Form, fillsWidth: Bool = false,
        accessibilityLabel: String = "Style",
        chooseStyle: @escaping (String) -> Void, chooseTheme: @escaping (String) -> Void
    ) {
        self.styles = styles
        self.chosen = chosen
        self.themes = themes
        self.theme = theme
        self.form = form
        self.fillsWidth = fillsWidth || form == .rows
        label = accessibilityLabel
        self.chooseStyle = chooseStyle
        self.chooseTheme = chooseTheme
    }

    private var hasRow: Bool { form == .rows && themes.count > 1 }
    private var styleName: String { styles.first { $0.id == chosen }?.name ?? chosen }
    private var themeName: String { themes.first { $0.id == theme }?.name ?? theme }

    public var body: some View {
        VStack(spacing: 0) {
            // Also where all of them fit: what scrolls is one stop for the Tab key, with the arrow keys inside.
            ScrollViewReader { scroller in
                ScrollView(.horizontal, showsIndicators: false) {
                    AtLeast(width: fillsWidth ? room : 0) { row.padding(2) }
                        // The fingers' extra room has to lie inside of what scrolls.
                        .padding(.top, 6)
                        .padding(.bottom, hasRow ? 0 : 6)
                }
                .scrollBounceBehavior(.basedOnSize, axes: .horizontal)
                .onAppear { scroller.scrollTo(chosen) }
                .onChange(of: chosen) { withAnimation(reducesMotion ? nil : .default) { scroller.scrollTo(chosen) } }
            }
            .onGeometryChange(for: CGFloat.self) { $0.size.width } action: { room = $0 }
            .padding(.top, -6)
            .padding(.bottom, hasRow ? 0 : -6)
            .accessibilityElement(children: .contain)
            .accessibilityLabel(label)
            if hasRow { themeRow }
        }
        .background(ToolColor.fill, in: RoundedRectangle(cornerRadius: ToolSize.track))
        .animation(reducesMotion ? nil : .snappy(duration: 0.18), value: chosen)
    }

    private var row: some View {
        HStack(spacing: 0) {
            ForEach(styles) { style in
                face(style)
                    .frame(maxWidth: fillsWidth ? .infinity : nil)
                    .background {
                        if style.id == chosen {
                            RoundedRectangle(cornerRadius: ToolSize.control).fill(ToolColor.raised)
                                .shadow(color: .black.opacity(0.12), radius: 1.5, y: 1)
                                .matchedGeometryEffect(id: "pill", in: pill)
                        }
                    }
                    .id(style.id)
            }
        }
    }

    @ViewBuilder private func face(_ style: ToolChoice) -> some View {
        let isChosen = style.id == chosen, isMenu = isChosen && form == .line && themes.count > 1
        HStack(spacing: 0) {
            Button { chooseStyle(style.id) } label: {
                ZStack {
                    // Its place does not change with the weight.
                    Text(style.name).tool(.strong).hidden()
                    Text(style.name).tool(isChosen ? .strong : .ui, isChosen ? .text : .muted)
                }
                .fixedSize()
                .padding(.leading, 10)
                .padding(.trailing, isMenu ? 0 : 10)
                .frame(maxWidth: fillsWidth && !isMenu ? .infinity : nil, minHeight: 32)
                .contentShape(ToolReach(top: 6, bottom: hasRow ? 0 : 6))
            }
            .buttonStyle(.plain)
            .accessibilityAddTraits(isChosen ? .isSelected : [])
            if isMenu {
                ToolMenu("\(styleName) theme", choices: themes, chosen: theme, choose: chooseTheme) {
                    HStack(spacing: 4) {
                        Text("·").tool(.ui, .faint)
                        ToolMenuLabel(themeName, color: .muted)
                    }
                    .fixedSize()
                    .padding(.leading, 4)
                    .padding(.trailing, 10)
                    .frame(minHeight: 32)
                }
            }
        }
    }

    private var themeRow: some View {
        ToolMenu("\(styleName) theme", choices: themes, chosen: theme, reach: (0, 10), choose: chooseTheme) {
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 8) {
                    Text("\(styleName) theme").tool(.ui, .muted).lineLimit(1).frame(maxWidth: .infinity, alignment: .leading)
                    ToolMenuLabel(themeName)
                }
                // With large text the name stands alone under its style. VoiceOver still reads what it is.
                ToolMenuLabel(themeName).frame(maxWidth: .infinity, alignment: .leading)
            }
            .padding(.horizontal, 12)
            .padding(.bottom, 2)
            .frame(minHeight: 34)
        }
    }
}

/// As wide as its content needs, and never less than `width`.
private struct AtLeast: Layout {
    let width: CGFloat

    private func size(_ content: Subviews) -> CGSize {
        let own = content[0].sizeThatFits(.unspecified)
        return CGSize(width: max(width, own.width), height: own.height)
    }

    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize { size(subviews) }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(size(subviews)))
    }
}

/// Words in a row with a mark under the current one.
public struct ToolTabs: View {
    private let tabs: [ToolChoice]
    private let current: String
    private let open: (String) -> Void

    public init(_ tabs: [ToolChoice], current: String, open: @escaping (String) -> Void) {
        self.tabs = tabs
        self.current = current
        self.open = open
    }

    public var body: some View {
        HStack(spacing: 20) {
            ForEach(tabs) { tab in
                let isCurrent = tab.id == current
                Button { open(tab.id) } label: {
                    ZStack {
                        Text(tab.name).tool(.strong).hidden()
                        Text(tab.name).tool(isCurrent ? .strong : .ui, isCurrent ? .text : .muted)
                    }
                    .fixedSize()
                    .frame(minHeight: ToolSize.touch)
                    .overlay(alignment: .bottom) { if isCurrent { Rectangle().fill(ToolColor.text).frame(height: 2) } }
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
                .accessibilityAddTraits(isCurrent ? .isSelected : [])
            }
        }
    }
}

/// The field the component list is searched with.
public struct ToolSearchField: View {
    @Binding private var text: String
    private let prompt: String
    @FocusState private var isFocused: Bool

    public init(text: Binding<String>, prompt: String) {
        _text = text
        self.prompt = prompt
    }

    public var body: some View {
        HStack(spacing: 8) {
            ToolGlyph(.search).foregroundStyle(ToolColor.faint)
            TextField(prompt, text: $text, prompt: Text(prompt).foregroundStyle(ToolColor.faint))
                .tool(.ui)
                .textFieldStyle(.plain)
                .autocorrectionDisabled()
                .submitLabel(.search)
                .focused($isFocused)
                .accessibilityLabel(prompt)
                .onKeyPress(.escape) {
                    guard !text.isEmpty else { return .ignored }
                    text = ""
                    return .handled
                }
            if !text.isEmpty {
                Button {
                    text = ""
                    isFocused = true
                } label: {
                    ToolGlyph(.close, side: 14).foregroundStyle(ToolColor.muted).frame(width: ToolSize.touch, height: 36).contentShape(ToolReach(4))
                }
                .buttonStyle(.plain)
                .accessibilityLabel("Clear")
                .padding(.trailing, -12)
            }
        }
        .padding(.horizontal, 12)
        .frame(minHeight: 36)
        .overlay {
            let shape = RoundedRectangle(cornerRadius: ToolSize.control)
            if isFocused { shape.inset(by: -2).strokeBorder(ToolColor.focus, lineWidth: 2) } else { shape.strokeBorder(ToolColor.edge) }
        }
        .contentShape(ToolReach(4))
        .onTapGesture { isFocused = true }
    }
}
