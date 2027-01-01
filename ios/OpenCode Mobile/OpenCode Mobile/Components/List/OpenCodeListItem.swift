import DesignSystemKit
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
private let listItemCompactBadgeSize: CGFloat = 32
private let listItemCompactGlyphSize: CGFloat = 13
private let listItemCompactStatusDotSize: CGFloat = 8
private let listItemCompactStatusRingWidth: CGFloat = 2.5
/// Moves the ringed dot from the frame corner onto the badge's edge at 45 degrees.
private let listItemCompactStatusDotOffset: CGFloat = 2
private func listItemCompactPathFont(_ scale: CGFloat) -> Font { Font.system(size: 13.5 * scale, weight: .regular) }
private let listItemCompactPathSpacing: CGFloat = 5
private let listItemPulseDuration: Double = 1.2
private let listItemPulseMinOpacity: Double = 0.3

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

/// A small muted glyph just before a row's caption (its time), such as the mark of a session
/// removed from Recents. Decorative to the eye: VoiceOver reads `accessibilityLabel` with the
/// caption, and the glyph takes no focus of its own. The caption and the mark are never cut;
/// the title gives way.
struct OpenCodeListItemCaptionMark: Equatable {
    let icon: OpenCodeIcon
    let accessibilityLabel: OpenCodeText
}

/// How a standard row's title and subtitle use the width they have.
enum OpenCodeListItemTextFlow {
    /// One line each, ending in an ellipsis. `.card` rows name a setting or destination, so
    /// their title and plain subtitle wrap instead, keeping longer translations whole.
    case singleLine
    /// Every word shows, for rows whose text is the choice being made. The start decorator stays
    /// beside the first line. Put these rows in a container that scrolls.
    case wrapped
}

/// Its own tap target on the start decorator, such as editing a server's icon from its badge.
/// The rest of the row keeps `action`. VoiceOver offers it as a named action on the row.
struct OpenCodeListItemDecoratorAction {
    let accessibilityLabel: OpenCodeText
    let action: () -> Void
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
    /// Small muted glyph just before `caption`, such as a session removed from Recents.
    let captionMark: OpenCodeListItemCaptionMark?
    /// Small tag after the title, such as "git". The title truncates first; the tag stays.
    let titleTag: OpenCodeText?
    /// Accent "New" badge after the title, for a feature the person has not opened yet.
    let isNew: Bool
    let selected: Bool
    let enabled: Bool
    let style: OpenCodeListItemStyle
    /// Standard rows only; compact rows keep their two fixed lines.
    let textFlow: OpenCodeListItemTextFlow
    let startDecorator: StartDecorator
    let startDecoratorAction: OpenCodeListItemDecoratorAction?
    let accessory: OpenCodeListItemAccessory?
    let action: (() -> Void)?
    let onLongPress: (() -> Void)?
    @ViewBuilder let trailing: () -> Trailing
    /// Content under the row inside the same card, below a divider. It takes its own taps;
    /// the row action stays on the row above it.
    let footer: AnyView?

    /// Region text scale (#1044): type, the letter badge and the compact row height follow it.
    @Environment(\.openCodeTextScale) private var textScale
    @Environment(\.openCodePressedPreview) private var pressedPreview
    @Environment(\.isEnabled) private var isPlaceEnabled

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
        captionMark: OpenCodeListItemCaptionMark? = nil,
        titleTag: OpenCodeText? = nil,
        isNew: Bool = false,
        selected: Bool = false,
        enabled: Bool = true,
        style: OpenCodeListItemStyle = .plain,
        textFlow: OpenCodeListItemTextFlow = .singleLine,
        startDecorator: StartDecorator = .none,
        startDecoratorAction: OpenCodeListItemDecoratorAction? = nil,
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
        self.captionMark = captionMark
        self.titleTag = titleTag?.isEmpty == true ? nil : titleTag
        self.isNew = isNew
        self.selected = selected
        self.enabled = enabled
        self.style = style
        self.textFlow = textFlow
        self.startDecorator = startDecorator
        self.startDecoratorAction = startDecoratorAction
        self.accessory = accessory
        self.action = action
        self.onLongPress = onLongPress
        self.trailing = trailing
        self.footer = footer
    }

    var body: some View {
        let row = libraryRow
            .dsKeepsIconSize()
            .dsPreviewState(pressedPreview.matches() ? .pressed : nil)
            .environment(\.dsFocusHook, .openCode)
            .disabled(!enabled)
            // The app has never said that a row is the selected one.
            .accessibilityRemoveTraits(selected ? .isSelected : [])
            // Right-click opens what a long-press opens.
            .openCodeSecondaryClick(enabled ? onLongPress : nil)
        if let startDecoratorAction, enabled {
            row.accessibilityAction(named: Text(openCode: startDecoratorAction.accessibilityLabel)) { startDecoratorAction.action() }
        } else {
            row
        }
    }

    @ViewBuilder
    private var libraryRow: some View {
        if isPressable {
            item
        } else {
            item.openCodeKeyboardFocusable(focusRing, enabled: enabled && keyboardActivate != nil, activate: keyboardActivate)
        }
    }

    private var isPressable: Bool { action != nil || onLongPress != nil }

    /// Every word shows. A card names a setting or a destination, so longer translations stay whole there.
    private var isWrapped: Bool { variant == .standard && textFlow == .wrapped }
    private var maxLines: Int { isWrapped || variant == .standard && style == .card ? .max : 1 }

    private var item: some View {
        let isStandard = variant == .standard
        return DSListItem(
            title.resolved,
            subtitle: subtitle?.resolved,
            lines: isWrapped && !isToggle ? .three : .two,
            leading: hasStartDecorator ? .avatar : .none,
            trailing: trailingPlace,
            look: .own(isStandard ? style == .card ? "opencode.card" : "opencode.row" : "opencode.compact"),
            controlIsSeparate: true,
            isSelected: selected,
            emphasized: !isStandard && emphasized,
            wrap: isWrapped,
            titleMaxLines: maxLines,
            subtitleMaxLines: maxLines,
            highlight: titleHighlight,
            titleContent: isStandard && (titleTag != nil || isNew) ? AnyView(titleTags) : nil,
            subtitleRuns: subtitleSegments?.map(run),
            subtitleContent: isStandard ? nil : path.map { AnyView(OpenCodeListItemPathLine(path: $0, enabled: enabled, scale: textScale)) },
            detailRuns: isStandard ? detailSegments?.map(run) : nil,
            caption: caption?.resolved,
            captionMark: captionMark.map { DSListItemCaptionMark($0.icon.libraryGlyph, accessibilityLabel: $0.accessibilityLabel.resolved) },
            status: status.map { DSListItemStatus($0.text.resolved, tone: $0.tone.library) },
            longPress: onLongPress.map { DSLongPress(action: $0) },
            partsAreStops: onLongPress != nil,
            wordsStayEnabled: !isPressable && isPlaceEnabled,
            footer: footer.map { AnyView($0.dsKeepsIconSize(false).environment(\.isEnabled, isPlaceEnabled)) },
            action: action,
            leadingContent: { startDecoratorSlot.dsKeepsIconSize(false).environment(\.isEnabled, isPressable ? isPlaceEnabled && enabled : isPlaceEnabled) },
            trailingContent: { trailingSlot.dsKeepsIconSize(false).dsTouchLimit(.zero).environment(\.isEnabled, isPressable ? isPlaceEnabled && enabled : isPlaceEnabled) }
        )
    }

    /// A row that is not pressed keeps what stands in it apart for VoiceOver, as a row with a control does.
    private var trailingPlace: DSListItemTrailing {
        if !isPressable { return .control }
        if case .disclosure = accessory, Trailing.self == EmptyView.self { return .chevron }
        return accessory == nil && Trailing.self == EmptyView.self ? .none : .badge
    }

    private var isToggle: Bool { if case .toggle = accessory { true } else { false } }
    private var hasStartDecorator: Bool { if case .none = startDecorator { false } else { true } }

    @ViewBuilder
    private var trailingSlot: some View {
        trailing()
            .foregroundStyle(OpenCodeColors.iconStrongBase)
        accessoryView
    }

    @ViewBuilder
    private var titleTags: some View {
        if let titleTag { OpenCodeTag(titleTag, size: .small) }
        if isNew { OpenCodeTag("common.new", size: .small, tone: .accent) }
    }

    private func run(_ segment: OpenCodeListItemSubtitleSegment) -> DSListItemRun {
        let (tone, color): (DSListItemRunTone, Color?) = switch segment.tone {
        case .secondary: (.default, nil)
        case .tertiary: (.subtle, nil)
        case .addition: (.default, OpenCodeColors.diffAdd)
        case .deletion: (.default, OpenCodeColors.diffDelete)
        case .removed: (.faint, nil)
        }
        return DSListItemRun(segment.text, tone: tone, glyph: segment.icon?.libraryGlyph, isStruck: segment.tone == .removed, color: color)
    }

    /// The start decorator, as its own button when `startDecoratorAction` is set.
    @ViewBuilder
    private var startDecoratorSlot: some View {
        if let startDecoratorAction, enabled {
            Button(action: startDecoratorAction.action) {
                startDecoratorContent
                    .contentShape(Circle())
            }
            .buttonStyle(.plain)
            .accessibilityLabel(openCode: startDecoratorAction.accessibilityLabel)
        } else {
            startDecoratorContent
        }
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
        case let .letter(glyph, accent, statusDot, worktree, editable):
            ZStack {
                letterBadge(glyph, accent, size: listItemLetterBadgeSize * textScale, glyphSize: listItemLetterGlyphSize * textScale)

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
                if editable {
                    BadgeEditMark(ring: OpenCodeColors.backgroundBase)
                        .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .bottomTrailing)
                        .offset(x: 3, y: 3)
                }
            }
            .frame(width: listItemLetterBadgeSize * textScale, height: listItemLetterBadgeSize * textScale)
        case let .compactLetter(glyph, accent, statusDot, pulsing):
            letterBadge(glyph, accent, size: listItemCompactBadgeSize * textScale, glyphSize: listItemCompactGlyphSize * textScale)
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
        case let .iconCircle(icon, accessibilityLabel, tone):
            OpenCodeIconImage(icon: icon, size: listItemIconCircleGlyphSize)
                .foregroundStyle(tone.map(statusForeground) ?? OpenCodeColors.textStrong)
                .frame(width: listItemLetterBadgeSize, height: listItemLetterBadgeSize)
                .background(tone.map(statusBackground) ?? OpenCodeColors.textStrong.opacity(0.10), in: Circle())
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

/// Round badge in the accent colours with a letter or an untinted emoji.
private func letterBadge(_ glyph: BadgeGlyph, _ accent: LetterAccent, size: CGFloat, glyphSize: CGFloat) -> some View {
    BadgeGlyphText(glyph: glyph, tint: accent.badgeTint, letterSize: glyphSize)
        .frame(width: size, height: size)
        .background(accent.badgeFill, in: Circle())
        .accessibilityHidden(true)
}

private extension OpenCodeListItemStatusTone {
    var library: DSListItemStatusTone {
        switch self {
        case .interactive: .accent
        case .success: .success
        case .warning: .warning
        case .error: .danger
        case .info: .neutral
        case .stale: .stale
        }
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
            startDecorator: .letter("A", .violet)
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
            startDecorator: .letter("t", .blue)
        )
        OpenCodeListItem(
            title: "Retrying session",
            subtitle: "~/Projects/opencode-mobile",
            status: OpenCodeListItemStatus(text: "Retrying · 2", tone: .warning),
            caption: "now",
            startDecorator: .letter("R", .amber)
        )
        OpenCodeListItem(
            title: "Idle session",
            subtitle: "~/Projects/playground",
            status: OpenCodeListItemStatus(text: "Idle", tone: .info),
            caption: "14m ago",
            startDecorator: .letter("P", .cyan)
        )
        OpenCodeListItem(
            title: "Cached running session",
            subtitle: "~/Projects/opencode-mobile",
            status: OpenCodeListItemStatus(text: "Running", tone: .stale),
            caption: "14m ago",
            startDecorator: .letter("C", .violet)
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
            startDecorator: .letter("O", .red)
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
