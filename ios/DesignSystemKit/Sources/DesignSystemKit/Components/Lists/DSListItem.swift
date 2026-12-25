import SwiftUI

public enum DSListItemLines: String, CaseIterable, Sendable { case one, two, three }
public enum DSListItemLeading: String, CaseIterable, Sendable { case none, icon, avatar, control }
public enum DSListItemTrailing: String, CaseIterable, Sendable { case none, chevron, value, control, badge }

/// One row with a title and optional leading and trailing content.
///
/// The leading and trailing words say what the slots hold; the content comes from the caller, except
/// for the chevron. A row with an action is a button. A row that holds a control is not: its action
/// runs for a press beside the control and should do what the control does, and VoiceOver reads the
/// row's text as the control's label.
public struct DSListItem<LeadingContent: View, TrailingContent: View>: View {
    public typealias Lines = DSListItemLines
    public typealias Leading = DSListItemLeading
    public typealias Trailing = DSListItemTrailing

    private let title: String
    private let subtitle: String?
    private let lines: Lines
    private let leading: Leading
    private let trailing: Trailing
    private let isSelected: Bool
    private let action: (() -> Void)?
    private let leadingContent: LeadingContent
    private let trailingContent: TrailingContent
    @Environment(\.dsTheme) private var theme
    @Environment(\.dynamicTypeSize) private var dynamicTypeSize
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsSheetMargin) private var sheetMargin

    public init(
        _ title: String,
        subtitle: String? = nil,
        lines: Lines = .one,
        leading: Leading = .none,
        trailing: Trailing = .none,
        isSelected: Bool = false,
        action: (() -> Void)? = nil,
        @ViewBuilder leadingContent: () -> LeadingContent = { EmptyView() },
        @ViewBuilder trailingContent: () -> TrailingContent = { EmptyView() }
    ) {
        self.title = title
        self.subtitle = subtitle
        self.lines = lines
        self.leading = leading
        self.trailing = trailing
        self.isSelected = isSelected
        self.action = action
        self.leadingContent = leadingContent()
        self.trailingContent = trailingContent()
    }

    public var body: some View {
        let style = theme.component("listItem")
        shaped(style)
            // Straight in a sheet, a row's text lines up with the sheet's title.
            .padding(.horizontal, groupCorner == nil ? -min(sheetMargin, style.space("padX")) : 0)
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

    private var holdsControl: Bool { leading == .control || trailing == .control }
    private var shownSubtitle: String? { lines == .one ? nil : subtitle }

    private func chrome(_ style: DSComponentStyle) -> DSRowChrome {
        let selection = isSelected ? style.option("selected", as: DSRowChrome.Selection.self) : nil
        return DSRowChrome(
            fill: selection == .tonal ? theme.fill(.tonal, tone: .accent) : theme.fill(.ghost),
            selection: selection
        )
    }

    private func row(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        let quiet = chrome.selection == .tonal ? chrome.fill.content : theme.colors.textMuted
        return HStack(alignment: lines == .three ? .top : .center, spacing: theme.space.md) {
            if leading != .none { slot(leadingContent, quiet, namesControl: leading == .control) }
            text(style, quiet)
            switch trailing {
            case .none: EmptyView()
            case .chevron: slot(DSIcon(.chevronRight, size: .small), quiet)
            case .value: slot(trailingContent.dsTextStyle(style.text("subtitleText")).lineLimit(titleLimit), quiet)
            case .control, .badge: slot(trailingContent, quiet, namesControl: trailing == .control)
            }
        }
        .padding(.horizontal, style.space("padX"))
        .padding(.vertical, style.space("padY"))
        .frame(maxWidth: .infinity, minHeight: max(style.size("minHeight"), theme.size.touch), alignment: .leading)
    }

    private func text(_ style: DSComponentStyle, _ quiet: Color) -> some View {
        VStack(alignment: .leading, spacing: 0) {
            Text(title)
                .dsTextStyle(style.text("titleText"))
                .lineLimit(titleLimit)
            if let shownSubtitle {
                Text(shownSubtitle)
                    .dsTextStyle(style.text("subtitleText"))
                    .lineLimit(dynamicTypeSize.isAccessibilitySize ? nil : lines == .three ? 2 : 1)
                    .foregroundStyle(quiet)
            }
        }
        .multilineTextAlignment(.leading)
        .frame(maxWidth: .infinity, alignment: .leading)
        // A press here belongs to the area behind the row, and the control already says these words.
        .allowsHitTesting(!holdsControl)
        .accessibilityHidden(holdsControl)
    }

    /// At the accessibility text sizes one line would hide most of the words.
    private var titleLimit: Int? { dynamicTypeSize.isAccessibilitySize ? nil : 1 }

    @ViewBuilder private func slot(_ content: some View, _ color: Color, namesControl: Bool = false) -> some View {
        let tinted = content.foregroundStyle(color).environment(\.dsContentColor, color)
        if namesControl {
            tinted.accessibilityLabel([title, shownSubtitle].compactMap(\.self).joined(separator: ", "))
        } else {
            tinted
        }
    }

    @ViewBuilder private func pressArea(_ chrome: DSRowChrome) -> some View {
        if let action {
            Button(action: action) { Color.clear }
                .buttonStyle(DSRowButtonStyle(chrome: chrome))
                .accessibilityHidden(true)
        } else {
            Color.clear.modifier(DSRowChromeModifier(chrome: chrome, isPressed: false))
        }
    }
}

/// What a row draws around its content.
struct DSRowChrome {
    enum Selection: String, CaseIterable { case tonal, bar, outline }

    let fill: DSFillStyle
    let selection: Selection?
}

/// The shared box and press drawing, cut to the row's own corners. A group does not clip its rows, so
/// a focus ring stays whole.
private struct DSRowChromeModifier: ViewModifier {
    let chrome: DSRowChrome
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        content
            .overlay { marker.allowsHitTesting(false) }
            .modifier(DSBoxModifier(box: DSBox(chrome.fill, radius: 0), isPressed: isPressed))
            .mask { DSRowCornerReader { shape($0) } }
    }

    @ViewBuilder private var marker: some View {
        switch chrome.selection {
        case .bar:
            Rectangle()
                .fill(theme.colors.accentText)
                .frame(width: theme.stroke.thick * 2)
                .frame(maxWidth: .infinity, alignment: .leading)
        case .outline:
            DSRowCornerReader { shape($0).strokeBorder(theme.colors.accentText, lineWidth: theme.stroke.thick) }
        case .tonal, nil: EmptyView()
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
        DSRowButtonBody(chrome: chrome, label: configuration.label, isPressed: configuration.isPressed)
    }
}

private struct DSRowButtonBody<Label: View>: View {
    let chrome: DSRowChrome
    let label: Label
    let isPressed: Bool
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.isFocused) private var isFocused

    var body: some View {
        let pressed = isPressed || previewState == .pressed
        label
            .modifier(DSRowChromeModifier(chrome: chrome, isPressed: pressed))
            .overlay {
                DSRowCornerReader { corners in
                    Color.clear.dsFocusRing(radius: max(corners.topLeading, corners.bottomLeading), isFocused: isFocused)
                }
                .allowsHitTesting(false)
            }
            .dsDimsWhenDisabled()
            .contentShape(Rectangle())
            .focusEffectDisabled()
            .animation(theme.motion.animation(.quick), value: pressed)
    }
}
