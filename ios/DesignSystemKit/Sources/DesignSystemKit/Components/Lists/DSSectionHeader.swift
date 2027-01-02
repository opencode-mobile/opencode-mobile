import SwiftUI

/// The title above a section, with an optional action.
public struct DSSectionHeader: View {
    public enum Action: String, CaseIterable, Sendable { case none, link }
    /// `quiet` is for a name, such as that of a folder.
    public enum Emphasis: String, CaseIterable, Sendable { case `default`, quiet }
    /// `none` is for a place that has the margin already.
    public enum Inset: String, CaseIterable, Sendable { case page, none }
    private enum Rule: String, CaseIterable { case none, below, above }
    private enum Band: String, CaseIterable { case none, sunken }

    let title: String
    private let emphasis: Emphasis
    private let inset: Inset
    private let value: String?
    private let detail: String?
    private let maxLines: Int?
    private let titleCut: DSCut
    private let spoken: String?
    private let onPress: (() -> Void)?
    private let action: Action
    private let actionContent: String
    private let actionIsButton, titleIsHeading: Bool
    private let onAction: () -> Void
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsScreenMargin) private var margin
    @DSTextScale private var lineHeight

    public init(_ title: String) {
        self.init(title, action: .none, actionContent: "") {}
    }

    /// - Parameters:
    ///   - value: What the section shows now, after the title. A press on the title changes it.
    ///   - detail: A short text at the end, such as a count.
    ///   - accessibilityLabel: Read in place of the title, the value and the detail.
    ///   - actionContent: The link's label.
    ///   - actionIsButton: Whether the link is read as a button, for one that does something here and opens nothing.
    ///   - titleIsHeading: Whether the title is a heading for a screen reader.
    ///   - pressable: What a press on the title does.
    public init(
        _ title: String, emphasis: Emphasis = .default, inset: Inset = .page, value: String? = nil, detail: String? = nil, maxLines: Int? = nil,
        titleCut: DSCut = .end, accessibilityLabel: String? = nil, action: Action = .none, actionContent: String = "", actionIsButton: Bool = false, titleIsHeading: Bool = true, pressable: (() -> Void)? = nil,
        onAction: @escaping () -> Void = {}
    ) {
        self.title = title
        self.emphasis = emphasis
        self.inset = inset
        self.value = value
        self.detail = detail
        self.maxLines = maxLines
        self.titleCut = titleCut
        spoken = accessibilityLabel
        onPress = pressable
        self.action = action
        self.actionContent = actionContent
        self.actionIsButton = actionIsButton
        self.titleIsHeading = titleIsHeading
        self.onAction = onAction
    }

    public var body: some View {
        let style = theme.component("sectionHeader")
        let rule = style.option("rule", as: Rule.self)
        let isBand = style.option("band", as: Band.self) == .sunken
        // A band runs to the edges of the page, while its words stay where they are.
        let reach = isBand ? margin ?? 0 : 0
        VStack(spacing: 0) {
            if rule == .above { DSDivider() }
            row(style)
                .padding(.top, style.between("padTop") ?? (isBand || rule == .above ? theme.space.sm : theme.space.xs))
                .padding(.bottom, isBand || rule == .below ? theme.space.sm : theme.space.xs)
                .padding(.horizontal, (inset == .page ? style.space("padX") : 0) + reach)
            if rule == .below { DSDivider() }
        }
        .background { if isBand { theme.grounds.colors.surfaceSunken.accessibilityHidden(true) } }
        .padding(.horizontal, -reach)
        .dsDimsWhenDisabled()
    }

    private func text(_ style: DSComponentStyle) -> DSTextStyle {
        emphasis == .quiet ? style.text("quietText") : style.betweenText("words")?.style ?? style.text("text")
    }

    @ViewBuilder private func row(_ style: DSComponentStyle) -> some View {
        if maxLines == 1 {
            // Nothing wraps, so title and detail share the line.
            HStack(alignment: .firstTextBaseline, spacing: style.space("gap")) {
                heading(style).frame(maxWidth: .infinity, alignment: .leading)
                if let detail { note(detail, style) }
                if action == .link { link(style) }
            }
        } else {
            DSRowParts(space: theme.space, least: 0) {
                heading(style)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .layoutValue(key: DSRowPart.self, value: .text)
                DSLongestWord(title, text(style)).layoutValue(key: DSRowPart.self, value: .word)
                if action == .link || detail != nil {
                    HStack(alignment: .firstTextBaseline, spacing: style.space("gap")) {
                        if let detail { note(detail, style) }
                        if action == .link { link(style) }
                    }
                    .layoutValue(key: DSHasLabel.self, value: action == .link)
                    .layoutValue(key: DSRowPart.self, value: .control)
                }
            }
        }
    }

    @ViewBuilder private func heading(_ style: DSComponentStyle) -> some View {
        if let onPress {
            let radius = style.between("ringRadius") ?? theme.shape.sm
            Button(action: onPress) { words(style) }
                .buttonStyle(DSPressableStyle(box: DSBox(.plain(style.color("color")), radius: radius), look: DSPressLook(move: style.animation("press", or: nil))))
                .dsHooksFocus(radius: radius, activate: onPress)
                .modifier(DSOwnLabel(label: spoken))
                .accessibilityAddTraits(titleIsHeading ? .isHeader : [])
        } else {
            words(style).modifier(DSOwnLabel(label: spoken)).accessibilityAddTraits(titleIsHeading ? .isHeader : [])
        }
    }

    private func words(_ style: DSComponentStyle) -> some View {
        let text = text(style), growth = style.option("trackingGrows") == "true" ? lineHeight(text) / text.lineHeight : 1
        let tracking = emphasis == .quiet ? nil : style.between("tracking").map { $0 * growth }
        return Group {
            if let value {
                Text("\(run(text.case == .upper ? title.uppercased() : title, tracking))\(run(" · ", tracking))\(run(value, tracking).foregroundStyle(theme.colors.accentText))")
                    .dsTextStyle(text.asWritten)
                    .accessibilityLabel("\(title), \(value)")
            } else if let tracking {
                run(title, tracking).dsTextStyle(text)
            } else {
                DSWords(title, text)
            }
        }
        .lineLimit(maxLines)
        .truncationMode(titleCut.mode)
        .dsTitleInk(text)
        .foregroundStyle(style.color("color"))
    }

    /// `tracking` is in units.
    private func run(_ words: String, _ tracking: CGFloat?) -> Text {
        let text = Text(verbatim: words)
        return if let tracking { text.tracking(tracking) } else { text }
    }

    private func note(_ detail: String, _ style: DSComponentStyle) -> some View {
        DSWords(detail, style.text("quietText")).monospacedDigit().lineLimit(maxLines).foregroundStyle(style.color("detailColor")).accessibilityHidden(spoken != nil)
    }

    private func link(_ style: DSComponentStyle) -> some View {
        var link = DSLink(actionContent, role: actionIsButton ? .button : .link, action: onAction)
        if style.option("actionText") == "quiet" { link.words = style.text("quietText").weighing(500) }
        link.isSystem = style.option("actionPress") == "system"
        return link.layoutValue(key: DSHasLabel.self, value: true)
    }
}
