import SwiftUI

/// A card that is one of several choices. The caller keeps the choice and passes `isSelected`.
public struct DSSelectableCard: View {
    private enum Selected: String, CaseIterable { case outline, fill, check, wash }
    private enum Mark: String, CaseIterable { case auto, check, radio }

    private let title: String
    private let text: String?
    private let glyph: DSGlyph?
    private let isSelected: Bool
    private let titleMaxLines: Int?
    private let bodyMaxLines: Int?
    private let spoken: String?
    private let checkLabel: String?
    private let look: DSSelectableCardLook?
    private let preview: AnyView?
    private let tag: AnyView?
    private let action: () -> Void
    /// Counts what the person changed.
    @State private var changes = 0
    /// When it was last tapped. The caller keeps the choice, so what changes right after that is the person's.
    @State private var tapped: ContinuousClock.Instant?
    @Environment(\.dsTheme) private var theme

    /// `preview` is a picture of what the choice looks like, under the words or after them as the style says. `tag` is a small Tag beside the
    /// title, or under it when both do not fit, and `tagContent` takes its place. `accessibilityLabel` takes the place of all words.
    /// `checkAccessibilityLabel` is read for the check mark, for an app that says more than the selected trait does.
    public init<Preview: View, TagContent: View>(
        _ title: String, body: String? = nil, glyph: DSGlyph? = nil, tag: String? = nil, tagTone: DSTag.Tone = .neutral, titleMaxLines: Int? = nil,
        bodyMaxLines: Int? = nil, isSelected: Bool, look: DSSelectableCardLook? = nil, accessibilityLabel: String? = nil, checkAccessibilityLabel: String? = nil,
        action: @escaping () -> Void, @ViewBuilder preview: () -> Preview = { EmptyView() }, @ViewBuilder tagContent: () -> TagContent = { EmptyView() }
    ) {
        self.titleMaxLines = titleMaxLines
        self.bodyMaxLines = bodyMaxLines
        spoken = accessibilityLabel
        checkLabel = checkAccessibilityLabel
        self.look = look
        self.preview = dsSlot(preview())
        // Never cut: the title gives way.
        self.tag = dsSlot(tagContent()) ?? tag.map { AnyView(DSTag($0, tone: tagTone, size: .small, maxLines: 1).fixedSize()) }
        self.title = title
        text = body
        self.glyph = glyph
        self.isSelected = isSelected
        self.action = action
    }

    public var body: some View {
        let style = theme.component("selectableCard", look: look)
        let selected = style.option("selected", as: Selected.self), mark = style.option("mark", as: Mark.self)
        let box = box(style, selected), isSystem = style.option("press") == "system"
        Button(action: tap) {
            Group { if mark == .auto, preview == nil, tag == nil { plain(style, selected) } else { arranged(style, selected, mark) } }
                .padding(style.space("pad"))
                .frame(maxWidth: mark == .auto ? nil : .infinity, minHeight: style.between("minHeight") ?? theme.size.touch, alignment: mark == .auto ? .center : .leading)
                .modifier(SystemFrame(box: isSystem ? box : nil))
        }
        .modifier(CardButton(
            box: isSystem ? nil : box, press: DSPressLook(move: style.animation("press", or: nil)), disabledOpacity: style.between("disabled")
        ))
        .dsHooksFocus(radius: box.radius, activate: tap)
        // With a mark the words make room for it, and would slide.
        .animation(mark == .auto ? theme.motion.animation(.quick) : nil, value: isSelected)
        .onChange(of: isSelected) {
            if let tapped, tapped.duration(to: .now) < .seconds(1) { changes += 1 }
            tapped = nil
        }
        .dsTicks("selectableCard", changes)
        .modifier(OwnWords(label: spoken))
        .accessibilityAddTraits(isSelected ? [.isButton, .isSelected] : .isButton)
    }

    private func tap() {
        tapped = .now
        action()
    }

    private func plain(_ style: DSComponentStyle, _ selected: Selected) -> some View {
        DSRowParts(space: theme.space, lead: .firstLine) {
            if let glyph { icon(glyph).layoutValue(key: DSRowPart.self, value: .leading) }
            words(style, selected).layoutValue(key: DSRowPart.self, value: .text)
            DSLongestWord([(title, style.text("titleText"))] + (text.map { [($0.dsBreakingAddresses, style.text("bodyText"))] } ?? []))
                .layoutValue(key: DSRowPart.self, value: .word)
            if selected == .check { SelectionMark(isSelected: isSelected, line: style.stroke("selectedStroke")) }
        }
    }

    /// With a mark, a preview or a tag: words and marks in the middle of the height.
    @ViewBuilder private func arranged(_ style: DSComponentStyle, _ selected: Selected, _ mark: Mark) -> some View {
        let isBelow = style.option("previewPlace") == "below"
        let row = HStack(spacing: style.space("gap")) {
            if mark == .radio { RadioMark(isSelected: isSelected, isFaint: style.option("ringColor") == "glyphFaint") }
            if let glyph { DSIcon(glyph).accessibilityHidden(true) }
            words(style, selected)
            if mark == .check, isSelected { DSIcon(.check, tone: .accent, accessibilityLabel: checkLabel).sized(style.between("check")) }
            if mark == .auto, selected == .check { SelectionMark(isSelected: isSelected, line: style.stroke("selectedStroke")) }
            if let preview, !isBelow { preview }
        }
        if let preview, isBelow {
            VStack(alignment: .leading, spacing: style.between("previewGap") ?? theme.space.md) {
                row
                preview
            }
        } else {
            row
        }
    }

    private func words(_ style: DSComponentStyle, _ selected: Selected) -> some View {
        VStack(alignment: .leading, spacing: theme.space.xxs) {
            titled(style)
            if let text {
                DSText(
                    text.dsBreakingAddresses, role: DSTextRole(rawValue: style.option("bodyText")) ?? .body,
                    tone: selected == .fill && isSelected ? .default : style.option("bodyColor") == "textSubtle" ? .subtle : .muted
                )
                .lineLimit(bodyMaxLines)
                .accessibilityLabel(text)
            }
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    @ViewBuilder private func titled(_ style: DSComponentStyle) -> some View {
        let words = DSText(title, role: DSTextRole(rawValue: style.option("titleText")) ?? .heading).lineLimit(titleMaxLines)
        if let tag {
            ViewThatFits(in: .horizontal) {
                HStack(spacing: 6) {
                    words.fixedSize()
                    tag
                }
                VStack(alignment: .leading, spacing: style.space("tagGap")) {
                    words
                    tag
                }
            }
        } else {
            words
        }
    }

    /// Centred on the title's first line.
    private func icon(_ glyph: DSGlyph) -> some View {
        ZStack {
            Text(verbatim: "0").dsTextStyle(theme.type.heading).hidden()
            DSIcon(glyph)
        }
        .accessibilityHidden(true)
    }

    private func box(_ style: DSComponentStyle, _ look: Selected) -> DSBox {
        let stroke = style.stroke("stroke")
        var fill = theme.grounds.fill(.surface, stroke: stroke)
        if isSelected, look != .check {
            if look == .fill { fill = theme.fill(.tonal, tone: .accent, stroke: stroke) }
            if look == .wash { fill.background = theme.colors.accentSoft }
            let ring = style.stroke("selectedStroke")
            if ring > 0 {
                fill.border = theme.marks.accentText
                fill.borderWidth = ring
            }
        }
        return DSBox(fill, radius: style.radius("radius"), elevation: style.elevation("elevation")).filledExactly
    }
}

/// The caller's words in place of everything inside. A button joins its own words already, and joining them again adds an action.
private struct OwnWords: ViewModifier {
    let label: String?

    func body(content: Content) -> some View { if let label { content.accessibilityElement(children: .ignore).accessibilityLabel(label) } else { content } }
}

/// The box of a card in the platform's own button, which has to hold it to fade it.
private struct SystemFrame: ViewModifier {
    let box: DSBox?

    func body(content: Content) -> some View { if let box { content.dsBox(box).dsInSystemButton(radius: box.radius) } else { content } }
}

private struct CardButton: ViewModifier {
    /// Nil for the platform's own button.
    let box: DSBox?
    let press: DSPressLook
    let disabledOpacity: CGFloat?

    func body(content: Content) -> some View {
        if let box { content.buttonStyle(DSPressableStyle(box: box, look: press, disabledOpacity: disabledOpacity, fadesInParts: true)) } else { content.buttonStyle(.plain) }
    }
}

/// `mark: radio`: a ring on every card, with a dot half as wide on the chosen one.
private struct RadioMark: View {
    let isSelected: Bool
    let isFaint: Bool
    @Environment(\.dsTheme) private var theme
    @DSIconScale private var scale

    var body: some View {
        let side = theme.size.iconMd * scale
        ZStack {
            Circle().strokeBorder(isSelected ? theme.marks.accentText : isFaint ? theme.colors[.glyphFaint] : theme.colors.borderControl, lineWidth: theme.stroke.thick)
            if isSelected { Circle().fill(theme.marks.accentText).frame(width: side / 2, height: side / 2) }
        }
        .frame(width: side, height: side)
        .accessibilityHidden(true)
    }
}

/// The ring that fills and gets a check mark once its card is chosen.
private struct SelectionMark: View {
    let isSelected: Bool
    let line: CGFloat
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let side = theme.size.iconMd + theme.space.sm
        DSIcon(.check, size: .small)
            .opacity(isSelected ? 1 : 0)
            .dsIconFrame(side)
            .dsBox(DSBox(fill, radius: theme.shape.full))
            .accessibilityHidden(true)
    }

    private var fill: DSFillStyle {
        DSFillStyle(
            background: isSelected ? theme.colors.accent : nil,
            content: isSelected ? theme.colors.onAccent : theme.colors.text,
            border: line > 0 ? (isSelected ? theme.colors.accent : theme.colors.borderControl) : nil,
            borderWidth: line
        )
    }
}
