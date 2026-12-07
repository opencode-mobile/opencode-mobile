import SwiftUI

private let listItemCornerRadius: CGFloat = 8
/// Plain-style selection and press highlights are inset from the row edges so they
/// read as a compact rounded highlight; the row frame and tap target are unchanged.
private let listItemSelectionHorizontalInset: CGFloat = 8
private let listItemSelectionVerticalInset: CGFloat = 2
private let listItemSelectionCornerRadius: CGFloat = 12
private let listItemLetterBadgeSize: CGFloat = 32
private let listItemLetterGlyphSize: CGFloat = 14
private let listItemLetterStatusDotSize: CGFloat = 10
private let listItemIconDecoratorSize: CGFloat = 24
private let listItemIconCircleGlyphSize: CGFloat = 16
private let listItemSubtitleIconSize: CGFloat = 12
private let listItemVerticalPadding: CGFloat = 12
private let listItemTitleSubtitleSpacing: CGFloat = 2
private let listItemMetaSpacing: CGFloat = 4
private let listItemCompactBadgeSize: CGFloat = 32
private let listItemCompactGlyphSize: CGFloat = 13
private let listItemCompactStatusDotSize: CGFloat = 8
private let listItemCompactStatusRingWidth: CGFloat = 2.5
/// Moves the ringed dot from the frame corner onto the badge's edge at 45 degrees.
private let listItemCompactStatusDotOffset: CGFloat = 2
private let listItemCompactHeight: CGFloat = 66
private let listItemCompactLineSpacing: CGFloat = 5
private func listItemCompactTitleFont(_ scale: CGFloat) -> Font { Font.system(size: 16 * scale, weight: .medium) }
private func listItemCompactEmphasizedTitleFont(_ scale: CGFloat) -> Font {
    Font.system(size: 16 * scale, weight: .semibold)
}
private func listItemCompactPathFont(_ scale: CGFloat) -> Font { Font.system(size: 13.5 * scale, weight: .regular) }
private let listItemCompactPathSpacing: CGFloat = 5
/// Same size as the path beside it, one weight up.
private func listItemCompactStatusFont(_ scale: CGFloat) -> Font { Font.system(size: 13.5 * scale, weight: .semibold) }
/// The shortest the line text is cut to before a `secondaryTag` is dropped instead.
private let listItemSecondLineMinimumWidth: CGFloat = 48
private let listItemPulseDuration: Double = 1.2
private let listItemPulseMinOpacity: Double = 0.3
private let listItemPressedScale: CGFloat = 0.965
private let listItemPopPeakScale: CGFloat = 1.035
private let listItemPressAnimation = Animation.easeOut(duration: 0.12)
private let listItemPopAnimation = Animation.spring(response: 0.28, dampingFraction: 0.52)
private let listItemPopSettleAnimation = Animation.spring(response: 0.34, dampingFraction: 0.72)

enum OpenCodeListItemStyle {
    case plain
    case card
}

enum OpenCodeListItemVariant {
    /// Title, then up to two lines of subtitle and detail, with time and status stacked on the right.
    case standard
    /// Fixed two-line row: title and caption, then a path and a coloured status label.
    case compact
}

/// Line 2 of a compact row: `primary / secondary`. When both do not fit, the primary keeps its
/// width if it fits in 40% of the line, else the secondary keeps its width if it fits in 60%,
/// else they split 40/60. The secondary is cut in the middle.
struct OpenCodeListItemPath: Equatable {
    let primary: String
    let secondary: String?
    /// Set when the secondary no longer exists: it is struck through and VoiceOver hears this
    /// note after it (for example "worktree removed").
    let secondaryRemovedNote: String?

    init(primary: String, secondary: String? = nil, secondaryRemovedNote: String? = nil) {
        self.primary = primary
        self.secondary = secondary?.isEmpty == true ? nil : secondary
        self.secondaryRemovedNote = secondaryRemovedNote
    }
}

/// Accessibility identifiers of `OpenCodeListItem` parts.
enum OpenCodeListItemIdentifiers {
    static let secondaryTag = "listItemSecondaryTag"
}

/// Width sharing of a row's second line when it carries a `secondaryTag`: the status keeps its
/// width, the tag keeps its whole width, and the line text is cut first. When the line text would
/// be cut below `lineMinimum` (or its own width, if shorter), the tag is dropped instead of cut.
nonisolated enum OpenCodeListItemSecondLineSplit {
    /// A `tag` of 0 means the tag is dropped and the line text takes its room.
    struct Widths: Equatable {
        let line: CGFloat
        let tag: CGFloat

        var showsTag: Bool { tag > 0 }
    }

    /// `available` excludes the gaps between the parts except the tag's `tagGap`; `line` is the
    /// most the line text takes.
    static func widths(
        line: CGFloat,
        status: CGFloat,
        tag: CGFloat,
        tagGap: CGFloat,
        lineMinimum: CGFloat,
        available: CGFloat
    ) -> Widths {
        let room = max(0, available - status)
        let lineBeside = room - tagGap - tag
        if tag > 0, lineBeside >= min(lineMinimum, line) {
            return Widths(line: min(line, lineBeside), tag: tag)
        }
        return Widths(line: min(line, room), tag: 0)
    }
}

/// Width sharing of an `OpenCodeListItemPath` line.
nonisolated enum OpenCodeListItemPathSplit {
    static let primaryShare: CGFloat = 0.4
    static let secondaryShare: CGFloat = 0.6

    /// Width given to the primary part; the secondary takes what is left.
    static func primaryWidth(primary: CGFloat, secondary: CGFloat, available: CGFloat) -> CGFloat {
        guard available > 0 else { return 0 }
        if primary + secondary <= available { return primary }
        if primary <= available * primaryShare { return primary }
        if secondary <= available * secondaryShare { return available - secondary }
        return available * primaryShare
    }
}

enum OpenCodeListItemSubtitleTone {
    case secondary
    /// Quieter than `secondary`, for the detail line under the subtitle.
    case tertiary
    case addition
    case deletion
    /// Something that no longer exists (a removed worktree): weaker and struck through.
    case removed
}

struct OpenCodeListItemSubtitleSegment: Equatable {
    let text: String
    let tone: OpenCodeListItemSubtitleTone
    /// Small glyph drawn inline before `text`, such as the branch icon.
    let icon: OpenCodeIcon?

    init(text: String, tone: OpenCodeListItemSubtitleTone, icon: OpenCodeIcon? = nil) {
        self.text = text
        self.tone = tone
        self.icon = icon
    }
}

enum OpenCodeListItemStatusTone: Equatable {
    case interactive
    case success
    case warning
    case error
    case info
    case stale
}

struct OpenCodeListItemStatus: Equatable {
    let text: OpenCodeText
    let tone: OpenCodeListItemStatusTone
}

/// How a standard row's title and subtitle use the width they have.
enum OpenCodeListItemTextFlow {
    /// One line each, ending in an ellipsis. `.card` rows name a setting or destination, so
    /// their title and plain subtitle wrap instead, keeping longer translations whole.
    case singleLine
    /// Every word shows, for rows whose text is the choice being made. The start decorator stays
    /// beside the first line. Put these rows in a container that scrolls.
    case wrapped

    fileprivate var lineLimit: Int? {
        switch self {
        case .singleLine: 1
        case .wrapped: nil
        }
    }

    fileprivate var rowAlignment: VerticalAlignment {
        switch self {
        case .singleLine: .center
        case .wrapped: .top
        }
    }
}

/// Built-in trailing control. Custom trailing views stay available for anything else.
enum OpenCodeListItemAccessory {
    /// Navigation chevron. The row action owns the tap.
    case disclosure
    /// Switch. The row should not also take a tap action.
    case toggle(isOn: Binding<Bool>, accessibilityLabel: OpenCodeText)
}

struct OpenCodeListItem<Trailing: View>: View {
    let variant: OpenCodeListItemVariant
    let title: OpenCodeText
    /// Part of the title to highlight, such as a search match. Indexes the resolved title.
    let titleHighlight: Range<String.Index>?
    /// Compact rows: semibold title, such as an unread finish. Standard titles are always semibold.
    let emphasized: Bool
    let subtitle: OpenCodeText?
    let subtitleSegments: [OpenCodeListItemSubtitleSegment]?
    /// Optional third line under the subtitle, such as a branch. Truncates on its own.
    let detailSegments: [OpenCodeListItemSubtitleSegment]?
    /// Compact rows: line 2 as `primary / secondary`, in place of the subtitle.
    let path: OpenCodeListItemPath?
    let status: OpenCodeListItemStatus?
    let caption: OpenCodeText?
    /// Small tag after the title, such as "git". The title truncates first; the tag stays.
    let titleTag: OpenCodeText?
    /// Small tag at the end of the second line, after the status, such as "Removed from
    /// Recents". It is cut before the line's text and status; the title never gives way to it.
    let secondaryTag: OpenCodeText?
    /// Accent "New" badge after the title, for a feature the person has not opened yet.
    let isNew: Bool
    let selected: Bool
    let enabled: Bool
    let style: OpenCodeListItemStyle
    /// Standard rows only; compact rows keep their two fixed lines.
    let textFlow: OpenCodeListItemTextFlow
    let startDecorator: StartDecorator
    let accessory: OpenCodeListItemAccessory?
    let action: (() -> Void)?
    let onLongPress: (() -> Void)?
    @ViewBuilder let trailing: () -> Trailing
    /// Content under the row inside the same card, below a divider. It takes its own taps;
    /// the row action stays on the row above it.
    let footer: AnyView?

    @State private var isPressing = false
    @State private var popScale: CGFloat = 1
    /// Region text scale (#1044): type, the letter badge and the compact row height follow it.
    @Environment(\.openCodeTextScale) private var textScale

    init(
        variant: OpenCodeListItemVariant = .standard,
        title: OpenCodeText,
        titleHighlight: Range<String.Index>? = nil,
        emphasized: Bool = false,
        subtitle: OpenCodeText? = nil,
        subtitleSegments: [OpenCodeListItemSubtitleSegment]? = nil,
        detailSegments: [OpenCodeListItemSubtitleSegment]? = nil,
        path: OpenCodeListItemPath? = nil,
        status: OpenCodeListItemStatus? = nil,
        caption: OpenCodeText? = nil,
        titleTag: OpenCodeText? = nil,
        secondaryTag: OpenCodeText? = nil,
        isNew: Bool = false,
        selected: Bool = false,
        enabled: Bool = true,
        style: OpenCodeListItemStyle = .plain,
        textFlow: OpenCodeListItemTextFlow = .singleLine,
        startDecorator: StartDecorator = .none,
        accessory: OpenCodeListItemAccessory? = nil,
        action: (() -> Void)? = nil,
        onLongPress: (() -> Void)? = nil,
        @ViewBuilder trailing: @escaping () -> Trailing = { EmptyView() },
        footer: AnyView? = nil
    ) {
        precondition(subtitle == nil || subtitleSegments == nil, "List Item accepts either a plain subtitle or semantic segments")
        self.variant = variant
        self.title = title
        self.titleHighlight = titleHighlight
        self.emphasized = emphasized
        self.subtitle = subtitle
        self.subtitleSegments = subtitleSegments
        self.detailSegments = detailSegments?.isEmpty == true ? nil : detailSegments
        self.path = path
        self.status = status
        self.caption = caption
        self.titleTag = titleTag?.isEmpty == true ? nil : titleTag
        self.secondaryTag = secondaryTag?.isEmpty == true ? nil : secondaryTag
        self.isNew = isNew
        self.selected = selected
        self.enabled = enabled
        self.style = style
        self.textFlow = textFlow
        self.startDecorator = startDecorator
        self.accessory = accessory
        self.action = action
        self.onLongPress = onLongPress
        self.trailing = trailing
        self.footer = footer
    }

    var body: some View {
        if let footer {
            VStack(spacing: 0) {
                row
                Rectangle()
                    .fill(OpenCodeColors.borderWeakerBase)
                    .frame(height: 1)
                    .padding(.horizontal, style == .card ? 0 : 16)
                footer
                    .padding(.horizontal, 16)
                    .padding(.vertical, 12)
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .background {
                if style == .card {
                    RoundedRectangle(cornerRadius: listItemCornerRadius)
                        .fill(OpenCodeColors.surfaceBase)
                }
            }
            .clipShape(RoundedRectangle(cornerRadius: listItemCornerRadius))
            .overlay {
                if style == .card {
                    RoundedRectangle(cornerRadius: listItemCornerRadius)
                        .stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1)
                }
            }
        } else {
            row
        }
    }

    private var row: some View {
        rowBody
            .openCodeKeyboardFocusable(focusRing, enabled: enabled && keyboardActivate != nil, activate: keyboardActivate)
            // Right-click opens what a long-press opens.
            .openCodeSecondaryClick(enabled ? onLongPress : nil)
    }

    /// Return / Space: the row action; a toggle row flips its switch; a row with
    /// only a long-press runs that (its actions menu).
    private var keyboardActivate: (() -> Void)? {
        if let action { return action }
        if case let .toggle(isOn, _) = accessory { return { isOn.wrappedValue.toggle() } }
        return onLongPress
    }

    /// Plain rows ring the same inset highlight as selection; cards ring their border.
    private var focusRing: OpenCodeFocusRingShape {
        switch style {
        case .plain:
            .insetRoundedRectangle(
                cornerRadius: listItemSelectionCornerRadius,
                horizontalInset: listItemSelectionHorizontalInset,
                verticalInset: listItemSelectionVerticalInset
            )
        case .card:
            .roundedRectangle(cornerRadius: listItemCornerRadius)
        }
    }

    @ViewBuilder
    private var rowBody: some View {
        Group {
            if let onLongPress {
                // Gestures must sit above Text in an overlay. Putting onTap/onLongPress
                // directly on `content` lets Text claim the touch, so long-press only
                // works on padding/Spacer (background) and fails on the title/subtitle.
                content
                    .background { pressHighlight }
                    .scaleEffect(rowScale)
                    .animation(listItemPressAnimation, value: isPressing)
                    .animation(listItemPopAnimation, value: popScale)
                    .overlay {
                        Color.clear
                            .contentShape(Rectangle())
                            .onTapGesture {
                                guard enabled else { return }
                                action?()
                            }
                            .onLongPressGesture(
                                minimumDuration: 0.42,
                                maximumDistance: 18,
                                pressing: { pressing in
                                    guard enabled else { return }
                                    isPressing = pressing
                                    if pressing {
                                        OpenCodeHaptics.prepareContextAction()
                                    }
                                },
                                perform: {
                                    guard enabled else { return }
                                    isPressing = false
                                    triggerContextActionPop()
                                    OpenCodeHaptics.contextAction()
                                    onLongPress()
                                }
                            )
                    }
                    .allowsHitTesting(enabled)
                    .accessibilityAddTraits(.isButton)
            } else if let action {
                Button(action: action) {
                    content
                }
                .buttonStyle(OpenCodeListItemPressStyle(enabled: enabled, style: style))
                .disabled(!enabled)
            } else {
                content
            }
        }
    }

    private var rowScale: CGFloat {
        if isPressing { return listItemPressedScale }
        return popScale
    }

    @ViewBuilder
    private var pressHighlight: some View {
        if isPressing || popScale != 1 {
            listItemHighlightShape(style: style)
                .fill(OpenCodeColors.surfaceRaisedBase.opacity(isPressing ? 0.92 : 0.55))
        }
    }

    private func triggerContextActionPop() {
        popScale = listItemPressedScale
        withAnimation(listItemPopAnimation) {
            popScale = listItemPopPeakScale
        }
        Task { @MainActor in
            try? await Task.sleep(nanoseconds: 90_000_000)
            withAnimation(listItemPopSettleAnimation) {
                popScale = 1
            }
        }
    }

    /// The title, with `titleHighlight` on an interactive tint in the strong text colour.
    private var titleText: Text {
        guard let titleHighlight,
              let highlighted = Self.highlightedTitle(title.resolved, range: titleHighlight, enabled: enabled)
        else { return Text(openCode: title) }
        return Text(highlighted)
    }

    /// Nil when `range` is empty or does not fall on the title's characters.
    static func highlightedTitle(_ title: String, range: Range<String.Index>, enabled: Bool = true) -> AttributedString? {
        guard !range.isEmpty, range.lowerBound >= title.startIndex, range.upperBound <= title.endIndex else { return nil }
        var attributed = AttributedString(title)
        guard let lower = AttributedString.Index(range.lowerBound, within: attributed),
              let upper = AttributedString.Index(range.upperBound, within: attributed),
              lower < upper
        else { return nil }
        attributed[lower ..< upper].backgroundColor = OpenCodeColors.interactive.opacity(enabled ? 0.22 : 0.10)
        attributed[lower ..< upper].foregroundColor = enabled ? OpenCodeColors.textStrong : OpenCodeColors.textWeaker
        return attributed
    }

    private var hasMeta: Bool {
        status != nil || (caption?.isEmpty == false)
    }

    private var content: some View {
        rowContent
            .frame(maxWidth: .infinity, alignment: .leading)
            .contentShape(Rectangle())
            .padding(.horizontal, 16)
            .padding(.vertical, variant == .compact ? 0 : listItemVerticalPadding * min(textScale, 1))
            .frame(height: variant == .compact ? listItemCompactHeight * textScale : nil)
            .background {
                containerBackground
            }
            .overlay {
                // With a footer the outer card draws the border around both.
                if style == .card, footer == nil {
                    RoundedRectangle(cornerRadius: listItemCornerRadius)
                        .stroke(OpenCodeColors.borderWeakerBase, lineWidth: 1)
                }
            }
            .opacity(enabled ? 1 : 0.7)
    }

    @ViewBuilder
    private var rowContent: some View {
        switch variant {
        case .standard: standardContent
        case .compact: compactContent
        }
    }

    private var compactContent: some View {
        HStack(alignment: .center, spacing: 12) {
            startDecoratorContent

            VStack(alignment: .leading, spacing: listItemCompactLineSpacing * textScale) {
                HStack(spacing: 8) {
                    titleText
                        .font(emphasized ? listItemCompactEmphasizedTitleFont(textScale) : listItemCompactTitleFont(textScale))
                        .foregroundStyle(enabled ? OpenCodeColors.textStrong : OpenCodeColors.textWeaker)
                        .lineLimit(1)
                        .frame(maxWidth: .infinity, alignment: .leading)
                    if let caption, !caption.isEmpty {
                        Text(openCode: caption)
                            .font(OpenCodeTypography.Style.caption.font(scale: textScale).monospacedDigit())
                            .foregroundStyle(enabled ? OpenCodeColors.textWeak : OpenCodeColors.textWeaker)
                            .lineLimit(1)
                            .fixedSize()
                    }
                }

                if let secondaryTag {
                    // The status and tag sit at the end of the line, as the status does alone. The
                    // line text is cut first; below its minimum the tag is dropped, never cut.
                    ViewThatFits(in: .horizontal) {
                        OpenCodeListItemSecondLineLayout(spacing: 8, hasStatus: status != nil, fillsWidth: true) {
                            compactSecondLine
                            if let status {
                                compactStatusLabel(status)
                            }
                            secondaryTagView(secondaryTag)
                        }
                        compactSecondLineRow
                            .overlay(alignment: .trailing) { droppedSecondaryTag(secondaryTag) }
                    }
                } else {
                    compactSecondLineRow
                }
            }

            trailing()
                .foregroundStyle(OpenCodeColors.iconStrongBase)

            accessoryView
        }
    }

    private var compactSecondLineRow: some View {
        HStack(spacing: 8) {
            compactSecondLine
                .frame(maxWidth: .infinity, alignment: .leading)
            if let status {
                compactStatusLabel(status)
                    .fixedSize()
            }
        }
    }

    @ViewBuilder
    private var compactSecondLine: some View {
        if let path {
            OpenCodeListItemPathLine(path: path, enabled: enabled, scale: textScale)
        } else if let subtitleSegments {
            semanticSubtitle(subtitleSegments)
                .font(listItemCompactPathFont(textScale))
                .lineLimit(1)
        } else if let subtitle {
            Text(openCode: subtitle)
                .font(listItemCompactPathFont(textScale))
                .foregroundStyle(enabled ? OpenCodeColors.textBase : OpenCodeColors.textWeaker)
                .lineLimit(1)
        } else {
            // Keeps a `secondaryTag` in its slot when there is no path or subtitle.
            Color.clear.frame(width: 0, height: 0)
        }
    }

    private var textLineLimit: Int? {
        style == .card ? nil : textFlow.lineLimit
    }

    private var standardContent: some View {
        HStack(alignment: textFlow.rowAlignment, spacing: 12) {
            startDecoratorContent

            VStack(alignment: .leading, spacing: listItemTitleSubtitleSpacing * textScale) {
                HStack(spacing: 6) {
                    titleText
                        .font(OpenCodeTypography.Style.body.font(scale: textScale).weight(.semibold))
                        .foregroundStyle(enabled ? OpenCodeColors.textStrong : OpenCodeColors.textWeaker)
                        .lineLimit(textLineLimit)
                        .fixedSize(horizontal: false, vertical: textLineLimit == nil)
                    if let titleTag {
                        OpenCodeTag(titleTag, size: .small)
                    }
                    if isNew {
                        OpenCodeTag("common.new", size: .small, tone: .accent)
                    }
                }

                if let secondaryTag {
                    // Standard rows keep the status in the meta column; the tag follows the subtitle,
                    // which is cut first. Below its minimum the tag is dropped, never cut.
                    ViewThatFits(in: .horizontal) {
                        OpenCodeListItemSecondLineLayout(spacing: 6, hasStatus: false, fillsWidth: false) {
                            standardSubtitle
                            secondaryTagView(secondaryTag)
                        }
                        standardSubtitle
                            .overlay(alignment: .trailing) { droppedSecondaryTag(secondaryTag) }
                    }
                } else {
                    standardSubtitle
                }

                if let detailSegments {
                    semanticSubtitle(detailSegments)
                        .font(OpenCodeTypography.Style.caption.font(scale: textScale))
                        .lineLimit(1)
                }
            }

            Spacer(minLength: 8)

            if hasMeta {
                metaColumn
            }

            trailing()
                .foregroundStyle(OpenCodeColors.iconStrongBase)

            accessoryView
        }
    }

    @ViewBuilder
    private var standardSubtitle: some View {
        if let subtitleSegments {
            semanticSubtitle(subtitleSegments)
                .font(OpenCodeTypography.Style.caption.font(scale: textScale))
                .lineLimit(1)
        } else if let subtitle {
            Text(openCode: subtitle)
                .font(OpenCodeTypography.Style.caption.font(scale: textScale))
                .foregroundStyle(enabled ? OpenCodeColors.textBase : OpenCodeColors.textWeaker)
                .lineLimit(textLineLimit)
                .fixedSize(horizontal: false, vertical: textLineLimit == nil)
        } else {
            // Keeps the tag at the end of the line when there is no subtitle.
            Color.clear.frame(width: 0, height: 0)
        }
    }

    private func secondaryTagView(_ tag: OpenCodeText) -> some View {
        OpenCodeTag(tag, size: .small)
            .accessibilityIdentifier(OpenCodeListItemIdentifiers.secondaryTag)
    }

    /// A tag with no room on the line: not drawn, but VoiceOver still reads it after the line.
    private func droppedSecondaryTag(_ tag: OpenCodeText) -> some View {
        Color.clear
            .frame(width: 1, height: 1)
            .accessibilityElement()
            .accessibilityLabel(Text(openCode: tag))
            .accessibilityIdentifier(OpenCodeListItemIdentifiers.secondaryTag)
    }

    private var metaColumn: some View {
        VStack(alignment: .trailing, spacing: listItemMetaSpacing) {
            if let caption, !caption.isEmpty {
                Text(openCode: caption)
                    .font(OpenCodeTypography.Style.caption.font(scale: textScale))
                    .foregroundStyle(enabled ? OpenCodeColors.textBase : OpenCodeColors.textWeaker)
                    .lineLimit(1)
                    .frame(maxWidth: .infinity, alignment: .trailing)
                    .padding(.trailing, 2)
            }
            if let status {
                statusPill(status)
                    .frame(maxWidth: .infinity, alignment: .trailing)
            }
        }
        .fixedSize(horizontal: true, vertical: false)
    }

    private func statusPill(_ status: OpenCodeListItemStatus) -> some View {
        Text(openCode: status.text)
            .font(OpenCodeTypography.Style.caption.font(scale: textScale).weight(.semibold))
            .foregroundStyle(statusForeground(status.tone))
            .lineLimit(1)
            .padding(.horizontal, 8 * textScale)
            .padding(.vertical, 4 * textScale)
            .background(statusBackground(status.tone), in: Capsule())
    }

    /// Compact rows show the status as coloured text, without the pill's capsule.
    private func compactStatusLabel(_ status: OpenCodeListItemStatus) -> some View {
        Text(openCode: status.text)
            .font(listItemCompactStatusFont(textScale))
            .foregroundStyle(statusForeground(status.tone))
            .lineLimit(1)
    }

    private func semanticSubtitle(_ segments: [OpenCodeListItemSubtitleSegment]) -> Text {
        segments.reduce(Text("")) { result, segment in
            let color = subtitleColor(segment.tone)
            var text = result
            if let icon = segment.icon, let image = OpenCodeInlineIcon.image(icon, pointSize: listItemSubtitleIconSize * textScale) {
                text = text + Text(image).foregroundColor(color).baselineOffset(-1) + Text("\u{2009}")
            }
            return text + Text(segment.text).foregroundColor(color).strikethrough(segment.tone == .removed)
        }
    }

    private func subtitleColor(_ tone: OpenCodeListItemSubtitleTone) -> Color {
        guard enabled else { return OpenCodeColors.textWeaker }
        switch tone {
        case .secondary:
            return OpenCodeColors.textBase
        case .tertiary:
            return OpenCodeColors.textWeak
        case .addition:
            return OpenCodeColors.diffAdd
        case .deletion:
            return OpenCodeColors.diffDelete
        case .removed:
            return OpenCodeColors.textWeaker
        }
    }

    private func statusForeground(_ tone: OpenCodeListItemStatusTone) -> Color {
        guard enabled else { return OpenCodeColors.textWeaker }
        switch tone {
        case .interactive:
            return OpenCodeColors.interactive
        case .success:
            return OpenCodeColors.success
        case .warning:
            return OpenCodeColors.warning
        case .error:
            return OpenCodeColors.error
        case .info:
            return OpenCodeColors.textBase
        case .stale:
            return OpenCodeColors.textWeaker
        }
    }

    private func statusBackground(_ tone: OpenCodeListItemStatusTone) -> Color {
        guard enabled else { return OpenCodeColors.surfaceRaisedBase }
        switch tone {
        case .interactive:
            return OpenCodeColors.interactive.opacity(0.12)
        case .success:
            return OpenCodeColors.success.opacity(0.12)
        case .warning:
            return OpenCodeColors.warning.opacity(0.12)
        case .error:
            return OpenCodeColors.error.opacity(0.12)
        case .info:
            return OpenCodeColors.textStrong.opacity(0.10)
        case .stale:
            return OpenCodeColors.textStrong.opacity(0.06)
        }
    }

    @ViewBuilder
    private var containerBackground: some View {
        switch (style, selected) {
        case (.plain, false):
            Color.clear
        case (.plain, true), (.card, true):
            listItemHighlightShape(style: style)
                .fill(OpenCodeColors.surfaceRaisedBase)
        case (.card, false):
            RoundedRectangle(cornerRadius: listItemCornerRadius)
                .fill(OpenCodeColors.surfaceBase)
        }
    }

    @ViewBuilder
    private var accessoryView: some View {
        switch accessory {
        case .none:
            EmptyView()
        case .disclosure:
            OpenCodeIconImage(icon: .chevronRight, size: 18)
                .foregroundStyle(enabled ? OpenCodeColors.textBase : OpenCodeColors.textWeaker)
                .accessibilityHidden(true)
        case let .toggle(isOn, accessibilityLabel):
            Toggle(isOn: isOn) { Text(openCode: accessibilityLabel) }
                .labelsHidden()
                .tint(OpenCodeColors.interactive)
                .disabled(!enabled)
        }
    }

    @ViewBuilder
    private var startDecoratorContent: some View {
        switch startDecorator {
        case .none:
            EmptyView()
        case let .letter(character, accent, statusDot, worktree):
            ZStack {
                letterBadge(character, accent, size: listItemLetterBadgeSize * textScale, glyphSize: listItemLetterGlyphSize * textScale)

                if let statusDot, worktree {
                    OpenCodeIconImage(icon: .callSplit, size: 10)
                        .foregroundStyle(OpenCodeColors.backgroundBase)
                        .frame(width: listItemLetterStatusDotSize + 4, height: listItemLetterStatusDotSize + 4)
                        .background(statusForeground(statusDot), in: Circle())
                        .overlay(Circle().stroke(OpenCodeColors.backgroundBase, lineWidth: 2))
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                        .offset(x: 1, y: 1)
                        .accessibilityLabel(Text("component.worktree"))
                } else {
                    if let statusDot {
                        Circle()
                            .fill(statusForeground(statusDot))
                            .frame(width: listItemLetterStatusDotSize, height: listItemLetterStatusDotSize)
                            .overlay(
                                Circle()
                                    .stroke(OpenCodeColors.backgroundBase, lineWidth: 2)
                            )
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                            .offset(x: 1, y: 1)
                            .accessibilityHidden(true)
                    }
                    if worktree {
                        OpenCodeIconImage(icon: .callSplit, size: 10)
                            .foregroundStyle(OpenCodeColors.iconStrongBase)
                            .frame(width: listItemLetterStatusDotSize + 4, height: listItemLetterStatusDotSize + 4)
                            .background(OpenCodeColors.surfaceRaisedBase, in: Circle())
                            .overlay(Circle().stroke(OpenCodeColors.backgroundBase, lineWidth: 2))
                            .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                            .offset(x: 1, y: 1)
                            .accessibilityLabel(Text("component.worktree"))
                    }
                }
            }
            .frame(width: listItemLetterBadgeSize * textScale, height: listItemLetterBadgeSize * textScale)
        case let .compactLetter(character, accent, statusDot, pulsing):
            letterBadge(character, accent, size: listItemCompactBadgeSize * textScale, glyphSize: listItemCompactGlyphSize * textScale)
                .overlay(alignment: .topTrailing) {
                    if let statusDot {
                        OpenCodeListItemCompactStatusDot(color: statusForeground(statusDot), pulsing: pulsing)
                            .offset(x: listItemCompactStatusDotOffset, y: -listItemCompactStatusDotOffset)
                    }
                }
        case let .icon(icon, accessibilityLabel):
            OpenCodeIconImage(icon: icon, size: listItemIconDecoratorSize)
                .foregroundStyle(OpenCodeColors.iconStrongBase)
                .accessibilityHidden(accessibilityLabel == nil)
                .accessibilityLabel(openCode: accessibilityLabel ?? .empty)
        case let .iconCircle(icon, accessibilityLabel):
            OpenCodeIconImage(icon: icon, size: listItemIconCircleGlyphSize)
                .foregroundStyle(OpenCodeColors.textStrong)
                .frame(width: listItemLetterBadgeSize, height: listItemLetterBadgeSize)
                .background(OpenCodeColors.textStrong.opacity(0.10), in: Circle())
                .accessibilityHidden(accessibilityLabel == nil)
                .accessibilityLabel(openCode: accessibilityLabel ?? .empty)
        }
    }
}

/// Status dot on a compact badge's top-right edge, ringed in the background colour. Pulsing fades it from full to
/// 30% and back every 2.4s, and holds it still under Reduce Motion.
private struct OpenCodeListItemCompactStatusDot: View {
    let color: Color
    let pulsing: Bool

    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @State private var dimmed = false

    private var animates: Bool { pulsing && !reduceMotion }

    var body: some View {
        Circle()
            .fill(color)
            .frame(width: listItemCompactStatusDotSize, height: listItemCompactStatusDotSize)
            .opacity(animates && dimmed ? listItemPulseMinOpacity : 1)
            .padding(listItemCompactStatusRingWidth)
            .background(OpenCodeColors.backgroundBase, in: Circle())
            .accessibilityHidden(true)
            .onAppear { updatePulse() }
            .onChange(of: animates) { _, _ in updatePulse() }
    }

    private func updatePulse() {
        guard animates else {
            var still = Transaction()
            still.disablesAnimations = true
            withTransaction(still) { dimmed = false }
            return
        }
        withAnimation(.easeInOut(duration: listItemPulseDuration).repeatForever(autoreverses: true)) {
            dimmed = true
        }
    }
}

/// `primary / secondary` on one line, shared by `OpenCodeListItemPathSplit`.
private struct OpenCodeListItemPathLine: View {
    let path: OpenCodeListItemPath
    let enabled: Bool
    var scale: CGFloat = 1

    var body: some View {
        if let secondary = path.secondary {
            OpenCodeListItemPathLayout(spacing: listItemCompactPathSpacing) {
                primaryText
                Text("/")
                    .foregroundStyle(enabled ? OpenCodeColors.textWeak : OpenCodeColors.textWeaker)
                    .lineLimit(1)
                    .fixedSize()
                Text(secondary)
                    .strikethrough(path.secondaryRemovedNote != nil)
                    .foregroundStyle(
                        enabled && path.secondaryRemovedNote == nil ? OpenCodeColors.textBase : OpenCodeColors.textWeaker
                    )
                    .lineLimit(1)
                    .truncationMode(.middle)
            }
            .font(listItemCompactPathFont(scale))
            .accessibilityElement(children: .ignore)
            .accessibilityLabel(
                [path.primary, secondary, path.secondaryRemovedNote].compactMap { $0 }.joined(separator: ", ")
            )
        } else {
            primaryText
                .font(listItemCompactPathFont(scale))
        }
    }

    private var primaryText: some View {
        Text(path.primary)
            .fontWeight(.medium)
            .foregroundStyle(enabled ? OpenCodeColors.textStrong.opacity(0.8) : OpenCodeColors.textWeaker)
            .lineLimit(1)
    }
}

/// Lays out primary, separator, secondary. The primary gets the width `OpenCodeListItemPathSplit`
/// gives it; the secondary takes the rest of the line.
private struct OpenCodeListItemPathLayout: Layout {
    let spacing: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard subviews.count == 3 else { return .zero }
        let ideal = subviews.map { $0.sizeThatFits(.unspecified) }
        let idealWidth = ideal.reduce(0) { $0 + $1.width } + spacing * 2
        let height = ideal.map(\.height).max() ?? 0
        return CGSize(width: min(proposal.width ?? idealWidth, idealWidth), height: height)
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard subviews.count == 3 else { return }
        let primary = subviews[0]
        let separator = subviews[1]
        let secondary = subviews[2]
        let separatorWidth = separator.sizeThatFits(.unspecified).width
        let available = max(0, bounds.width - separatorWidth - spacing * 2)
        let primaryWidth = OpenCodeListItemPathSplit.primaryWidth(
            primary: primary.sizeThatFits(.unspecified).width,
            secondary: secondary.sizeThatFits(.unspecified).width,
            available: available
        )
        var x = bounds.minX
        let placedPrimary = primary.sizeThatFits(ProposedViewSize(width: primaryWidth, height: bounds.height))
        primary.place(
            at: CGPoint(x: x, y: bounds.midY),
            anchor: .leading,
            proposal: ProposedViewSize(width: min(primaryWidth, placedPrimary.width), height: bounds.height)
        )
        x += min(primaryWidth, placedPrimary.width) + spacing
        separator.place(at: CGPoint(x: x, y: bounds.midY), anchor: .leading, proposal: .unspecified)
        x += separatorWidth + spacing
        secondary.place(
            at: CGPoint(x: x, y: bounds.midY),
            anchor: .leading,
            proposal: ProposedViewSize(width: max(0, bounds.maxX - x), height: bounds.height)
        )
    }
}

/// Lays out a second line of line text, an optional status and a tag, with widths from
/// `OpenCodeListItemSecondLineSplit`. `fillsWidth` takes the whole line and puts the status
/// and tag at its end; otherwise the tag follows the text. Its ideal width is the narrowest that
/// keeps the whole tag, so a `ViewThatFits` falls back to a line without it when that does not fit.
private struct OpenCodeListItemSecondLineLayout: Layout {
    let spacing: CGFloat
    let hasStatus: Bool
    let fillsWidth: Bool

    private struct Frames {
        var line: CGSize
        var status: CGSize
        var tag: CGSize
        var width: CGFloat
    }

    private func frames(proposal: ProposedViewSize, subviews: Subviews) -> Frames? {
        guard subviews.count == (hasStatus ? 3 : 2) else { return nil }
        let line = subviews[0]
        let status = hasStatus ? subviews[1] : nil
        let tag = subviews[subviews.count - 1]
        let lineIdeal = line.sizeThatFits(.unspecified).width
        let statusIdeal = status?.sizeThatFits(.unspecified) ?? .zero
        let tagIdeal = tag.sizeThatFits(.unspecified)
        let statusGap = hasStatus ? spacing : 0
        let rest = statusGap + statusIdeal.width + spacing + tagIdeal.width
        let narrowest = min(lineIdeal, listItemSecondLineMinimumWidth) + rest
        let proposed = proposal.width.flatMap { $0.isFinite ? $0 : nil }
        let widths = OpenCodeListItemSecondLineSplit.widths(
            line: lineIdeal,
            status: statusIdeal.width,
            tag: tagIdeal.width,
            tagGap: spacing,
            lineMinimum: listItemSecondLineMinimumWidth,
            available: max(0, (proposed ?? narrowest) - statusGap)
        )
        // Only drawn when the tag fits; otherwise the line text takes whatever is left.
        let lineWidth = widths.showsTag ? widths.line : max(0, (proposed ?? narrowest) - rest)
        let lineSize = line.sizeThatFits(ProposedViewSize(width: lineWidth, height: nil))
        let placedLine = CGSize(width: min(lineSize.width, lineWidth), height: lineSize.height)
        let width: CGFloat = if let proposed {
            fillsWidth ? proposed : min(proposed, placedLine.width + rest)
        } else {
            narrowest
        }
        return Frames(line: placedLine, status: statusIdeal, tag: tagIdeal, width: width)
    }

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard let frames = frames(proposal: proposal, subviews: subviews) else { return .zero }
        return CGSize(width: frames.width, height: max(frames.line.height, frames.status.height, frames.tag.height))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        guard let frames = frames(proposal: ProposedViewSize(width: bounds.width, height: bounds.height), subviews: subviews) else { return }
        subviews[0].place(
            at: CGPoint(x: bounds.minX, y: bounds.midY),
            anchor: .leading,
            proposal: ProposedViewSize(width: frames.line.width, height: nil)
        )
        let tagX = fillsWidth
            ? bounds.maxX - frames.tag.width
            : bounds.minX + frames.line.width + spacing + (hasStatus ? frames.status.width + spacing : 0)
        if hasStatus {
            subviews[1].place(
                at: CGPoint(x: tagX - spacing - frames.status.width, y: bounds.midY),
                anchor: .leading,
                proposal: ProposedViewSize(width: frames.status.width, height: nil)
            )
        }
        subviews[subviews.count - 1].place(
            at: CGPoint(x: tagX, y: bounds.midY),
            anchor: .leading,
            proposal: ProposedViewSize(frames.tag)
        )
    }
}

/// Round letter badge in the letter accent colours.
private func letterBadge(_ character: Character, _ accent: LetterAccent, size: CGFloat, glyphSize: CGFloat) -> some View {
    Text(normalizedBadgeLetter(character))
        .font(.system(size: glyphSize, weight: .bold, design: .rounded))
        .foregroundStyle(accent.badgeTint)
        .frame(width: size, height: size)
        .background(accent.badgeFill, in: Circle())
        .accessibilityHidden(true)
}

private func normalizedBadgeLetter(_ character: Character) -> String {
    let upper = String(character).uppercased(with: .current)
    guard let first = upper.first else { return "?" }
    return first.isLetter || first.isNumber ? String(first) : "?"
}

/// Selection/press highlight shape. Plain rows inset the highlight inside the row
/// frame; card rows keep the full-bleed rounded container.
private func listItemHighlightShape(style: OpenCodeListItemStyle) -> some InsettableShape {
    switch style {
    case .plain:
        return InsetRoundedHighlight(
            cornerRadius: listItemSelectionCornerRadius,
            horizontalInset: listItemSelectionHorizontalInset,
            verticalInset: listItemSelectionVerticalInset
        )
    case .card:
        return InsetRoundedHighlight(cornerRadius: listItemCornerRadius, horizontalInset: 0, verticalInset: 0)
    }
}

private struct InsetRoundedHighlight: InsettableShape {
    let cornerRadius: CGFloat
    let horizontalInset: CGFloat
    let verticalInset: CGFloat
    var extraInset: CGFloat = 0

    func path(in rect: CGRect) -> Path {
        let insetRect = rect.insetBy(dx: horizontalInset + extraInset, dy: verticalInset + extraInset)
        return RoundedRectangle(cornerRadius: cornerRadius).path(in: insetRect)
    }

    func inset(by amount: CGFloat) -> InsetRoundedHighlight {
        var copy = self
        copy.extraInset += amount
        return copy
    }
}

private struct OpenCodeListItemPressStyle: ButtonStyle {
    let enabled: Bool
    let style: OpenCodeListItemStyle

    func makeBody(configuration: Configuration) -> some View {
        configuration.label
            .background {
                if configuration.isPressed && enabled {
                    listItemHighlightShape(style: style)
                        .fill(OpenCodeColors.surfaceRaisedBase.opacity(0.92))
                }
            }
            .scaleEffect(configuration.isPressed && enabled ? listItemPressedScale : 1)
            .animation(listItemPressAnimation, value: configuration.isPressed)
    }
}

#if DEBUG
#Preview {
    VStack(spacing: 0) {
        OpenCodeListItem(
            title: "Material Design Icons integration plan",
            subtitle: "http://127.0.0.1:4096/",
            status: OpenCodeListItemStatus(text: "Working · 14m", tone: .interactive),
            caption: "sidebar-v2-concepts",
            startDecorator: .letter(Character("A"), .violet)
        )
        OpenCodeListItem(
            title: "contact.html",
            subtitleSegments: [
                .init(text: "Modified · ", tone: .secondary),
                .init(text: "+51", tone: .addition),
                .init(text: " ", tone: .secondary),
                .init(text: "−7", tone: .deletion)
            ]
        )
        OpenCodeListItem(
            title: "Sidebar v2 UX Redesign",
            subtitle: "~/Projects/opencode-mobile",
            status: OpenCodeListItemStatus(text: "Running", tone: .interactive),
            caption: "now",
            startDecorator: .letter(Character("t"), .blue)
        )
        OpenCodeListItem(
            title: "Retrying session",
            subtitle: "~/Projects/opencode-mobile",
            status: OpenCodeListItemStatus(text: "Retrying · 2", tone: .warning),
            caption: "now",
            startDecorator: .letter(Character("R"), .amber)
        )
        OpenCodeListItem(
            title: "Idle session",
            subtitle: "~/Projects/playground",
            status: OpenCodeListItemStatus(text: "Idle", tone: .info),
            caption: "14m ago",
            startDecorator: .letter(Character("P"), .teal)
        )
        OpenCodeListItem(
            title: "Cached running session",
            subtitle: "~/Projects/opencode-mobile",
            status: OpenCodeListItemStatus(text: "Running", tone: .stale),
            caption: "14m ago",
            startDecorator: .letter(Character("C"), .violet)
        )
        OpenCodeListItem(
            title: "Keep split pane in step with the sidebar",
            subtitleSegments: [.init(text: "opencode-mobile-enterprise-edition", tone: .secondary, icon: .folder)],
            detailSegments: [
                .init(text: "feature/ope-1042-show-worktree-and-project-on-home-rows", tone: .tertiary, icon: .callSplit),
                .init(text: " \u{00B7} opencode-mobile-1042", tone: .tertiary)
            ],
            status: OpenCodeListItemStatus(text: "Running", tone: .interactive),
            caption: "13m ago",
            startDecorator: .letter(Character("O"), .red)
        )
        OpenCodeListItem(
            title: "All projects",
            subtitle: "8 projects",
            startDecorator: .iconCircle(.widgets)
        )
        OpenCodeListItem(
            title: "opencode-mobile-357-split-view-chat-lifecycle-cache-android",
            subtitle: "On Home \u{00B7} 12 folders",
            titleTag: "git",
            startDecorator: .icon(.folder)
        )
        OpenCodeListItem(
            title: "Card style with border",
            subtitle: "http://127.0.0.1:4096/",
            style: .card
        )
    }
    .openCodeTheme()
}
#endif

/// Template icons sized for inline use inside `Text`, which draws images at their asset size.
@MainActor
enum OpenCodeInlineIcon {
    private static var cache: [String: Image] = [:]

    static func image(_ icon: OpenCodeIcon, pointSize: CGFloat) -> Image? {
        let key = "\(icon.rawValue)@\(pointSize)"
        if let cached = cache[key] { return cached }
        guard let source = UIImage(named: icon.rawValue) else { return nil }
        let size = CGSize(width: pointSize, height: pointSize)
        let scaled = UIGraphicsImageRenderer(size: size).image { _ in
            source.draw(in: CGRect(origin: .zero, size: size))
        }
        let image = Image(uiImage: scaled.withRenderingMode(.alwaysTemplate))
        cache[key] = image
        return image
    }
}
