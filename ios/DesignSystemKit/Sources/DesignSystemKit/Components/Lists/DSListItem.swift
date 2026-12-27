import SwiftUI

public enum DSListItemLines: String, CaseIterable, Sendable { case one, two, three }
public enum DSListItemLeading: String, CaseIterable, Sendable { case none, icon, avatar, control }
private enum DSListItemIconContainer: String, CaseIterable { case none, tonal, outline }
public enum DSListItemTrailing: String, CaseIterable, Sendable { case none, chevron, value, control, badge }

/// One row with a title and optional leading and trailing content.
///
/// The leading and trailing words say what the slots hold; the content comes from the caller, except
/// for the chevron. `avatar` and `badge` hold anything that only shows something and add nothing of
/// their own, so an Image, a coloured Icon or a Tag goes there. A leading picture becomes a thumbnail.
/// A row with an action is a button. A row that holds a control is not: its action
/// runs for a press beside the control and should do what the control does, and VoiceOver reads the
/// row's text as the control's label. With `controlIsSeparate` the row and the control do different
/// things, such as a track and its More button: each is a button of its own, and the control keeps its label.
/// Two Icons in the `avatar` place stand beside each other.
public struct DSListItem<LeadingContent: View, TrailingContent: View>: View {
    public typealias Lines = DSListItemLines
    public typealias Leading = DSListItemLeading
    public typealias Trailing = DSListItemTrailing

    private let title: String
    private let titleIcon: DSGlyph?
    private let titleIconLabel: String?
    private let subtitle: String?
    private let lines: Lines
    private let leading: Leading
    private let trailing: Trailing
    private let controlIsSeparate: Bool
    private let isMarkedSelected: Bool
    private let action: (() -> Void)?
    private let leadingContent: LeadingContent
    private let trailingContent: TrailingContent
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.dsSheetMargin) private var sheetMargin
    @Environment(\.dsPaneIsAlone) private var paneIsAlone
    @Environment(\.dsRowIsFlush) private var isFlush

    /// `isSelected` shows in the first pane of a Split Pane only while the second one is beside it.
    /// `titleIcon` marks the title, such as a checked account; its label is read after the title.
    public init(
        _ title: String,
        titleIcon: DSGlyph? = nil,
        titleIconLabel: String? = nil,
        subtitle: String? = nil,
        lines: Lines = .one,
        leading: Leading = .none,
        trailing: Trailing = .none,
        controlIsSeparate: Bool = false,
        isSelected: Bool = false,
        action: (() -> Void)? = nil,
        @ViewBuilder leadingContent: () -> LeadingContent = { EmptyView() },
        @ViewBuilder trailingContent: () -> TrailingContent = { EmptyView() }
    ) {
        self.title = title
        self.titleIcon = titleIcon
        self.titleIconLabel = titleIconLabel
        self.subtitle = subtitle
        self.lines = lines
        self.leading = leading
        self.trailing = trailing
        self.controlIsSeparate = controlIsSeparate
        isMarkedSelected = isSelected
        self.action = action
        self.leadingContent = leadingContent()
        self.trailingContent = trailingContent()
    }

    public var body: some View {
        let style = theme.component("listItem")
        // Straight in a sheet, a row's text lines up with the sheet's title.
        let sheetOutset = groupCorner == nil && !isFlush ? min(sheetMargin, style.space("padX")) : 0
        shaped(style)
            .padding(.horizontal, -(sheetOutset + insets.outset))
            .preference(key: DSRowReach.self, value: sheetOutset + insets.outset)
    }

    @ViewBuilder private func shaped(_ style: DSComponentStyle) -> some View {
        let chrome = chrome(style)
        if holdsControl {
            row(style, chrome)
                .foregroundStyle(chrome.fill.content)
                .background { pressArea(chrome) }
                .dsDimsWhenDisabled()
                .accessibilityElement(children: .contain)
        } else if let action {
            Button(action: action) { row(style, chrome) }
                .buttonStyle(DSRowButtonStyle(chrome: chrome))
                .accessibilityAddTraits(isSelected ? .isSelected : [])
        } else {
            row(style, chrome)
                .modifier(DSRowChromeModifier(chrome: chrome, isPressed: false))
                .dsDimsWhenDisabled()
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
        }
    }

    private var isSelected: Bool { isMarkedSelected && !paneIsAlone }
    private var insets: DSRowInsets { isFlush ? DSRowInsets(content: 0, outset: 0) : DSRowInsets(theme, hasEdges: groupHasEdges) }
    private var holdsControl: Bool { leading == .control || trailing == .control }
    private var shownSubtitle: String? { lines == .one ? nil : subtitle }

    private func chrome(_ style: DSComponentStyle) -> DSRowChrome {
        let selection = isSelected ? style.option("selected", as: DSRowChrome.Selection.self) : nil
        return DSRowChrome(
            fill: selection == .tonal ? theme.fill(.tonal, tone: .accent) : theme.fill(.ghost),
            selection: selection,
            radius: style.radius("selectedRadius")
        )
    }

    private func row(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        let quiet = chrome.selection == .tonal ? chrome.fill.content : theme.colors.textMuted
        return HStack(alignment: lines == .three ? .top : .center, spacing: theme.space.md) {
            switch leading {
            case .none: EmptyView()
            // Beside a control, a press on the picture belongs to the area behind the row.
            case .icon:
                icon(style.option("iconContainer", as: DSListItemIconContainer.self), chrome, quiet).allowsHitTesting(!holdsControl)
            case .avatar: slot(leadingContent, chrome.fill.content, gap: theme.space.xs).environment(\.dsLeadsRow, true).allowsHitTesting(!holdsControl)
            case .control: slot(leadingContent, quiet, namesControl: !controlIsSeparate).environment(\.dsLeadsRow, true)
            }
            if trailing == .control {
                DSRowTextAndControl(space: theme.space, isTop: lines == .three) {
                    text(style, chrome, quiet)
                    control(quiet).environment(\.dsEndsRow, true)
                }
            } else {
                text(style, chrome, quiet)
            }
            switch trailing {
            case .none, .control: EmptyView()
            case .chevron: slot(DSIcon(.chevronRight, size: .small), quiet)
            case .value: slot(trailingContent.dsTextStyle(style.text("subtitleText")).lineLimit(titleLimit), quiet)
            case .badge: slot(trailingContent, quiet)
            }
        }
        .padding(.horizontal, insets.content)
        .padding(.vertical, style.space("padY"))
        .frame(maxWidth: .infinity, minHeight: max(style.size("minHeight"), theme.size.touch), alignment: .leading)
    }

    @ViewBuilder private func icon(_ container: DSListItemIconContainer, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        switch container {
        case .none: slot(leadingContent, quiet)
        case .tonal, .outline:
            slot(leadingContent, chrome.fill.content)
                .dsIconFrame(theme.size.controlMd)
                .background {
                    if container == .tonal {
                        Circle().fill(theme.colors.surfaceSunken)
                    } else {
                        Circle().strokeBorder(theme.colors.border, lineWidth: theme.stroke.hairline)
                    }
                }
        }
    }

    private func text(_ style: DSComponentStyle, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            HStack(spacing: theme.space.xs) {
                Text(title)
                    .dsTextStyle(style.text("titleText"))
                    .lineLimit(titleLimit)
                    .foregroundStyle(chrome.selection == .text ? theme.colors.accentText : chrome.fill.content)
                // The title is cut short before it.
                if let titleIcon { DSIcon(titleIcon, size: .small, tone: .accent, fill: .solid, accessibilityLabel: titleIconLabel).fixedSize() }
            }
            if let shownSubtitle {
                Text(shownSubtitle)
                    .dsTextStyle(style.text("subtitleText"))
                    .lineLimit(dynamicTypeSize.isAccessibilitySize ? nil : lines == .three ? 2 : 1)
                    .foregroundStyle(quiet)
            }
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        // A press here belongs to the area behind the row, and the control or that area already says these words.
        .allowsHitTesting(!holdsControl)
        .accessibilityHidden(holdsControl && (!controlIsSeparate || action != nil))
    }

    /// At the accessibility text sizes one line would hide most of the words.
    private var titleLimit: Int? { dynamicTypeSize.isAccessibilitySize ? nil : 1 }

    @ViewBuilder private func slot(_ content: some View, _ color: Color, namesControl: Bool = false, gap: CGFloat? = nil) -> some View {
        let tinted = HStack(spacing: gap ?? theme.space.sm) { content }.foregroundStyle(color).environment(\.dsContentColor, color)
        if namesControl {
            tinted.accessibilityLabel(spokenText)
        } else {
            tinted
        }
    }

    /// Not in a stack, so the row can tell a Button with a label.
    @ViewBuilder private func control(_ color: Color) -> some View {
        let tinted = trailingContent.foregroundStyle(color).environment(\.dsContentColor, color)
        if controlIsSeparate { tinted } else { tinted.accessibilityLabel(spokenText) }
    }

    private var spokenText: String { [title, titleIcon == nil ? nil : titleIconLabel, shownSubtitle].compactMap(\.self).joined(separator: ", ") }

    @ViewBuilder private func pressArea(_ chrome: DSRowChrome) -> some View {
        if let action {
            Button(action: action) { Color.clear }
                .buttonStyle(DSRowButtonStyle(chrome: chrome))
                .accessibilityLabel(spokenText)
                .accessibilityAddTraits(isSelected ? .isSelected : [])
                .accessibilityHidden(!controlIsSeparate)
        } else {
            Color.clear.modifier(DSRowChromeModifier(chrome: chrome, isPressed: false))
        }
    }
}

/// How far a row's fill reaches past the row on both sides, for what draws round the whole of it.
struct DSRowReach: PreferenceKey {
    static var defaultValue: CGFloat { 0 }
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

/// What a row draws around its content.
struct DSRowChrome {
    enum Selection: String, CaseIterable { case tonal, bar, outline, text }

    let fill: DSFillStyle
    let selection: Selection?
    /// The corners of a row on the page or in a plain group.
    let radius: CGFloat
}

/// The shared box and press drawing, cut to the row's own corners. A group does not clip its rows, so
/// a focus ring stays whole.
private struct DSRowChromeModifier: ViewModifier {
    let chrome: DSRowChrome
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGroupHasEdges) private var groupHasEdges

    func body(content: Content) -> some View {
        if !groupHasEdges {
            // The box has the corners itself, so they cut only the fill and never the content.
            content
                .overlay { marker.mask { corners }.allowsHitTesting(false) }
                .modifier(DSBoxModifier(box: DSBox(chrome.fill, radius: chrome.radius), isPressed: isPressed))
        } else {
            content
                .overlay { marker.allowsHitTesting(false) }
                .modifier(DSBoxModifier(box: DSBox(chrome.fill, radius: 0), isPressed: isPressed))
                .mask { corners }
        }
    }

    private var corners: some View { DSRowCornerReader(freeRadius: chrome.radius) { shape($0) } }

    @ViewBuilder private var marker: some View {
        switch chrome.selection {
        case .bar:
            Rectangle()
                .fill(theme.colors.accentText)
                .frame(width: theme.stroke.thick * 2)
                .frame(maxWidth: .infinity, alignment: .leading)
        case .outline:
            DSRowCornerReader(freeRadius: chrome.radius) { shape($0).strokeBorder(theme.colors.accentText, lineWidth: theme.stroke.thick) }
        case .tonal, .text, nil: EmptyView()
        }
    }

    private func shape(_ corners: RectangleCornerRadii) -> UnevenRoundedRectangle {
        UnevenRoundedRectangle(cornerRadii: corners, style: .continuous)
    }
}

/// `dsPressable` for a row, whose corners can differ.
private struct DSRowButtonStyle: ButtonStyle {
    let chrome: DSRowChrome

    func makeBody(configuration: Configuration) -> some View {
        DSPressPhase(isPressed: configuration.isPressed) { DSRowButtonBody(chrome: chrome, label: configuration.label, isPressed: $0) }
    }
}

private struct DSRowButtonBody<Label: View>: View {
    let chrome: DSRowChrome
    let label: Label
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        label
            .modifier(DSRowChromeModifier(chrome: chrome, isPressed: isPressed))
            .overlay {
                DSRowCornerReader(freeRadius: chrome.radius) { corners in
                    Color.clear.dsFocusRing(radius: max(corners.topLeading, corners.bottomLeading), isFocused: isFocused)
                }
                .allowsHitTesting(false)
            }
            .dsDimsWhenDisabled()
            .contentShape(Rectangle())
            .focusEffectDisabled()
            .animation(theme.motion.animation(.quick), value: isPressed)
    }
}

/// A row's text with the control after it. A Button with a label keeps it on one line and goes below the text when
/// the text would get too narrow.
struct DSRowTextAndControl: Layout {
    /// The least width of the text beside a Button.
    static let words: CGFloat = 96

    let space: DSScale<DSSpaceStep, CGFloat>
    let isTop: Bool

    private struct Plan {
        var text: CGRect
        var controls: [CGRect]
        var height: CGFloat
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        let controls = subviews.dropFirst()
        func fitted(_ room: CGFloat) -> [CGSize] {
            controls.map {
                let natural = $0.sizeThatFits(.unspecified)
                return natural.width <= room + 0.01 ? natural : $0.sizeThatFits(ProposedViewSize(width: room, height: nil))
            }
        }
        func line(_ sizes: [CGSize]) -> CGFloat { sizes.map(\.width).reduce(0, +) + space.sm * CGFloat(max(0, sizes.count - 1)) }
        let hasButton = controls.contains { $0[DSHasLabel.self] }
        let natural = controls.map { $0.sizeThatFits(.unspecified) }
        let isBelow = hasButton && width - line(natural) - space.md < Self.words - 0.01
        let sizes = isBelow ? fitted(width) : fitted(max(0, width - space.md))
        let end = controls.isEmpty ? 0 : line(sizes) + space.md
        let room = isBelow ? width : max(0, width - end)
        let text = subviews.first?.sizeThatFits(ProposedViewSize(width: room, height: nil)).height ?? 0
        let tallest = sizes.map(\.height).max() ?? 0
        let height = isBelow ? text + space.sm + tallest : max(text, tallest)
        var x = isBelow ? 0 : room + space.md
        let frames = sizes.map { size in
            defer { x += size.width + space.sm }
            let y = isBelow ? text + space.sm + (tallest - size.height) / 2 : isTop ? 0 : (height - size.height) / 2
            return CGRect(origin: CGPoint(x: x, y: y), size: size)
        }
        return Plan(text: CGRect(x: 0, y: isBelow || isTop ? 0 : (height - text) / 2, width: room, height: text), controls: frames, height: height)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let ideal = subviews.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + space.md + space.sm * CGFloat(max(0, subviews.count - 2))
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? ideal
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width)
        for (view, frame) in zip(subviews, [plan.text] + plan.controls) {
            view.place(at: CGPoint(x: bounds.minX + frame.minX, y: bounds.minY + frame.minY), proposal: ProposedViewSize(frame.size))
        }
    }
}
