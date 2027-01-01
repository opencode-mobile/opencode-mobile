import SwiftUI

public enum DSListItemLines: String, CaseIterable, Sendable { case one, two, three }
public enum DSListItemLeading: String, CaseIterable, Sendable { case none, icon, avatar, control }
private enum DSListItemIconContainer: String, CaseIterable { case none, tonal, outline, solid }
private enum DSListItemTrailingAlign: String, CaseIterable { case auto, title, center }
/// The size of a picture or an Avatar at the start. `wide` is for a picture that is wider than it is high. All rows of a list have the same one.
public enum DSListItemLeadingSize: String, CaseIterable, Sendable { case regular, large, wide }
/// The colour of the title. It repeats what the words say, which VoiceOver does not hear from a colour.
public enum DSListItemTone: String, CaseIterable, Sendable { case `default`, muted, accent, danger, faint, link }
/// Whether `tone` colours only the title, or the leading icon, the value and the chevron as well, or with `whole` the words under the title too.
public enum DSListItemToneOf: String, CaseIterable, Sendable { case title, row, whole }
public enum DSListItemTrailing: String, CaseIterable, Sendable { case none, chevron, value, control, badge }
/// `radio` is for a row that is one of a set where one is chosen: VoiceOver hears whether it is the chosen one, as in a Radio Group.
public enum DSListItemRole: String, CaseIterable, Sendable { case radio }

/// One row with a title and optional leading and trailing content.
///
/// The leading and trailing words say what the slots hold; the content comes from the caller, except
/// for the chevron. `avatar` and `badge` hold anything that only shows something and add nothing of
/// their own, so an Image, a coloured Icon or a Tag goes there. A leading picture becomes a thumbnail.
/// A row with an action is a button. A row that holds a control is not: its action
/// runs for a press beside the control and should do what the control does, and VoiceOver reads the
/// row's text as the control's label. With `controlIsSeparate` the row and the control do different
/// things, such as a track and its More button: each is a button of its own, and the control keeps its label.
/// `emphasized` makes the title stronger, and `wrap` shows all of the title and the subtitle at every text size. With `titleMaxLines` or
/// `subtitleMaxLines` they have so many lines at every text size and with `wrap` too, one where only the other is given, and what stands
/// beside them stays there. `highlight` is the part of the
/// title that a search found, and `titleContent` takes Tags after it. `subtitleRuns` or a slot, `subtitleContent`, stand in the place of the
/// subtitle, and `detailRuns` are one more line under it. `caption` says when or how much, and `status` how it stands; they are never cut.
/// `longPress` asks for more about the row. `footer` stands under the row, in its card where it has one, and is not pressed with it.
/// `partsAreStops`: a screen reader stops at every part of a row with a ground, each read as a button, and not once at the row.
/// `wordsStayEnabled`: a screen reader does not call the words of a disabled row with a control dimmed, only the control.
///
/// Two Icons in the `avatar` place stand beside each other.
public struct DSListItem<LeadingContent: View, TrailingContent: View>: View {
    public typealias Lines = DSListItemLines
    public typealias Leading = DSListItemLeading
    public typealias Trailing = DSListItemTrailing
    public typealias LeadingSize = DSListItemLeadingSize
    public typealias Tone = DSListItemTone
    public typealias ToneOf = DSListItemToneOf
    public typealias Role = DSListItemRole

    private let title: String
    private let titleIcon: DSGlyph?
    private let titleIconLabel: String?
    private let subtitle: String?
    private let meta: String?
    private let lines: Lines
    private let leading: Leading
    private let trailing: Trailing
    private let leadingSize: LeadingSize
    private let tone: Tone
    private let toneOf: ToneOf
    private let look: DSListItemLook?
    private let controlIsSeparate: Bool
    private let isMarkedSelected: Bool
    private let role: Role?
    private let action: (() -> Void)?
    private let emphasized: Bool
    private let wrap: Bool
    private let titleMaxLines, subtitleMaxLines: Int?
    private let highlight: Range<String.Index>?
    private let titleContent, subtitleContent, footer: AnyView?
    private let subtitleRuns, detailRuns: [DSListItemRun]?
    private let caption: String?
    private let captionMark: DSListItemCaptionMark?
    private let status: DSListItemStatus?
    private let longPress: DSLongPress?
    private let partsAreStops, wordsStayEnabled: Bool
    private let leadingContent: LeadingContent
    private let trailingContent: TrailingContent
    @Environment(\.dsTheme) private var theme
    @DSDrawnTextSize private var dynamicTypeSize
    @Environment(\.dsGroupCorner) private var groupCorner
    @Environment(\.dsGroupHasEdges) private var groupHasEdges
    @Environment(\.dsSheetMargin) private var sheetMargin
    @Environment(\.dsPaneIsAlone) private var paneIsAlone
    @Environment(\.dsRowIsFlush) private var isFlush
    @Environment(\.dsRowLiftInk) private var liftInk
    @DSTextScale private var lineHeight
    @Environment(\.dsGivenGrowth) private var givenGrowth
    @Environment(\.isEnabled) private var isEnabled
    @Environment(\.dsSkipsDimming) private var skipsDimming
    @State private var held = DSHeld()
    @State private var holds = 0

    /// `isSelected` shows in the first pane of a Split Pane only while the second one is beside it.
    /// `titleIcon` marks the title, such as a checked account; its label is read after the title.
    /// `meta` is one short line under the subtitle, such as a time or a place.
    /// `role` is for a row that a person chooses: a colour or a mark says it only to the eye.
    public init(
        _ title: String,
        titleIcon: DSGlyph? = nil,
        titleIconLabel: String? = nil,
        subtitle: String? = nil,
        meta: String? = nil,
        lines: Lines = .one,
        leading: Leading = .none,
        trailing: Trailing = .none,
        leadingSize: LeadingSize = .regular,
        tone: Tone = .default,
        toneOf: ToneOf = .title,
        look: DSListItemLook? = nil,
        controlIsSeparate: Bool = false,
        isSelected: Bool = false,
        role: Role? = nil,
        emphasized: Bool = false,
        wrap: Bool = false,
        titleMaxLines: Int? = nil,
        subtitleMaxLines: Int? = nil,
        highlight: Range<String.Index>? = nil,
        titleContent: AnyView? = nil,
        subtitleRuns: [DSListItemRun]? = nil,
        subtitleContent: AnyView? = nil,
        detailRuns: [DSListItemRun]? = nil,
        caption: String? = nil,
        captionMark: DSListItemCaptionMark? = nil,
        status: DSListItemStatus? = nil,
        longPress: DSLongPress? = nil,
        partsAreStops: Bool = false,
        wordsStayEnabled: Bool = false,
        footer: AnyView? = nil,
        action: (() -> Void)? = nil,
        @ViewBuilder leadingContent: () -> LeadingContent = { EmptyView() },
        @ViewBuilder trailingContent: () -> TrailingContent = { EmptyView() }
    ) {
        self.title = title
        self.titleIcon = titleIcon
        self.titleIconLabel = titleIconLabel
        self.subtitle = subtitle
        self.meta = meta
        self.lines = lines
        self.leading = leading
        self.trailing = trailing
        self.leadingSize = leadingSize
        self.tone = tone
        self.toneOf = toneOf
        self.look = look
        self.controlIsSeparate = controlIsSeparate
        isMarkedSelected = isSelected
        self.role = role
        self.emphasized = emphasized
        self.wrap = wrap
        self.titleMaxLines = titleMaxLines
        self.subtitleMaxLines = subtitleMaxLines
        self.highlight = highlight
        self.titleContent = titleContent
        self.subtitleRuns = subtitleRuns
        self.subtitleContent = subtitleContent
        self.detailRuns = detailRuns
        self.caption = caption
        self.captionMark = captionMark
        self.status = status
        self.longPress = longPress
        self.partsAreStops = partsAreStops
        self.wordsStayEnabled = wordsStayEnabled
        self.footer = footer
        self.action = action
        self.leadingContent = leadingContent()
        self.trailingContent = trailingContent()
    }

    public var body: some View {
        let style = theme.component("listItem", look: look)
        // Straight in a sheet, a row's text lines up with the sheet's title.
        let sheetOutset = groupCorner == nil && !isFlush ? min(sheetMargin, style.space("padX")) : 0
        if style.option("press") == "ground" || style.option("container") == "card" {
            framed(style, grounded(style))
        } else {
            framed(style, shaped(style))
                .padding(.horizontal, -(sheetOutset + insets.outset))
                .preference(key: DSRowReach.self, value: sheetOutset + insets.outset)
        }
    }

    @ViewBuilder private func framed(_ style: DSComponentStyle, _ row: some View) -> some View {
        if let footer { DSRowFrame(footer: footer, style: style, row: row) } else { row }
    }

    /// `press: ground`, and a row that is a card by itself.
    @ViewBuilder private func grounded(_ style: DSComponentStyle) -> some View {
        let ground = DSRowGround(style, theme, isSelected: isSelected, hasFooter: footer != nil), chrome = chrome(style)
        if holdsControl {
            row(style, chrome).foregroundStyle(chrome.fill.content).dsRowGround(ground)
                .background { if let action { Button(action: action) { Color.clear.contentShape(Rectangle()) }.buttonStyle(.plain).accessibilityLabel(spokenText).accessibilityAddTraits(role == .radio ? traits : []).accessibilityHidden(!controlIsSeparate) } }
                .accessibilityElement(children: .contain)
        } else if action != nil || longPress != nil {
            Button { held.tap { action?() } } label: { row(style, chrome).foregroundStyle(chrome.fill.content) }
                .buttonStyle(DSRowGroundStyle(ground: ground, holds: holds))
                .modifier(DSRowStops(parts: partsAreStops ? row(style, chrome) : nil))
                .accessibilityAddTraits(traits)
                .modifier(DSHolds(longPress: longPress, time: style.between("hold"), held: held, slip: 18) { holds += 1 })
                .dsHooksFocus(radius: ground.radius, inset: ground.inset == .zero ? nil : ground.inset) { if let action { action() } else { longPress?.action() } }
        } else {
            row(style, chrome).foregroundStyle(chrome.fill.content).dsRowGround(ground)
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(traits)
        }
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
            Button { held.tap(action) } label: { row(style, chrome) }
                .buttonStyle(DSRowButtonStyle(chrome: chrome))
                .accessibilityAddTraits(traits)
                .modifier(DSHolds(longPress: longPress, time: style.between("hold"), held: held))
        } else {
            row(style, chrome)
                .modifier(DSRowChromeModifier(chrome: chrome, isPressed: false, hovers: false))
                .dsDimsWhenDisabled()
                .accessibilityElement(children: .combine)
                .accessibilityAddTraits(traits)
        }
    }

    private var isSelected: Bool { isMarkedSelected && !paneIsAlone }
    /// A choice stays one where the pane is alone and does not show it.
    private var traits: AccessibilityTraits { isSelected || role == .radio && isMarkedSelected ? .isSelected : [] }
    private var insets: DSRowInsets { isFlush ? DSRowInsets(content: 0, outset: 0) : DSRowInsets(theme, look: look, hasEdges: groupHasEdges) }
    private var holdsControl: Bool { leading == .control || trailing == .control }
    private var shownSubtitle: String? { lines == .one ? nil : subtitle }

    private func chrome(_ style: DSComponentStyle) -> DSRowChrome {
        let selection = isSelected ? style.option("selected", as: DSRowChrome.Selection.self) : nil
        let fill = switch selection {
        case .tonal: theme.fill(.tonal, tone: .accent)
        case .text: theme.selectedByInk(theme.fill(.ghost))
        case .bar, .outline, .inset, nil: theme.fill(.ghost)
        }
        let isUnder = style.option("pressPlace") == "under"
        if let liftInk { return DSRowChrome(fill: .plain(liftInk), selection: selection == .tonal ? nil : selection, isTonal: true, radius: style.radius("selectedRadius"), pressIsUnder: isUnder) }
        return DSRowChrome(fill: fill, selection: selection, isTonal: selection == .tonal, radius: style.radius("selectedRadius"), pressIsUnder: isUnder)
    }

    /// `disabledLook: faint`.
    private func isFaint(_ style: DSComponentStyle) -> Bool { !isEnabled && style.option("disabledLook") == "faint" }

    /// `disabledPart: leading`: how strong what leads the row is. The ground weakens the other parts.
    private func leadStrength(_ style: DSComponentStyle) -> CGFloat {
        isFaint(style) && !skipsDimming && style.option("disabledPart") == "leading" ? style.between("disabled") ?? 1 : 1
    }

    /// The one colour of every word and glyph, where it has one.
    private func ink(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> Color? { isFaint(style) ? theme.colors[.textFaint] : chrome.isTonal ? chrome.fill.content : nil }

    private func side(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> DSRowSide {
        DSRowSide(caption: caption, mark: captionMark, status: status, ink: ink(style, chrome), isFaint: isFaint(style))
    }

    @ViewBuilder private func row(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        if style.option("press") == "ground" { stack(style, chrome) } else { parts(style, chrome) }
    }

    /// The parts beside each other in a stack of the system, which rounds their places as an app's own row does. Nothing goes under the words.
    private func stack(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        let side = side(style, chrome), ink = ink(style, chrome), quiet = ink ?? theme.colors.textMuted, room = style.between("wordsEnd")
        let growth = style.measureGrowth(givenGrowth)
        let leadStrength = style.option("disabledPart") == "leading" || !theme.drawsAsSystem ? leadStrength(style) : nil
        return HStack(alignment: lines == .three || wrap && trailing != .control ? .top : .center, spacing: theme.space.md) {
            if leading == .icon {
                DSGroundSlot(color: ink ?? style.color("leadingColor")) { leadingContent }
                    .environment(\.dsGlyphSide, style.between("leadingGlyph")).modifier(DSPartStrength(strength: leadStrength))
            } else if leading != .none {
                DSGroundSlot(color: chrome.fill.content) { leadingContent }.environment(\.dsLeadsRow, true).modifier(DSPartStrength(strength: leadStrength))
            }
            if let room {
                words(style, chrome, quiet).transformEnvironment(\.isEnabled, transform: keepsEnabled)
                Spacer(minLength: max(0, room - theme.space.md))
            } else {
                words(style, chrome, quiet).transformEnvironment(\.isEnabled, transform: keepsEnabled).frame(maxWidth: .infinity, alignment: .leading)
            }
            if style.option("captionPlace") == "end", !side.isEmpty { sideColumn(style, side).transformEnvironment(\.isEnabled, transform: keepsEnabled) }
            switch trailing {
            case .none: EmptyView()
            case .chevron:
                DSIcon(.chevronRight).sized(style.between("chevron") ?? style.glyphSize("chevronSize")).foregroundStyle(ink ?? style.color("chevronColor"))
                    .environment(\.dsContentColor, ink ?? style.color("chevronColor"))
            case .value: DSGroundSlot(color: ink ?? style.color("valueColor")) { trailingContent.dsTextStyle(style.text("subtitleText")).lineLimit(1) }
            case .badge, .control: DSGroundSlot(color: quiet) { trailingContent }.environment(\.dsEndsRow, true)
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, insets.content)
        // Smaller text of the host's needs less room round it, and larger text no more.
        .padding(.vertical, style.space("padY") * min(growth, 1))
        .frame(maxWidth: .infinity, minHeight: style.between("minHeight").map { $0 * growth } ?? max(style.size("minHeight"), theme.size.touch), alignment: .leading)
        // Centred once more, as a row with a height of its own is: that decides where a glyph goes that falls between two pixels.
        .frame(height: nil)
        .contentShape(Rectangle())
    }

    private func keepsEnabled(_ isEnabled: inout Bool) { if wordsStayEnabled { isEnabled = true } }

    /// The caption over the status, after the words of the row.
    private func sideColumn(_ style: DSComponentStyle, _ side: DSRowSide) -> some View {
        VStack(alignment: .trailing, spacing: theme.space.xs) {
            if side.hasCaption {
                DSRowCaption(side: side, style: style).frame(maxWidth: .infinity, alignment: .trailing).padding(.trailing, style.between("captionEnd") ?? 0)
            }
            if let status { DSRowStatus(status: status, side: side, style: style).frame(maxWidth: .infinity, alignment: .trailing) }
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    private func parts(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        let side = side(style, chrome)
        let quiet = chrome.isTonal ? chrome.fill.content : theme.colors.textMuted
        let rowInk = rowTone(chrome, .word), column = style.size("leadingColumn", or: "auto")
        return DSRowParts(space: theme.space, leadGap: style.space("leadingGap", or: "auto"), lead: lines == .three || wrap ? .top : .center, isTop: lines == .three || wrap, end: end(style)) {
            Group {
                switch leading {
                case .none: EmptyView()
                // Beside a control, a press on the picture belongs to the area behind the row.
                case .icon:
                    icon(style, chrome, quiet).allowsHitTesting(!holdsControl)
                        .environment(\.dsIsChosenOnGlass, theme.isOnGlass && chrome.selection == .text)
                case .avatar:
                    slot(leadingContent, chrome.fill.content, gap: theme.space.xs).environment(\.dsLeadsRow, true).environment(\.dsRowPicture, leadingPicture)
                        .frame(minWidth: leadingPicture?.size.width, alignment: .leading).allowsHitTesting(!holdsControl)
                case .control: slot(leadingContent, quiet, namesControl: !controlIsSeparate).environment(\.dsLeadsRow, true)
                }
            }
            .frame(minWidth: column, alignment: .leading)
            .opacity(leadStrength(style))
            .layoutValue(key: DSRowPart.self, value: .leading)
            text(style, chrome, quiet).layoutValue(key: DSRowPart.self, value: .text)
            // One line of a title is cut short and never breaks.
            if showsAllWords, !hasLimits { longestWord(style).layoutValue(key: DSRowPart.self, value: .word) }
            if style.option("captionPlace") == "end", !side.isEmpty { sideColumn(style, side) }
            switch trailing {
            case .none: EmptyView()
            case .control: control(quiet).environment(\.dsRowPicture, trailingPicture(style)).environment(\.dsEndsRow, true).layoutValue(key: DSRowPart.self, value: .control)
            case .chevron:
                slot(DSIcon(.chevronRight).sized(style.glyphSize("chevronSize")), chrome.isTonal ? quiet : rowInk ?? style.color("chevronColor"))
            case .value: slot(trailingContent.dsTextStyle(style.text("subtitleText")).environment(\.dsValueText, style.text("subtitleText")).lineLimit(sideLimit), chrome.isTonal ? quiet : rowInk ?? style.color("valueColor"))
                .environment(\.dsRowPicture, trailingPicture(style))
            case .badge: slot(trailingContent, quiet).environment(\.dsRowPicture, trailingPicture(style))
            }
        }
        .padding(.horizontal, insets.content)
        .padding(.vertical, style.space("padY"))
        .frame(maxWidth: .infinity, minHeight: max(style.size("minHeight"), theme.size.touch), alignment: .leading)
    }

    @ViewBuilder private func icon(_ style: DSComponentStyle, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        let container = style.option("iconContainer", as: DSListItemIconContainer.self), toned = rowTone(chrome, .glyph)
        // The usual size is left to the Icon itself.
        let side = style.option("leadingGlyph") == "iconMd" ? nil : style.size("leadingGlyph")
        if container == .none {
            slot(leadingContent, chrome.isTonal ? quiet : toned ?? style.color("leadingColor")).environment(\.dsGlyphSide, side)
        } else {
            let solid = theme.fill(.solid, tone: .primary), shape = dsShape(style.radius("iconRadius"))
            let ink = switch container {
            case .solid: solid.content
            case .outline: toned ?? chrome.fill.content
            case .tonal, .none: chrome.fill.content
            }
            slot(leadingContent, ink)
                // The container keeps a rim round the glyph.
                .environment(\.dsGlyphSide, side.map { min($0, theme.size.controlMd / 2 + theme.space.xs) })
                .dsIconFrame(theme.size.controlMd)
                .background {
                    switch container {
                    case .tonal: DSIconShape(shape: shape)
                    case .solid: shape.fill(solid.background ?? .clear)
                    case .outline, .none: shape.strokeBorder(theme.colors.border, lineWidth: theme.stroke.hairline)
                    }
                }
        }
    }

    private func titleColor(_ chrome: DSRowChrome) -> Color {
        if chrome.isTonal { chrome.fill.content } else if chrome.selection == .text { theme.colors.accentText } else { ink(.word) ?? chrome.fill.content }
    }

    /// The colour of `tone` for what follows the title in it.
    private func rowTone(_ chrome: DSRowChrome, _ mark: DSMark) -> Color? { toneOf != .title && !chrome.isTonal ? ink(mark) : nil }

    /// On glass every word has the colour of the glass, and only a destructive glyph keeps its own.
    private func ink(_ mark: DSMark) -> Color? {
        switch tone {
        case .default: nil
        case .danger: theme.content(.dangerText, mark == .glyph ? .glyphBesideItsWord : .word)
        case .muted: theme.isOnGlass ? theme.colors.text : theme.colors.textMuted
        case .accent: theme.isOnGlass ? theme.colors.text : theme.colors.accentText
        case .faint: theme.isOnGlass ? theme.colors.text : mark == .word ? theme.colors.textMuted : theme.colors.textFaint
        case .link: theme.isOnGlass ? theme.colors.text : theme.colors.link
        }
    }

    private var leadingPicture: DSRowPicture? {
        switch leadingSize {
        case .regular: nil
        case .large: DSRowPicture(size: CGSize(width: 64, height: 64), leads: true)
        case .wide: DSRowPicture(size: CGSize(width: 80, height: theme.size.controlLg), isWide: true, leads: true)
        }
    }

    private func trailingPicture(_ style: DSComponentStyle) -> DSRowPicture? {
        style.size("trailingPicture", or: "auto").map { DSRowPicture(size: CGSize(width: $0, height: $0)) }
    }

    private func end(_ style: DSComponentStyle) -> DSRowEnd? {
        switch style.option("trailingAlign", as: DSListItemTrailingAlign.self) {
        case .auto: nil
        case .title: .firstLine(height: lineHeight(style.text("titleText")), room: style.space("padY"))
        case .center: lines == .three ? .middle(least: 0) : nil
        }
    }

    private func text(_ style: DSComponentStyle, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        let quiet = toneOf == .whole ? rowTone(chrome, .word) ?? quiet : quiet
        return words(style, chrome, quiet)
        .frame(maxWidth: .infinity, alignment: .leading)
        // A press here belongs to the area behind the row, and the control or that area already says these words.
        .allowsHitTesting(!holdsControl)
        .accessibilityHidden(holdsControl && (!controlIsSeparate || action != nil))
    }

    /// The title, and the lines under it.
    private func words(_ style: DSComponentStyle, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        let side = side(style, chrome), byLine = style.option("captionPlace") == "title", growth = style.measureGrowth(givenGrowth)
        return VStack(alignment: .leading, spacing: (style.between("textGap") ?? style.space("textGap")) * growth) {
            if byLine {
                HStack(spacing: theme.space.sm) {
                    titleLine(style, chrome).frame(maxWidth: .infinity, alignment: .leading)
                    if side.hasCaption { DSRowCaption(side: side, style: style).fixedSize() }
                }
                HStack(spacing: theme.space.sm) {
                    second(style, chrome, quiet).frame(maxWidth: .infinity, alignment: .leading)
                    if let status { DSRowStatus(status: status, side: side, style: style).fixedSize() }
                }
            } else {
                titleLine(style, chrome)
                second(style, chrome, quiet)
            }
            if lines != .one, let detailRuns { DSRowRuns(runs: detailRuns, words: style.rowWords, color: quiet, ink: ink(style, chrome)) }
            if let meta { DSWords(meta, style.rowWords).lineLimit(sideLimit).foregroundStyle(quiet) }
        }
        .multilineTextAlignment(.leading)
    }

    @ViewBuilder private func titleLine(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        if titleIcon == nil, titleContent == nil, style.option("captionPlace") == "title" {
            titleWords(style, chrome)
        } else {
            HStack(spacing: titleContent == nil ? theme.space.xs : theme.space.xs + theme.space.xxs) {
                titleWords(style, chrome)
                // The title is cut short before it.
                if let titleIcon { DSIcon(titleIcon, size: .small, tone: .accent, fill: .solid, accessibilityLabel: titleIconLabel).fixedSize() }
                if let titleContent { titleContent }
            }
        }
    }

    @ViewBuilder private func titleWords(_ style: DSComponentStyle, _ chrome: DSRowChrome) -> some View {
        let text = style.rowTitle(isEmphasized: emphasized), color = isFaint(style) ? theme.colors[.textFaint] : titleColor(chrome)
        let strength = (isEnabled ? nil : style.between("highlightDisabled")) ?? style.between("highlight") ?? 0.2
        Group {
            if let highlight, let found = DSFoundTitle.words(title, range: highlight, ground: theme.colors.accent.opacity(strength)) {
                Text(found).dsTextStyle(text)
            } else {
                DSWords(title, text)
            }
        }
        .lineLimit(titleLimit)
        .fixedSize(horizontal: false, vertical: hasLimits ? (titleMaxLines ?? 1) > 1 : wrap)
        .foregroundStyle(color)
    }

    @ViewBuilder private func second(_ style: DSComponentStyle, _ chrome: DSRowChrome, _ quiet: Color) -> some View {
        if lines == .one {
            EmptyView()
        } else if let subtitleContent {
            subtitleContent
        } else if let subtitleRuns {
            DSRowRuns(runs: subtitleRuns, words: style.rowWords, color: quiet, ink: ink(style, chrome))
        } else if let shownSubtitle {
            let isWhole = showsAllWords && !hasLimits
            DSWords(isWhole ? shownSubtitle.dsBreakingAddresses : shownSubtitle, style.rowWords, spoken: shownSubtitle)
                .lineLimit(hasLimits ? subtitleMaxLines ?? 1 : wrap || isWhole ? nil : lines == .three ? 2 : 1)
                .fixedSize(horizontal: false, vertical: hasLimits ? (subtitleMaxLines ?? 1) > 1 : wrap)
                .foregroundStyle(quiet)
        }
    }

    private func longestWord(_ style: DSComponentStyle) -> some View {
        ZStack {
            HStack(spacing: theme.space.xs) {
                DSLongestWord(title, style.text("titleText"))
                if let titleIcon { DSIcon(titleIcon, size: .small).fixedSize().hidden() }
            }
            if let shownSubtitle { DSLongestWord(shownSubtitle.dsBreakingAddresses, style.text("subtitleText")) }
            if let meta { DSLongestWord(meta, style.text("subtitleText")) }
        }
        .accessibilityHidden(true)
    }

    private var showsAllWords: Bool { dynamicTypeSize.dsShowsAllWords }
    private var hasLimits: Bool { titleMaxLines != nil || subtitleMaxLines != nil }
    private var titleLimit: Int? { hasLimits ? titleMaxLines ?? 1 : sideLimit }
    /// Of `meta` and the value.
    private var sideLimit: Int? { !hasLimits && (wrap || showsAllWords) ? nil : 1 }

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

    private var spokenText: String { [title, titleIcon == nil ? nil : titleIconLabel, shownSubtitle, meta].compactMap(\.self).joined(separator: ", ") }

    @ViewBuilder private func pressArea(_ chrome: DSRowChrome) -> some View {
        if let action {
            Button(action: action) { Color.clear }
                .buttonStyle(DSRowButtonStyle(chrome: chrome))
                .accessibilityLabel(spokenText)
                .accessibilityAddTraits(traits)
                .accessibilityHidden(!controlIsSeparate)
        } else {
            Color.clear.modifier(DSRowChromeModifier(chrome: chrome, isPressed: false, hovers: false))
        }
    }
}

/// What stands before or after the words of a row. Where it draws nothing it takes no room.
private struct DSGroundSlot<Content: View>: View {
    let color: Color
    @ViewBuilder let content: Content

    var body: some View { Group { content }.foregroundStyle(color).environment(\.dsContentColor, color) }
}

/// Behind the icon of a row. It has the theme of the row's own fill.
private struct DSIconShape<Outline: Shape>: View {
    let shape: Outline
    @Environment(\.dsTheme) private var theme
    var body: some View { shape.fill(theme.colors.surfaceSunken) }
}

/// How far a row's fill reaches past the row on both sides, for what draws round the whole of it.
struct DSRowReach: PreferenceKey {
    static var defaultValue: CGFloat { 0 }
    static func reduce(value: inout CGFloat, nextValue: () -> CGFloat) { value = max(value, nextValue()) }
}

/// What a row draws around its content.
struct DSRowChrome {
    enum Selection: String, CaseIterable { case tonal, bar, outline, text, inset }

    let fill: DSFillStyle
    let selection: Selection?
    /// Whether all its words and glyphs have the colour of a tonal fill: its own, or that of a lifted row round it.
    let isTonal: Bool
    /// The corners of a row on the page or in a plain group.
    let radius: CGFloat
    /// Its press tint stays under the words, whatever `state.pressPlace` says.
    let pressIsUnder: Bool
}

/// The shared box and press drawing, cut to the row's own corners. A group does not clip its rows, so
/// a focus ring stays whole.
private struct DSRowChromeModifier: ViewModifier {
    let chrome: DSRowChrome
    let isPressed: Bool
    var hovers = true
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsGroupHasEdges) private var groupHasEdges

    func body(content: Content) -> some View {
        if !groupHasEdges {
            // The box has the corners itself, so they cut only the fill and never the content.
            content
                .overlay { marker.mask { corners }.allowsHitTesting(false) }
                .modifier(DSBoxModifier(box: DSBox(chrome.fill, radius: chrome.radius), isPressed: isPressed, look: DSPressLook(isUnder: chrome.pressIsUnder), hovers: hovers))
        } else {
            content
                .overlay { marker.allowsHitTesting(false) }
                .modifier(DSBoxModifier(box: DSBox(chrome.fill, radius: 0), isPressed: isPressed, look: DSPressLook(isUnder: chrome.pressIsUnder), hovers: hovers))
                .mask { corners }
        }
    }

    private var corners: some View { DSRowCornerReader(freeRadius: chrome.radius) { shape($0) } }

    @ViewBuilder private var marker: some View {
        switch chrome.selection {
        case .bar:
            Rectangle()
                .fill(theme.marks.accentText)
                .frame(width: theme.stroke.thick * 2)
                .frame(maxWidth: .infinity, alignment: .leading)
        case .outline:
            DSRowCornerReader(freeRadius: chrome.radius) { shape($0).strokeBorder(theme.marks.accentText, lineWidth: theme.stroke.thick) }
        case .tonal, .text, .inset, nil: EmptyView()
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
    }
}

/// The words of a `value` at the end of a List Item. A number in them does not break in the middle, and at large text neither does a
/// word while the row could hold it, which a `Text` of the screen's own cannot promise.
public struct DSRowValue: View {
    private let words: String
    @Environment(\.dsTheme) private var theme
    @Environment(\.dsValueText) private var style
    @DSDrawnTextSize private var dynamicTypeSize

    public init(_ words: String) { self.words = words }

    public var body: some View {
        let style = style ?? theme.component("listItem").text("subtitleText")
        if dynamicTypeSize.dsShowsAllWords {
            DSLeastWidth {
                DSWords(words, style)
                DSLongestWord(words, style).accessibilityHidden(true)
            }
        } else {
            DSWords(words, style)
        }
    }
}

/// The first view as it is. Asked for its least size, it names the width of the second, so that the row knows when a word would break.
private struct DSLeastWidth: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let size = subviews[0].sizeThatFits(proposal)
        return proposal == .zero ? CGSize(width: subviews[1].sizeThatFits(.unspecified).width, height: size.height) : size
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        subviews[0].place(at: bounds.origin, proposal: ProposedViewSize(bounds.size))
        subviews[1].place(at: bounds.origin, proposal: .unspecified)
    }
}

private extension EnvironmentValues {
    @Entry var dsValueText: DSTextStyle?
}

struct DSRowPart: LayoutValueKey {
    enum Part { case leading, text, word, control, trailing }
    static let defaultValue = Part.trailing
}

/// Where a List Item's trailing part stands beside the text, when that is not the middle of both or the top.
enum DSRowEnd {
    /// Its middle on that of the first line, which is this high. It may stand in the row's padding, this far.
    case firstLine(height: CGFloat, room: CGFloat)
    /// In the middle of a row that is at least this high, beside a text at the top.
    case middle(least: CGFloat)
}

/// The parts of a row beside each other: a title with the text under it, and what stands before and after. So that no word
/// breaks, a Button with a label or a link goes below the text first, at its start edge. Then the leading content goes above
/// it, and last the rest of the trailing content below it, at the end edge.
struct DSRowParts: Layout {
    /// Where the leading content stands beside the text.
    enum Lead { case center, top, firstLine }

    let space: DSScale<DSSpaceStep, CGFloat>
    /// The room after the leading content, when it is not that between all parts.
    var leadGap: CGFloat?
    var lead = Lead.center
    /// Whether the trailing content stands at the top.
    var isTop = false
    var end: DSRowEnd?
    /// The least width of the text beside a Button.
    var least = DSRowTextAndControl.words

    private struct Plan {
        /// Where the leading content is, and the width it was asked for.
        var leading: CGRect?
        var body: CGRect
        var isBelow: Bool
        /// The height of the leading content beside the text.
        var picture: CGFloat
        var height: CGFloat
    }

    private func pick(_ parts: Set<DSRowPart.Part>, _ subviews: Subviews) -> Subviews {
        subviews[subviews.indices.filter { parts.contains(subviews[$0][DSRowPart.self]) }]
    }

    /// The text with what stands after it.
    private func body(_ subviews: Subviews, word: CGFloat, isBelow: Bool, picture: CGFloat) -> (views: Subviews, layout: AnyLayout) {
        let controls = pick([.control], subviews)
        let end: DSRowEnd? = if case .middle = end { .middle(least: picture) } else { end }
        let layout = if !controls.isEmpty {
            AnyLayout(DSRowTextAndControl(space: space, isTop: isTop, end: end, word: word, least: least))
        } else if isBelow {
            AnyLayout(VStackLayout(alignment: .trailing, spacing: space.sm))
        } else if end != nil, !pick([.trailing], subviews).isEmpty {
            AnyLayout(DSRowTextAndControl(space: space, isTop: isTop, end: end, sharesRoom: true))
        } else {
            AnyLayout(HStackLayout(alignment: isTop ? .top : .center, spacing: space.md))
        }
        return (pick([.text, .control, .trailing], subviews), layout)
    }

    private func size(_ subviews: Subviews, _ layout: AnyLayout, _ width: CGFloat?) -> CGSize {
        var cache = layout.makeCache(subviews: subviews)
        return layout.sizeThatFits(proposal: ProposedViewSize(width: width, height: nil), subviews: subviews, cache: &cache)
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        let leading = pick([.leading], subviews).first?.sizeThatFits(.unspecified)
        let word = pick([.word], subviews).first?.sizeThatFits(.unspecified).width ?? 0
        /// Whether the longest word fits in the text's part of `room`.
        func fits(_ room: CGFloat) -> Bool {
            let controls = pick([.control], subviews)
            if !controls.isEmpty { return DSRowTextAndControl(space: space, isTop: isTop, word: word).holds(word, in: room, controls) }
            let trailing = pick([.trailing], subviews)
            // The stack asks what follows the text to fit in an equal share of the room.
            let share = max(0, (room - space.md * CGFloat(trailing.count)) / CGFloat(trailing.count + 1))
            let sizes = trailing.map { $0.sizeThatFits(ProposedViewSize(width: share, height: nil)) }
            // Less tall than on one line: a number in it had to get smaller, which it does only on a line of its own.
            if zip(trailing, sizes).contains(where: { $1.height < $0.sizeThatFits(.unspecified).height - 0.5 }) { return false }
            // Narrower than its longest word: that word broke.
            if zip(trailing, sizes).contains(where: { $1.width < $0.sizeThatFits(.zero).width - 0.5 }) { return false }
            let taken = sizes.map { $0.width + space.md }.reduce(0, +)
            return room - taken >= word - 0.01
        }
        let start = leading.map { $0.width + (leadGap ?? space.md) } ?? 0
        let isAbove = leading != nil && word > 0 && !fits(width - start), x = isAbove ? 0 : start
        let isBelow = word > 0 && !fits(width - x), room = max(0, width - x)
        let picture = leading?.height ?? 0, (views, layout) = body(subviews, word: word, isBelow: isBelow, picture: isAbove ? 0 : picture)
        let text = size(views, layout, room).height
        let height = isAbove ? picture + space.sm + text : max(picture, text)
        let bodyTop = isAbove ? picture + space.sm : lead == .center ? (height - text) / 2 : 0
        let leadTop: CGFloat = switch lead {
        case _ where isAbove: 0
        case .center: (height - picture) / 2
        case .top: 0
        case .firstLine: isBelow ? bodyTop : bodyTop + max(0, text - max(picture, words(subviews, room))) / 2
        }
        return Plan(
            leading: leading.map { CGRect(origin: CGPoint(x: 0, y: leadTop), size: $0) },
            body: CGRect(x: x, y: bodyTop, width: room, height: text),
            isBelow: isBelow, picture: isAbove ? 0 : picture, height: height
        )
    }

    /// The height of the text beside what follows it in the middle of the row.
    private func words(_ subviews: Subviews, _ room: CGFloat) -> CGFloat {
        let taken = pick([.trailing], subviews).map { $0.sizeThatFits(.unspecified).width + space.md }.reduce(0, +)
        return pick([.text], subviews).first?.sizeThatFits(ProposedViewSize(width: max(0, room - taken), height: nil)).height ?? 0
    }

    /// With a word that must not break the parts go under each other, and without one they stay beside each other.
    private func least(_ subviews: Subviews) -> CGFloat {
        let leading = pick([.leading], subviews).first?.sizeThatFits(.unspecified).width, text = pick([.text], subviews).leastWidth
        let others = pick([.control, .trailing], subviews).map(\.leastWidth)
        guard let word = pick([.word], subviews).first else {
            return (leading.map { $0 + (leadGap ?? space.md) } ?? 0) + text + others.map { $0 + space.md }.reduce(0, +)
        }
        return ([leading ?? 0, word.sizeThatFits(.unspecified).width, text] + others).max() ?? 0
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        if proposal.asksForLeast {
            let least = least(subviews)
            return CGSize(width: least, height: plan(subviews, width: least).height)
        }
        let shown = pick([.leading, .text, .control, .trailing], subviews)
        let ideal = shown.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + space.md * CGFloat(max(0, shown.count - 1)) + (pick([.leading], subviews).isEmpty ? 0 : (leadGap ?? space.md) - space.md)
        let width = proposal.width.flatMap { $0.isFinite ? $0 : nil } ?? ideal
        return CGSize(width: width, height: plan(subviews, width: width).height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width), word = pick([.word], subviews).first
        if let leading = plan.leading {
            pick([.leading], subviews).first?.place(at: CGPoint(x: bounds.minX, y: bounds.minY + leading.minY), proposal: .unspecified)
        }
        word?.place(at: bounds.origin, proposal: .unspecified)
        let (views, layout) = body(subviews, word: word?.sizeThatFits(.unspecified).width ?? 0, isBelow: plan.isBelow, picture: plan.picture)
        var cache = layout.makeCache(subviews: views)
        // SwiftUI mirrors what a layout of ours places, here and inside it. A stack mirrors itself, within the room it gets.
        let isStack = pick([.control], subviews).isEmpty && (end == nil || plan.isBelow || pick([.trailing], subviews).isEmpty)
        let x = isStack && subviews.layoutDirection == .rightToLeft ? bounds.width - plan.body.maxX : plan.body.minX
        let place = CGRect(origin: CGPoint(x: bounds.minX + x, y: bounds.minY + plan.body.minY), size: plan.body.size)
        layout.placeSubviews(in: place, proposal: ProposedViewSize(width: place.width, height: place.height), subviews: views, cache: &cache)
    }
}

/// A row's text with the control after it. A Button with a label keeps it on one line and goes below the text when
/// the text would get too narrow. Another control goes below, at the end edge, only when a word would break.
struct DSRowTextAndControl: Layout {
    /// The least width of the text beside a Button.
    static let words: CGFloat = 96

    let space: DSScale<DSSpaceStep, CGFloat>
    let isTop: Bool
    var end: DSRowEnd?
    /// The width of the longest word of the text, when it must not break.
    var word: CGFloat = 0
    var least = Self.words
    /// Whether what follows a text gets no more than half of the room when both are long.
    var sharesRoom = false

    /// Whether the text gets that much of `room`, beside the control or above a Button, which needs its own label's width there.
    func holds(_ word: CGFloat, in room: CGFloat, _ controls: Subviews) -> Bool {
        let line = controls.map { $0.sizeThatFits(.unspecified).width }.reduce(0, +) + space.sm * CGFloat(max(0, controls.count - 1))
        return controls.contains { $0[DSHasLabel.self] } ? room >= max(word, line) - 0.01 : room - line - space.md >= word - 0.01
    }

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
        // Other controls stay beside the text until a word of it would break.
        let isBelow = (hasButton || word > 0) && width - line(natural) - space.md < max(hasButton ? least : 0, word) - 0.01
        let free = max(0, width - space.md), ideal = subviews.first?.sizeThatFits(.unspecified).width ?? 0
        let sizes = isBelow ? fitted(width) : fitted(sharesRoom ? max(free / 2, free - ideal) : free)
        let end = controls.isEmpty ? 0 : line(sizes) + space.md
        let room = isBelow ? width : max(0, width - end)
        let text = subviews.first?.sizeThatFits(ProposedViewSize(width: room, height: nil)).height ?? 0
        let tallest = sizes.map(\.height).max() ?? 0
        var height = isBelow ? text + space.sm + tallest : max(text, tallest), textTop = isBelow || isTop ? 0 : (height - text) / 2
        var top: (CGFloat) -> CGFloat = { [height, isTop] in isTop ? 0 : (height - $0) / 2 }
        switch self.end {
        case let .firstLine(line, room) where !isBelow:
            // What is taller than the line hangs over it, into the padding of the row and no further.
            textTop = max(0, (tallest - line) / 2 - room)
            height = max(textTop + text, textTop + (line + tallest) / 2 - room)
            top = { [textTop] in textTop + (line - $0) / 2 }
        case let .middle(least) where !isBelow:
            height = max(height, least)
            textTop = 0
            top = { [height] in (height - $0) / 2 }
        case .firstLine, .middle, nil: break
        }
        var x = isBelow ? (hasButton ? 0 : max(0, width - line(sizes))) : room + space.md
        let frames = sizes.map { size in
            defer { x += size.width + space.sm }
            let y = isBelow ? text + space.sm + (tallest - size.height) / 2 : top(size.height)
            return CGRect(origin: CGPoint(x: x, y: y), size: size)
        }
        return Plan(text: CGRect(x: 0, y: textTop, width: room, height: text), controls: frames, height: height)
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

/// What a screen reader gets of a row that is one button to a finger: every part a stop of its own, read as a button. Activating one taps the row.
private struct DSRowStops<Parts: View>: ViewModifier {
    let parts: Parts?

    func body(content: Content) -> some View {
        if let parts { content.accessibilityRepresentation { parts.accessibilityAddTraits(.isButton) } } else { content }
    }
}
