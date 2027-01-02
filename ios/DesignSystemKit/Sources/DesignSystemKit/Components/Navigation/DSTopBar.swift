import SwiftUI

/// The bar at the top of a screen with its title and actions.
public struct DSTopBar: View {
    public enum Size: String, CaseIterable, Sendable { case regular, large }
    public enum Leading: String, CaseIterable, Sendable { case none, back, close, menu }
    private enum TitleAlign: String, CaseIterable { case start, center }
    private enum Fill: String, CaseIterable { case bg, surface, transparent }
    private enum ActionFill: String, CaseIterable { case ghost, tonal }
    private enum ActionGlyph: String, CaseIterable { case auto, iconMd, iconLg, iconXl }
    private enum ActionGap: String, CaseIterable { case auto, sm, md, lg, xl }
    private enum LeadingGap: String, CaseIterable { case auto, md, lg }
    private enum ActionGroup: String, CaseIterable { case separate, joined }
    private enum BackGlyph: String, CaseIterable { case arrow, chevron }
    private enum SubtitlePlace: String, CaseIterable { case below, above }
    private enum TitleTarget: String, CaseIterable { case words, row }
    private enum TitlePress: String, CaseIterable { case auto, system }

    /// Set by a Media Header, whose title is on the page.
    enum Media { case onPicture, scrolled }

    private let title: String?
    private let subtitle: String?
    private let titleAction: (() -> Void)?
    private let titleOpen: Bool?
    private let titleOpenValue, titleClosedValue: String
    private let titleContent: AnyView?
    private let status: DSStatusLabel.Tone?
    private let search: DSSearchField?
    private let size: Size
    private let ownLook: DSTopBarLook?
    private let leading: Leading
    private let leadingLabel: String
    private let leadingAction: DSTopBarLeadingAction
    private let isMarkedScrolled: Bool
    private let actions: [DSBarAction]
    private let onLeading: () -> Void
    private let leadingContent: AnyView?
    private let actionsContent: AnyView?
    private let below: AnyView?
    var media: Media?
    /// Set by a Media Header, for its buttons on the picture.
    var pictureGlyph = DSBarGlyph.small
    /// Set by a sheet, which wants only the actions, for this side of its title.
    var side: HorizontalEdge?
    /// Set by a Modal, whose bar has a text role of its own.
    var titleText: DSTextStyle?
    /// Set by a Modal that is a card, which has no status bar to keep clear of.
    var hasTopGap = true
    @Environment(\.dsTheme) private var theme
    @DSGlassReader private var glassRoom
    @Environment(\.dsScreenIsScrolled) private var screenIsScrolled
    @Environment(\.dsLargeTitle) private var largeTitle
    @Environment(\.dsKeepsLargeTitle) private var keepsLargeTitle
    @Environment(\.dsScreenHasWash) private var screenHasWash
    @Environment(\.dsPreviewState) private var previewState
    @Environment(\.dynamicTypeSize) private var textSize
    @Environment(\.dsTextBounds) private var textBounds
    @Environment(\.dsHasSide) private var hasSide
    @Environment(\.dsPaneBack) private var paneBack
    @Environment(\.dsPageMargin) private var pageMargin

    /// - Parameters:
    ///   - title: Without one the bar holds only its buttons, for a page with a heading of its own.
    ///   - titleAction: Makes the title a button, with a mark after it. It is still the heading.
    ///   - titleOpen: Whether what `titleAction` opens is open now: the mark turns. Nil for a title that leads to a page.
    ///   - titleOpenValue: What VoiceOver reads after the title while `titleOpen` is true, such as "Expanded".
    ///   - titleClosedValue: The same while it is false.
    ///   - status: The state of what the page is about: its dot before the title, and the title in its colour.
    ///     Such a title may take a second line, and the bar grows with it.
    ///   - search: Stands in the row in place of the title, the subtitle and the status, at both sizes.
    ///   - leadingLabel: What VoiceOver reads for the button of the `leading` variant.
    ///   - isScrolled: Whether content has moved under the bar. The large title collapses then. In a Screen
    ///     Scaffold that scrolls, the bar knows by itself.
    ///   - actions: One with a `look` that the style defines is drawn as its emphasis and that look say.
    ///   - leadingAction: What that button has beyond its glyph: an emphasis, a look or a badge.
    ///   - onLeading: Runs for the button of the `leading` variant. In the second pane of a Split Pane a `back` button
    ///     goes back to the first one instead, and is there only while the panes are stacked. Beside the side of a Screen
    ///     Scaffold there is no `menu` button.
    ///   - leadingContent: Takes the place of that button: a compact Button with a label, or an Avatar.
    ///   - actionsContent: Follows `actions`, for compact Buttons with a label.
    ///   - below: One part under the row that stays with the bar, such as Chips under a `search`.
    ///   - titleContent: Takes the place of the title and all that goes with it, at the regular size and without a `search`. It gets the
    ///     height it asks for, and the row grows with it. What a touch does, how it is pressed and what VoiceOver reads are its own.
    ///
    /// When the bar's buttons do not fit on one line, those with a glyph drop their label, from the end and a primary
    /// one last. A regular title counts with at least its start, and a `search` with a width to type in. If that is not
    /// enough, the actions wrap to a line of their own while a label is left. Before all that, and before a regular
    /// title is cut, the buttons grow less with the text size, or not at all.
    public init<LeadingContent: View, ActionsContent: View, Below: View, TitleContent: View>(
        _ title: String? = nil,
        subtitle: String? = nil,
        titleAction: (() -> Void)? = nil,
        titleOpen: Bool? = nil,
        titleOpenValue: String = "",
        titleClosedValue: String = "",
        status: DSStatusLabel.Tone? = nil,
        search: DSSearchField? = nil,
        size: Size = .regular,
        leading: Leading = .none,
        leadingLabel: String = "",
        leadingAction: DSTopBarLeadingAction = DSTopBarLeadingAction(),
        isScrolled: Bool = false,
        look: DSTopBarLook? = nil,
        actions: [DSBarAction] = [],
        onLeading: @escaping () -> Void = {},
        @ViewBuilder leadingContent: () -> LeadingContent = { EmptyView() },
        @ViewBuilder actionsContent: () -> ActionsContent = { EmptyView() },
        @ViewBuilder below: () -> Below = { EmptyView() },
        @ViewBuilder titleContent: () -> TitleContent = { EmptyView() }
    ) {
        self.title = title
        self.subtitle = subtitle
        self.titleAction = titleAction
        self.titleOpen = titleOpen
        self.titleOpenValue = titleOpenValue
        self.titleClosedValue = titleClosedValue
        self.status = status
        self.search = search
        self.size = size
        ownLook = look
        self.leading = leading
        self.leadingLabel = leadingLabel
        self.leadingAction = leadingAction
        isMarkedScrolled = isScrolled
        self.actions = actions
        self.onLeading = onLeading
        self.leadingContent = LeadingContent.self == EmptyView.self ? nil : AnyView(leadingContent())
        self.actionsContent = ActionsContent.self == EmptyView.self ? nil : AnyView(actionsContent())
        self.below = Below.self == EmptyView.self ? nil : AnyView(below())
        self.titleContent = TitleContent.self == EmptyView.self || size == .large || search != nil ? nil : AnyView(titleContent())
    }

    private var style: DSComponentStyle { theme.component("topBar", look: ownLook) }

    @ViewBuilder public var body: some View {
        if let side { buttons(side) } else { bar }
    }

    /// The actions as the head of a sheet has them.
    private func buttons(_ side: HorizontalEdge) -> some View {
        HStack(spacing: rowLook(isCentered: false).gap) { trailingSide }
            .padding(.leading, side == .leading && actions.first.map { [.tertiary, .danger].contains($0.emphasis) } == true ? hang : 0)
            .dsTextSize(atMost: .accessibility1)
    }

    private var bar: some View {
        let align = style.option("titleAlign", as: TitleAlign.self)
        let rule = style.stroke("rule"), style = style
        let showsRule = !isOnPicture && (isScrolled || style.option("ruleAlways") == "true")
        let ruleAbove = style.option("ruleAbove") == "true" ? rule : 0
        let showsLargeTitle = size == .large && !isFolded && title != nil && search == nil
        let look = rowLook(isCentered: align == .center)
        return VStack(spacing: 0) {
            row(style, look: look, align: align, showsLargeTitle: showsLargeTitle)
                .padding(.horizontal, pageMargin ?? theme.space.screen)
                .padding(.top, theme.space.xs + (hasTopGap ? style.space("topGap") : 0))
                .padding(.bottom, below == nil ? theme.space.xs : 0)
                .dsClearOfWindowControls(.leading)
            below?.padding(.top, theme.space.sm).padding(.bottom, style.space("belowFoot")).frame(maxWidth: .infinity, alignment: .leading).dsScreenInset(pageMargin)
        }
        .padding(.bottom, rule)
        .padding(.top, ruleAbove)
        .overlay(alignment: .bottom) { line(rule, isShown: showsRule) }
        .overlay(alignment: .top) { line(ruleAbove, isShown: showsRule) }
        .background(background(style), ignoresSafeAreaEdges: [.top, .horizontal])
        .preference(key: DSBarGround.self, value: media == nil && style.option("fill", as: Fill.self) == .surface ? theme.grounds.colors.surface : nil)
        .animation(theme.motion.animation(.quick), value: isScrolled)
        .animation(theme.motion.animation(.quick), value: isFolded)
        .accessibilityElement(children: .contain)
    }

    private func line(_ rule: CGFloat, isShown: Bool) -> some View {
        Rectangle().fill(style.color("ruleColor")).frame(height: rule).opacity(isShown ? 1 : 0)
            .ignoresSafeArea(edges: .horizontal).accessibilityHidden(true)
    }

    private func row(_ style: DSComponentStyle, look: DSTopBarRow.Look, align: TitleAlign, showsLargeTitle: Bool) -> some View {
        var readable = look
        readable.asksForReadableTitle = true
        return VStack(spacing: 0) {
            DSGrowingWhileItFits(isOn: size == .regular && title != nil && search == nil && titleContent == nil, side: self.look.circle ?? theme.component("iconButton").size("sizeCompact")) {
            DSTopBarRow(look: readable) {
                // A short field or view lies lower than the buttons, which would be read first by their place.
                leadingSide.accessibilitySortPriority(hasOwnMiddle ? 3 : 0)
                if let search {
                    // Its text grows as far as in any other place.
                    search.environment(\.dynamicTypeSize, textSize).environment(\.dsTextBounds, textBounds).accessibilitySortPriority(2)
                } else if let titleContent {
                    titleContent.accessibilitySortPriority(2)
                } else if title != nil {
                    smallTitles(smallText, align: align)
                        .opacity(showsLargeTitle || isOnPicture ? 0 : 1)
                        .accessibilityHidden(showsLargeTitle || media != nil)
                }
                trailingSide.accessibilitySortPriority(hasOwnMiddle ? 1 : 0)
                if search != nil {
                    Color.clear.frame(width: Self.searchWidth, height: 0)
                        .accessibilityHidden(true)
                        .layoutValue(key: DSTopBarSide.self, value: .measure)
                } else if size == .regular, titleContent == nil, let title { readableStart(of: title, smallText) }
            }
            }
            .frame(minHeight: theme.size.controlLg)
            // Larger icons would leave the title no room.
            .dsTextSize(atMost: .accessibility1)
            .dsGlassGroup(gap: look.gap)
            if showsLargeTitle {
                titles(style.text("largeTitleText"), align: align, isLarge: true)
                    .frame(maxWidth: .infinity, alignment: align == .center ? .center : .leading)
                    .padding(.top, theme.space.xs)
                    .padding(.bottom, theme.space.md)
                    .onGeometryChange(for: CGFloat.self) { $0.size.height } action: { [largeTitle] in largeTitle?.height = $0 }
                    .transition(.opacity)
            }
        }
    }

    /// What stands between the buttons is no title of this bar.
    private var hasOwnMiddle: Bool { search != nil || titleContent != nil }
    private var smallText: DSTextStyle { titleText ?? style.text("titleText") }
    /// Without the large title. A page that is hardly longer than its room keeps it.
    private var isFolded: Bool { isScrolled && (isMarkedScrolled || media != nil || !keepsLargeTitle) }
    private var isScrolled: Bool { media.map { $0 == .scrolled } ?? (isMarkedScrolled || screenIsScrolled) }
    private var isOnPicture: Bool { media == .onPicture }

    private func background(_ style: DSComponentStyle) -> Color {
        if search != nil, style.option("searchFill") == "raised" { return theme.grounds.colors.surfaceRaised }
        return switch style.option("fill", as: Fill.self) {
        case _ where isOnPicture: .clear
        // The page passes under it.
        case .transparent where media != nil: theme.colors.bg
        case _ where screenHasWash && !isScrolled: .clear
        case .bg: theme.colors.bg
        case .surface: theme.grounds.colors.surface
        case .transparent: .clear
        }
    }

    /// The titles in the row. A collapsed large title shows only where enough of it can be read. It has been seen in
    /// full above, so three letters of it would only be noise.
    @ViewBuilder private func smallTitles(_ text: DSTextStyle, align: TitleAlign) -> some View {
        let titles = titles(text, align: align, isLarge: false)
        if size == .large, status == nil, let title {
            ViewThatFits(in: .horizontal) {
                DSReadableTitle {
                    titles
                    ForEach([title, title.prefix(Self.readableLength) + "…"], id: \.self) {
                        Text($0).dsTextStyle(text).lineLimit(1).padding(.trailing, titleMarkRoom).hidden().accessibilityHidden(true)
                    }
                }
                // The bar keeps its height, and VoiceOver still reads them.
                titles.hidden().overlay {
                    if isFolded { Color.clear.accessibilityRepresentation { titles } }
                }
            }
        } else {
            titles
        }
    }

    private static let readableLength = 12
    /// What a Search Field needs before a Button keeps its label.
    private static let searchWidth: CGFloat = 160

    /// As wide as the title needs to be read: all of it, or its start. It only measures.
    private func readableStart(of title: String, _ text: DSTextStyle) -> some View {
        DSNarrowest {
            ForEach([title, title.prefix(Self.readableLength) + "…"], id: \.self) {
                // Any state has the dot, and this one does not move.
                DSTopBarTitle(title: String($0), text: text, status: status == nil ? nil : .neutral).lineLimit(1).fixedSize().padding(.trailing, titleMarkRoom)
            }
        }
        .hidden()
        .accessibilityHidden(true)
        .layoutValue(key: DSTopBarSide.self, value: .measure)
    }

    private func titles(_ text: DSTextStyle, align: TitleAlign, isLarge: Bool) -> some View {
        let small = subtitle.map { DSWords($0, style.text("subtitleText")).foregroundStyle(style.color("subtitleColor")).lineLimit(isLarge ? nil : 1) }
        let isAbove = !isLarge && style.option("subtitlePlace", as: SubtitlePlace.self) == .above
        return VStack(alignment: align == .center ? .center : .leading, spacing: style.space("textGap")) {
            if isAbove, title != nil { small }
            if let title {
                heading(title, text, align: align, isLarge: isLarge)
                    .accessibilitySortPriority(isAbove ? 1 : 0)
            }
            if !isAbove, title != nil { small }
        }
        .modifier(DSContained(isOn: isAbove && subtitle != nil))
        .multilineTextAlignment(align == .center ? .center : .leading)
        .foregroundStyle(theme.colors.text)
    }

    /// The title, as a button where it has an action.
    @ViewBuilder private func heading(_ title: String, _ text: DSTextStyle, align: TitleAlign, isLarge: Bool) -> some View {
        // A state is worth reading whole.
        let words = DSTopBarTitle(title: title, text: text, status: status).lineLimit(isLarge ? nil : status == nil ? 1 : 2)
        if let titleAction {
            let fillsRow = style.option("titleTarget", as: TitleTarget.self) == .row, radius = theme.shape.sm
            let isSystem = style.option("titlePress", as: TitlePress.self) == .system
            Button(action: titleAction) {
                HStack(spacing: theme.space.xs) {
                    words
                    DSIcon(.chevronDown, tone: .muted).sized(titleMark).fixedSize()
                        .rotationEffect(.degrees(titleOpen == true ? 180 : 0))
                        .dsAnimates(.standard, value: titleOpen == true)
                }
                .padding(.trailing, fillsRow ? 0 : theme.space.xs)
                .frame(maxWidth: fillsRow ? .infinity : nil, alignment: align == .center ? .center : .leading)
                .modifier(DSTitleInSystemButton(radius: isSystem ? radius : nil))
            }
            .modifier(DSTitlePress(box: isSystem ? nil : DSBox(theme.fill(.ghost), radius: radius)))
            .accessibilityAddTraits(.isHeader)
            .accessibilityValue(titleOpen.map { $0 ? titleOpenValue : titleClosedValue } ?? "")
            .dsHooksFocus(radius: radius, activate: titleAction)
            .modifier(DSTouchReach(gap: isLarge ? nil : touchGaps.title))
        } else {
            words
        }
    }

    private var titleMark: CGFloat { style.between("titleMark") ?? theme.size.iconSm }
    /// What the mark and the gap before it take of the title's room.
    private var titleMarkRoom: CGFloat { titleAction == nil ? 0 : titleMark + theme.space.xs }

    private var touchGaps: DSTopBarTouchGaps {
        let look = rowLook(isCentered: false)
        return DSTopBarTouchGaps(leading: look.leadingGap, trailing: look.trailingGap, actions: look.gap, titleIsButton: titleAction != nil && title != nil && !hasOwnMiddle)
    }

    private var hasCircles: Bool { isOnPicture || style.option("actionFill", as: ActionFill.self) == .tonal }

    private var look: DSBarButtonLook {
        let glyph: DSBarGlyph = switch style.option("actionGlyph", as: ActionGlyph.self) {
        case _ where isOnPicture: pictureGlyph
        case .auto: hasCircles ? .medium : .small
        case .iconMd: .medium
        case .iconLg: .large
        case .iconXl: .extraLarge
        }
        return DSBarButtonLook(circle: hasCircles ? style.size("actionSize") : nil, stroke: style.stroke("actionStroke"), glyph: glyph, isGlass: !isOnPicture && side == nil && style.isGlass("actionMaterial", in: glassRoom), isOnPicture: isOnPicture)
    }

    /// Moves a plain icon button out so its glyph, not its empty frame, lines up with the page edge. The
    /// edge of a circle is visible and stays on it.
    private var hang: CGFloat { hasCircles ? 0 : bareHang }
    private var bareHang: CGFloat { (look.glyph.length(theme) - (look.circle ?? theme.component("iconButton").size("sizeCompact"))) / 2 }

    /// Drawn as its own look says, and not as this bar's settings.
    private func hasOwnLook(_ action: DSBarAction) -> Bool { isOnPicture || theme.defines(action.look, of: "iconButton") }

    private func rowLook(isCentered: Bool) -> DSTopBarRow.Look {
        let auto = hasCircles || actionsContent != nil ? theme.space.sm : theme.space.xs
        let hasLabels = leadingContent != nil || actionsContent != nil
        return DSTopBarRow.Look(
            isCentered: isCentered,
            gap: actionGap ?? auto,
            leadingGap: leadingGap ?? (leadingContent != nil || hasCircles || leadingGlyph != nil && leadingHasShape || search != nil ? theme.space.sm : theme.space.xs),
            trailingGap: theme.space.sm,
            lineGap: hasLabels ? theme.space.xs : nil
        )
    }

    /// On a picture the discs stand as those of a Media Header do in every style.
    private var actionGap: CGFloat? {
        switch style.option("actionGap", as: ActionGap.self) {
        case _ where isOnPicture: nil
        case .auto: nil
        case .sm: theme.space.sm
        case .md: theme.space.md
        case .lg: theme.space.lg
        case .xl: theme.space.xl
        }
    }

    /// Before a title only: a search keeps its own.
    private var leadingGap: CGFloat? {
        switch style.option("leadingGap", as: LeadingGap.self) {
        case _ where search != nil: nil
        case .auto: nil
        case .md: theme.space.md
        case .lg: theme.space.lg
        }
    }

    private var leadingSide: some View {
        Group {
            if let leadingContent {
                leadingContent.environment(\.dsBarButtonHeight, look.circle).environment(\.dsBarLead, look)
            } else if let glyph = leadingGlyph {
                let action = DSBarAction(
                    glyph, label: leadingLabel, emphasis: isOnPicture ? .secondary : leadingAction.emphasis, look: leadingAction.look, badge: leadingAction.badge,
                    action: leading == .back ? paneBack?.action ?? onLeading : onLeading
                )
                DSBarActionButton(action, look: look).padding(.leading, leadingHasShape || isOnPicture ? 0 : hasOwnLook(action) ? bareHang : hang)
            }
        }
        .environment(\.dsBarGlyph, look.glyph)
        .environment(\.dsKeepsGlyphColor, true)
        .modifier(DSTouchReach(gap: touchGaps.leading))
        .layoutValue(key: DSTopBarSide.self, value: .leading)
    }

    /// Whether the button of `leading` has a shape of its own at rest, which then stands on the page's text edge.
    private var leadingHasShape: Bool { !isOnPicture && [.primary, .secondary].contains(leadingAction.emphasis) }

    private var trailingSide: some View {
        Group {
            let joined = joinedActions
            ForEach(actions.indices, id: \.self) { index in
                if index == joined.first {
                    capsule(joined)
                } else if !joined.contains(index) {
                    let action = isOnPicture ? actions[index].quiet : actions[index]
                    let hangs = side != .leading && index == actions.count - 1 && actionsContent == nil && [.tertiary, .danger].contains(action.emphasis)
                    DSBarActionButton(action, look: look).padding(.trailing, hangs ? hasOwnLook(action) ? bareHang : hang : 0)
                }
            }
            actionsContent.environment(\.dsBarButtonHeight, look.circle)
        }
        .environment(\.dsBarGlyph, look.glyph)
        .environment(\.dsKeepsGlyphColor, true)
        .dsTouchGap(horizontal: touchGaps.actions)
        .layoutValue(key: DSTopBarSide.self, value: .trailing)
    }

    private var leadingGlyph: DSGlyph? {
        switch leading {
        case .none: nil
        case .back where paneBack?.isShown == false: nil
        case .menu where hasSide: nil
        case .back: style.option("backGlyph", as: BackGlyph.self) == .chevron ? .chevronLeft : .arrowLeft
        case .close: .close
        case .menu: .menu
        }
    }

    /// The places of the actions that share a capsule. A primary action and one with a look of its own stand out, and one
    /// action alone is a plain circle.
    private var joinedActions: [Int] {
        guard hasCircles, !isOnPicture, style.option("actionGroup", as: ActionGroup.self) == .joined else { return [] }
        let quiet = actions.indices.filter { actions[$0].emphasis != .primary && !hasOwnLook(actions[$0]) }
        return quiet.count > 1 ? quiet : []
    }

    private func capsule(_ places: [Int]) -> some View {
        var look = look
        look.isInCapsule = true
        return HStack(spacing: 0) {
            ForEach(Array(places.enumerated()), id: \.element) { index, place in
                DSBarActionButton(actions[place], look: look).dsPreviewState(previewState, onItem: index)
            }
        }
        .dsTouchGap(horizontal: 0)
        .dsBox(DSBox(theme.fill(.sunken, stroke: look.stroke), radius: theme.shape.full).glass(look.isGlass, holds: .glyphs))
    }
}

/// What the `leading` button of a Top Bar has beyond its glyph. With a `look` that the style defines it is drawn as its
/// emphasis and that look say, and not as the bar's own settings do, as an action is.
public struct DSTopBarLeadingAction {
    let emphasis: DSIconButton.Emphasis
    let look: DSIconButtonLook?
    let badge: DSBadge?

    public init(emphasis: DSIconButton.Emphasis = .tertiary, look: DSIconButtonLook? = nil, badge: DSBadge? = nil) {
        self.emphasis = emphasis
        self.look = look
        self.badge = badge
    }
}

/// How a title that is a button is pressed. Nil is the platform's own plain button.
private struct DSTitlePress: ViewModifier {
    let box: DSBox?
    func body(content: Content) -> some View { if let box { content.buttonStyle(.dsPressable(box)) } else { content.buttonStyle(.plain) } }
}

private struct DSTitleInSystemButton: ViewModifier {
    let radius: CGFloat?
    func body(content: Content) -> some View { if let radius { content.dsInSystemButton(radius: radius) } else { content } }
}

/// How far apart the parts of a bar's row are to a touch. Each area grows up to the middle of its gap, so that no two overlap. A title that is no
/// button takes no touch, and limits nothing.
struct DSTopBarTouchGaps: Equatable {
    /// Nil where nothing is near.
    let leading, title: CGFloat?
    let actions: CGFloat

    /// The gaps as they are drawn: before the title, after it, and between two actions.
    init(leading: CGFloat, trailing: CGFloat, actions: CGFloat, titleIsButton: Bool) {
        self.leading = titleIsButton ? leading : nil
        title = titleIsButton ? min(leading, trailing) : nil
        self.actions = titleIsButton ? min(actions, trailing) : actions
    }
}

private struct DSTouchReach: ViewModifier {
    let gap: CGFloat?

    func body(content: Content) -> some View {
        content.transformEnvironment(\.dsTouchReach) { if let gap { $0 = CGSize(width: gap / 2, height: .infinity) } }
    }
}

/// Keeps the parts together, so that their order for VoiceOver counts among them only.
private struct DSContained: ViewModifier {
    let isOn: Bool
    func body(content: Content) -> some View { if isOn { content.accessibilityElement(children: .contain) } else { content } }
}

/// The title, after the dot of its state when it has one.
private struct DSTopBarTitle: View {
    let title: String
    let text: DSTextStyle
    let status: DSStatusLabel.Tone?
    @Environment(\.dsTheme) private var theme

    var body: some View {
        let words = DSWords(title, text).dsTitleInk(text).accessibilityAddTraits(.isHeader)
        if let status {
            HStack(alignment: .firstTextBaseline, spacing: theme.space.sm) {
                // A title has no pill round it, so a style with pills shows the dot.
                if theme.component("statusLabel").option("marker", as: DSStatusLabel.Marker.self) != .none {
                    // In the middle of the small letters, on the first line of a long title.
                    DSStatusDot(color: theme.marker(status), isPulsing: status == .working)
                        .alignmentGuide(.firstTextBaseline) { $0[VerticalAlignment.center] + text.size * 0.26 }
                }
                words.foregroundStyle(theme.marker(status))
            }
            // One element, also where the bar says that its titles are not hidden, which would bring the dot out.
            .accessibilityElement(children: .combine)
        } else {
            words
        }
    }
}

/// The titles, then the title written whole and cut short. Asks for the width of the shorter of those two.
private struct DSReadableTitle: Layout {
    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let needed = subviews.dropFirst().map { $0.sizeThatFits(.unspecified).width }.min() ?? 0
        let width = proposal.width ?? needed
        let size = subviews[0].sizeThatFits(ProposedViewSize(width: width, height: proposal.height))
        // Never less than was asked for, or it would not fit in its own width.
        return CGSize(width: proposal.width == nil ? needed : max(size.width, min(needed, width)), height: size.height)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: ProposedViewSize(bounds.size)) }
    }
}

/// As wide as the narrowest of its parts.
private struct DSNarrowest: Layout {
    func sizeThatFits(proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let sizes = subviews.map { $0.sizeThatFits(.unspecified) }
        return CGSize(width: sizes.map(\.width).min() ?? 0, height: sizes.map(\.height).max() ?? 0)
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        for subview in subviews { subview.place(at: bounds.origin, proposal: .unspecified) }
    }
}

/// A row whose buttons grow with the text size as far as its ideal width leaves them room, in steps of a few units.
private struct DSGrowingWhileItFits<Row: View>: View {
    let isOn: Bool
    /// Of its buttons at the usual text size.
    let side: CGFloat
    @ViewBuilder let row: Row
    @DSIconScale private var iconScale

    private static var step: CGFloat { 4 }

    var body: some View {
        if isOn, iconScale > 1 {
            let steps = Int((side * (iconScale - 1) / Self.step).rounded(.up))
            ViewThatFits(in: .horizontal) {
                ForEach((0 ... max(1, steps)).reversed(), id: \.self) { step in
                    row.environment(\.dsIconGrowth, 1 + (iconScale - 1) * CGFloat(step) / CGFloat(max(1, steps)))
                }
            }
        } else {
            row
        }
    }
}

/// The parts of a bar's row, by the side they are on.
private struct DSTopBarSide: LayoutValueKey {
    /// `measure` is as wide as the title has to be before a Button keeps its label.
    enum Side { case leading, title, trailing, measure }
    static let defaultValue = Side.title
}

/// The leading buttons, the title and the trailing buttons in a row. A centred title sits in the middle of the
/// bar and gives way only when a side needs the room.
private struct DSTopBarRow: Layout {
    struct Look {
        let isCentered: Bool
        /// Between two buttons.
        let gap: CGFloat
        /// Between the title and each side.
        let leadingGap, trailingGap: CGFloat
        /// Between the row and the trailing buttons, which go under it when both sides do not fit in one. Nil keeps one row.
        let lineGap: CGFloat?
        /// Without a width of its own the row is as wide as the title needs to be read, and not as all of it.
        var asksForReadableTitle = false
    }

    let look: Look

    private struct Plan {
        /// The size of each part. The title has none yet.
        var sizes: [CGSize]
        var title: Int?
        var leading, trailing: [Int]
        /// Where the title starts, and the width left for it.
        var titleStart, room: CGFloat
        /// The trailing buttons by line. More than one row when `wraps`.
        var lines: [DSFlow.Line]
        var wraps: Bool
    }

    private func plan(_ subviews: Subviews, width: CGFloat) -> Plan {
        func side(_ side: DSTopBarSide.Side) -> [Int] { subviews.indices.filter { subviews[$0][DSTopBarSide.self] == side } }
        let leading = side(.leading), trailing = side(.trailing), title = side(.title).first
        var sizes = subviews.indices.map { $0 == title ? .zero : subviews[$0].sizeThatFits(.unspecified) }
        func line(_ places: [Int]) -> CGFloat { places.map { sizes[$0].width }.reduce(0, +) + look.gap * CGFloat(max(0, places.count - 1)) }
        let readable = side(.measure).first.map { sizes[$0].width }
        func fits(title: CGFloat?) -> Bool {
            let between = title.map { (leading.isEmpty ? 0 : look.leadingGap) + $0 + (trailing.isEmpty ? 0 : look.trailingGap) }
            return line(leading) + (between ?? (leading.isEmpty || trailing.isEmpty ? 0 : look.trailingGap)) + line(trailing) <= width + 0.01
        }
        var labelled = Set((leading + trailing).filter { subviews[$0][DSHasLabel.self] })

        if look.lineGap != nil {
            let fromTheEnd: [Int] = (leading + trailing).reversed()
            let givesWay: [Int] = [DSLabelDropOrder.first, .last].flatMap { order in
                fromTheEnd.filter { subviews[$0][DSLabelDrop.self] == order }
            }
            for index in givesWay {
                if fits(title: readable) { break }
                labelled.remove(index)
                sizes[index] = subviews[index].sizeThatFits(ProposedViewSize(width: 0, height: nil))
            }
        }
        // Beside glyphs only, the title takes what is left.
        let wraps = look.lineGap != nil && !fits(title: labelled.isEmpty ? nil : readable)
        if wraps {
            // Only a button wider than the bar has to wrap inside itself.
            for index in trailing where sizes[index].width > width { sizes[index] = subviews[index].sizeThatFits(ProposedViewSize(width: width, height: nil)) }
        }
        let start = leading.isEmpty ? 0 : line(leading) + look.leadingGap
        let end = wraps || trailing.isEmpty ? 0 : line(trailing) + look.trailingGap
        return Plan(
            sizes: sizes, title: title, leading: leading, trailing: trailing, titleStart: start, room: max(0, width - start - end),
            lines: DSFlow.lines(trailing.map { sizes[$0] }, width: wraps ? width : .infinity, gap: look.gap), wraps: wraps
        )
    }

    private func trailingHeight(_ plan: Plan) -> CGFloat {
        plan.lines.map(\.size.height).reduce(0, +) + look.gap * CGFloat(max(0, plan.lines.count - 1))
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
        let width = proposal.width ?? {
            let plan = plan(subviews, width: .infinity)
            let end = plan.lines.first.map { $0.size.width + look.trailingGap } ?? 0
            let title = look.asksForReadableTitle ? subviews.first { $0[DSTopBarSide.self] == .measure } : nil
            return plan.titleStart + ((title ?? plan.title.map { subviews[$0] })?.sizeThatFits(.unspecified).width ?? 0) + end
        }()
        let plan = plan(subviews, width: width)
        let title = plan.title.map { subviews[$0].sizeThatFits(ProposedViewSize(width: plan.room, height: nil)).height } ?? 0
        let row = plan.leading.map { plan.sizes[$0].height }.reduce(title, max), trailing = trailingHeight(plan)
        return CGSize(width: width, height: plan.wraps ? row + (look.lineGap ?? 0) + trailing : max(row, trailing))
    }

    func placeSubviews(in bounds: CGRect, proposal _: ProposedViewSize, subviews: Subviews, cache _: inout ()) {
        let plan = plan(subviews, width: bounds.width), trailing = trailingHeight(plan)
        let middle = bounds.minY + (plan.wraps ? bounds.height - trailing - (look.lineGap ?? 0) : bounds.height) / 2
        func place(_ index: Int, x: CGFloat, middle: CGFloat) {
            subviews[index].place(at: CGPoint(x: x, y: middle), anchor: .leading, proposal: ProposedViewSize(plan.sizes[index]))
        }

        var x = bounds.minX
        for index in plan.leading {
            place(index, x: x, middle: middle)
            x += plan.sizes[index].width + look.gap
        }
        if let index = plan.title {
            let title = min(plan.room, subviews[index].sizeThatFits(ProposedViewSize(width: plan.room, height: nil)).width)
            let centered = min(max((bounds.width - title) / 2, plan.titleStart), plan.titleStart + plan.room - title)
            subviews[index].place(
                at: CGPoint(x: bounds.minX + (look.isCentered ? centered : plan.titleStart), y: middle),
                anchor: .leading,
                proposal: ProposedViewSize(width: look.isCentered ? title : plan.room, height: nil)
            )
        }
        var y = plan.wraps ? bounds.maxY - trailing : middle - trailing / 2
        for line in plan.lines {
            var x = bounds.maxX - line.size.width
            for item in line.items {
                place(plan.trailing[item], x: x, middle: y + line.size.height / 2)
                x += plan.sizes[plan.trailing[item]].width + look.gap
            }
            y += line.size.height + look.gap
        }
    }
}

extension EnvironmentValues {
    /// The height of the compact Buttons in a scrolling Button Group, or in a Top Bar whose icon buttons have circles.
    @Entry var dsBarButtonHeight: CGFloat?
    /// The size of a Top Bar's glyphs. In such a bar a Button with a glyph can drop its label.
    @Entry var dsBarGlyph: DSBarGlyph?
    /// For an Icon Button that a screen puts in the leading place of a Top Bar.
    @Entry var dsBarLead: DSBarButtonLook?
}
