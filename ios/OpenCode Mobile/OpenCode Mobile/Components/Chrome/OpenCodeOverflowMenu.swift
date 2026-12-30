import SwiftUI
import UIKit

private let overflowMenuCornerRadius: CGFloat = 8
private let overflowMenuMinWidth: CGFloat = 200
private let overflowMenuPaddingVertical: CGFloat = 4
private let overflowMenuEntryMinHeight: CGFloat = 48
private let overflowMenuEntryPaddingHorizontal: CGFloat = 12
private let overflowMenuEntryIconSize: CGFloat = 20
private let overflowMenuEntryIconSpacing: CGFloat = 12
private let overflowMenuEntrySubtitleSpacing: CGFloat = 2
private let overflowMenuEntrySubtitlePaddingVertical: CGFloat = 6
private let overflowMenuDividerPaddingVertical: CGFloat = 4
private let overflowMenuEntryTrailingSpacing: CGFloat = 16
private let overflowMenuHeadingTopPaddingFirst: CGFloat = 8
private let overflowMenuHeadingTopPadding: CGFloat = 12
private let overflowMenuHeadingBottomPadding: CGFloat = 4
private let overflowMenuHeadingTracking: CGFloat = 0.5
private let overflowMenuAnchorEndInset: CGFloat = 4
private let overflowMenuAnchorTopOffset: CGFloat = 8
/// Space kept between a constrained menu and the window's safe edge.
private let overflowMenuWindowMargin: CGFloat = 8
/// Slack for pixel rounding when asking whether a measured panel fits.
private let overflowMenuFitTolerance: CGFloat = 0.5
/// Gap between an iPhone Duo rail item and the menu that opens beside it.
private let overflowMenuRailItemSpacing: CGFloat = 8

/// Quiet content on the trailing edge of an overflow menu entry.
enum OpenCodeOverflowMenuEntryTrailing {
    /// The typed command that does the same, such as `/new`; visual only, kept as written.
    case shortcut(String)
    /// A count for what the entry opens, read after the title as `accessibilityLabel`.
    case count(Int, accessibilityLabel: OpenCodeText)
}

struct OpenCodeOverflowMenuEntry: Identifiable {
    let id: String
    let title: OpenCodeText
    /// Secondary line under the title, such as why a disabled entry is unavailable.
    let subtitle: OpenCodeText?
    let icon: OpenCodeIcon?
    let enabled: Bool
    let destructive: Bool
    /// Draws a divider above the entry, starting a new group.
    let dividerAbove: Bool
    /// Short label above the entry, naming the group it starts (drawn after the divider).
    let heading: OpenCodeText?
    let trailing: OpenCodeOverflowMenuEntryTrailing?
    let accessibilityLabel: OpenCodeText?
    let accessibilityIdentifier: String?
    let action: () -> Void

    init(
        id: String = UUID().uuidString,
        title: OpenCodeText,
        subtitle: OpenCodeText? = nil,
        icon: OpenCodeIcon?,
        enabled: Bool = true,
        destructive: Bool = false,
        dividerAbove: Bool = false,
        heading: OpenCodeText? = nil,
        trailing: OpenCodeOverflowMenuEntryTrailing? = nil,
        accessibilityLabel: OpenCodeText? = nil,
        accessibilityIdentifier: String? = nil,
        action: @escaping () -> Void
    ) {
        self.id = id
        self.title = title
        self.subtitle = subtitle?.isEmpty == true ? nil : subtitle
        self.icon = icon
        self.enabled = enabled
        self.destructive = destructive
        self.dividerAbove = dividerAbove
        self.heading = heading
        self.trailing = trailing
        self.accessibilityLabel = accessibilityLabel
        self.accessibilityIdentifier = accessibilityIdentifier
        self.action = action
    }

    /// The same entry starting a group: `heading` above it, after a divider when `dividerAbove`.
    func startingGroup(heading: OpenCodeText?, dividerAbove: Bool) -> OpenCodeOverflowMenuEntry {
        OpenCodeOverflowMenuEntry(
            id: id,
            title: title,
            subtitle: subtitle,
            icon: icon,
            enabled: enabled,
            destructive: destructive,
            dividerAbove: dividerAbove,
            heading: heading,
            trailing: trailing,
            accessibilityLabel: accessibilityLabel,
            accessibilityIdentifier: accessibilityIdentifier,
            action: action
        )
    }

    /// Spoken label: the title (or override), a trailing count, then the subtitle.
    /// A shortcut hint is not read: the title already says what the entry does.
    var spokenLabel: String {
        var label = (accessibilityLabel ?? title).resolved
        if case let .count(_, countLabel) = trailing {
            label += ", \(countLabel.resolved)"
        }
        guard let subtitle else { return label }
        return "\(label), \(subtitle.resolved)"
    }
}

struct OpenCodeTopBarOverflowHost<TopBar: View>: View {
    @Binding var isPresented: Bool
    let entries: [OpenCodeOverflowMenuEntry]
    @ViewBuilder let topBar: () -> TopBar

    @State private var anchorFrame: CGRect = .zero
    @State private var verticalBar: OpenCodeTopBarVerticalBarState?
    @Environment(\.layoutDirection) private var layoutDirection

    /// Beside the rail item while the bar draws its iPhone Duo vertical bar,
    /// otherwise under the trailing end of the bar.
    private var menuAnchor: (frame: CGRect, placement: OverflowMenuPlacement) {
        if let railAnchor = verticalBar?.overflowAnchor {
            return (railAnchor, .besideRailItem)
        }
        return (anchorFrame, .belowTrailing)
    }

    var body: some View {
        topBar()
            .onPreferenceChange(OpenCodeTopBarVerticalBarPreferenceKey.self) { state in
                verticalBar = state
            }
            .transformPreference(OpenCodeTopBarVerticalBarPreferenceKey.self) { $0 = nil }
            .background {
                GeometryReader { geometry in
                    Color.clear
                        .onAppear {
                            anchorFrame = geometry.frame(in: .global)
                        }
                        .onChange(of: geometry.frame(in: .global)) { _, frame in
                            anchorFrame = frame
                        }
                }
            }
            .background {
                OpenCodeOverflowMenuWindowOverlay(
                    isPresented: isPresented,
                    anchorFrame: menuAnchor.frame,
                    placement: menuAnchor.placement,
                    layoutDirection: layoutDirection,
                    entries: entries,
                    onDismiss: { isPresented = false }
                )
            }
            // The bar's rail items hang below the host; keep them above the screen content.
            .zIndex(verticalBar == nil ? 0 : 1)
    }
}

/// Which side of its anchor an anchored overflow menu opens on.
enum OpenCodeAnchoredOverflowPlacement {
    /// Above the anchor, or below it when there is no room above (a + button low on screen).
    case above
    /// Below the anchor, such as a chip under a search field.
    case below
    /// Below the anchor with the trailing edges aligned, for a More button at the end of a header.
    case belowTrailing
}

/// The overflow menu opened from a control inside the content, such as a +
/// button: the panel sits above `anchor`, leading-aligned, or below it when
/// there is no room above. `.below` opens it under the anchor instead.
struct OpenCodeAnchoredOverflowHost<Anchor: View>: View {
    @Binding var isPresented: Bool
    let entries: [OpenCodeOverflowMenuEntry]
    var placement: OpenCodeAnchoredOverflowPlacement = .above
    @ViewBuilder let anchor: () -> Anchor

    @State private var anchorFrame: CGRect = .zero
    @Environment(\.layoutDirection) private var layoutDirection

    private var panelPlacement: OverflowMenuPlacement {
        switch placement {
        case .above: .aboveLeading
        case .below: .belowLeading
        case .belowTrailing: .belowAnchorTrailing
        }
    }

    var body: some View {
        anchor()
            .background {
                GeometryReader { geometry in
                    Color.clear
                        .onAppear {
                            anchorFrame = geometry.frame(in: .global)
                        }
                        .onChange(of: geometry.frame(in: .global)) { _, frame in
                            anchorFrame = frame
                        }
                }
            }
            .background {
                OpenCodeOverflowMenuWindowOverlay(
                    isPresented: isPresented,
                    anchorFrame: anchorFrame,
                    placement: panelPlacement,
                    layoutDirection: layoutDirection,
                    entries: entries,
                    onDismiss: { isPresented = false }
                )
            }
    }
}

/// Where the panel sits relative to its anchor.
enum OverflowMenuPlacement {
    /// Under the top bar, trailing-aligned.
    case belowTrailing
    /// Over a control, leading-aligned; flips below when there is no room.
    case aboveLeading
    /// Under a control, leading-aligned.
    case belowLeading
    /// Under a control, with the trailing edges aligned.
    case belowAnchorTrailing
    /// Beside an item in the iPhone Duo vertical bar, top-aligned with it.
    case besideRailItem
}

struct OpenCodeOverflowMenuTrigger: View {
    let action: () -> Void

    init(action: @escaping () -> Void = {}) {
        self.action = action
    }

    var body: some View {
        OpenCodeButton(
            variant: .iconCircle(.moreVert, accessibilityLabel: "component.overflow_menu.more_options"),
            contrast: .low,
            action: action
        )
    }
}

private struct OpenCodeOverflowMenuWindowOverlay: UIViewRepresentable {
    let isPresented: Bool
    let anchorFrame: CGRect
    let placement: OverflowMenuPlacement
    let layoutDirection: LayoutDirection
    let entries: [OpenCodeOverflowMenuEntry]
    let onDismiss: () -> Void

    func makeCoordinator() -> Coordinator {
        Coordinator(onDismiss: onDismiss)
    }

    func makeUIView(context: Context) -> UIView {
        let view = UIView(frame: .zero)
        view.isUserInteractionEnabled = false
        return view
    }

    /// The anchor went away while the menu was open (an inline control replaced by
    /// other content): take the window overlay down with it.
    static func dismantleUIView(_ uiView: UIView, coordinator: Coordinator) {
        coordinator.tearDown()
    }

    func updateUIView(_ uiView: UIView, context: Context) {
        context.coordinator.update(
            isPresented: isPresented,
            anchorFrame: anchorFrame,
            placement: placement,
            layoutDirection: layoutDirection,
            entries: entries,
            hostView: uiView
        )
    }

    final class Coordinator {
        private let onDismiss: () -> Void
        private var overlayController: OpenCodeOverlayHostingController<OpenCodeOverflowMenuOverlayContent>?

        init(onDismiss: @escaping () -> Void) {
            self.onDismiss = onDismiss
        }

        func update(
            isPresented: Bool,
            anchorFrame: CGRect,
            placement: OverflowMenuPlacement,
            layoutDirection: LayoutDirection,
            entries: [OpenCodeOverflowMenuEntry],
            hostView: UIView
        ) {
            guard let window = hostView.window ?? UIApplication.shared.connectedScenes
                .compactMap({ $0 as? UIWindowScene })
                .flatMap(\.windows)
                .first(where: \.isKeyWindow)
            else {
                return
            }

            if isPresented, anchorFrame != .zero {
                if overlayController == nil {
                    let controller = OpenCodeOverlayHostingController(
                        rootView: OpenCodeOverflowMenuOverlayContent(
                            anchorFrame: anchorFrame,
                            placement: placement,
                            layoutDirection: layoutDirection,
                            entries: entries,
                            safeAreaInsets: window.safeAreaInsets,
                            onDismiss: onDismiss,
                            onEntrySelected: onDismiss
                        )
                    )
                    controller.view.backgroundColor = .clear
                    controller.view.frame = window.bounds
                    controller.view.autoresizingMask = [.flexibleWidth, .flexibleHeight]
                    window.addSubview(controller.view)
                    OpenCodeWindowOverlayRegistry.shared.attach(controller.view)
                    overlayController = controller
                    OpenCodeOverlayEscape.register(self, layer: controller.layer, dismiss: onDismiss)
                    controller.takeEscapeFocusIfFree()
                } else {
                    overlayController?.rootView = OpenCodeOverflowMenuOverlayContent(
                        anchorFrame: anchorFrame,
                        placement: placement,
                        layoutDirection: layoutDirection,
                        entries: entries,
                        safeAreaInsets: window.safeAreaInsets,
                        onDismiss: onDismiss,
                        onEntrySelected: onDismiss
                    )
                    overlayController?.view.frame = window.bounds
                }
            } else {
                tearDown()
            }
        }

        func tearDown() {
            guard let overlayController else { return }
            OpenCodeWindowOverlayRegistry.shared.detach(overlayController.view)
            OpenCodeOverlayEscape.unregister(self)
            overlayController.resignFirstResponder()
            overlayController.view.removeFromSuperview()
            self.overlayController = nil
        }
    }
}

private struct OpenCodeOverflowMenuOverlayContent: View {
    let anchorFrame: CGRect
    let placement: OverflowMenuPlacement
    let layoutDirection: LayoutDirection
    let entries: [OpenCodeOverflowMenuEntry]
    /// The window's safe area: a menu taller than the room it has stops inside it and scrolls.
    let safeAreaInsets: UIEdgeInsets
    let onDismiss: () -> Void
    let onEntrySelected: () -> Void

    @State private var panelSize: CGSize = .zero

    var body: some View {
        GeometryReader { proxy in
            overlay(containerWidth: proxy.size.width, containerHeight: proxy.size.height)
        }
        .ignoresSafeArea()
        .openCodeLibraryTheme()
    }

    private func overlay(containerWidth: CGFloat, containerHeight: CGFloat) -> some View {
        ZStack(alignment: .topLeading) {
            Color.clear
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                .contentShape(Rectangle())
                .onTapGesture(perform: onDismiss)

            OpenCodeOverflowMenuPanel(
                entries: entries,
                maxHeight: OverflowMenuPanelGeometry.maxHeight(
                    anchor: anchorFrame,
                    placement: placement,
                    containerHeight: containerHeight,
                    topInset: safeAreaInsets.top,
                    bottomInset: safeAreaInsets.bottom
                ),
                onEntrySelected: onEntrySelected
            )
            .environment(\.layoutDirection, layoutDirection)
            .background {
                GeometryReader { proxy in
                    Color.clear
                        .onAppear { panelSize = proxy.size }
                        .onChange(of: proxy.size) { _, size in panelSize = size }
                }
            }
            .position(
                OverflowMenuPanelGeometry.center(
                    anchor: anchorFrame,
                    panelSize: panelSize,
                    placement: placement,
                    layoutDirection: layoutDirection,
                    containerWidth: containerWidth,
                    safeBottom: OverflowMenuPanelGeometry.safeBottom(
                        containerHeight: containerHeight,
                        bottomInset: safeAreaInsets.bottom
                    )
                )
            )
        }
        // Anchor frames are in physical window coordinates, so position the panel
        // physically; the panel itself keeps the app's direction.
        .environment(\.layoutDirection, .leftToRight)
    }
}

/// Where an overflow menu panel goes, in physical window coordinates.
enum OverflowMenuPanelGeometry {
    /// The panel's centre for `.position`. Leading and trailing resolve to physical edges
    /// for `layoutDirection`, and the panel is moved back inside `containerWidth` when it
    /// would hang off a side and fits. `safeBottom` is the lowest the panel may reach: a
    /// `.belowAnchorTrailing` panel that would pass it opens above its anchor when it fits there.
    static func center(
        anchor: CGRect,
        panelSize: CGSize,
        placement: OverflowMenuPlacement,
        layoutDirection: LayoutDirection,
        containerWidth: CGFloat,
        safeBottom: CGFloat = .infinity
    ) -> CGPoint {
        let rightToLeft = layoutDirection == .rightToLeft
        let minX: CGFloat
        let top: CGFloat
        switch placement {
        case .belowTrailing:
            minX = rightToLeft
                ? anchor.minX + overflowMenuAnchorEndInset
                : anchor.maxX - overflowMenuAnchorEndInset - panelSize.width
            top = anchor.maxY + overflowMenuAnchorTopOffset
        case .aboveLeading:
            minX = rightToLeft ? anchor.maxX - panelSize.width : anchor.minX
            let above = anchor.minY - overflowMenuAnchorTopOffset - panelSize.height
            top = above >= 0 ? above : anchor.maxY + overflowMenuAnchorTopOffset
        case .belowLeading:
            minX = rightToLeft ? anchor.maxX - panelSize.width : anchor.minX
            top = anchor.maxY + overflowMenuAnchorTopOffset
        case .belowAnchorTrailing:
            minX = rightToLeft ? anchor.minX : anchor.maxX - panelSize.width
            let below = anchor.maxY + overflowMenuAnchorTopOffset
            let above = anchor.minY - overflowMenuAnchorTopOffset - panelSize.height
            // A panel capped to the room below measures that room give or take pixel rounding,
            // and must stay there: only a panel that clearly does not fit below opens above.
            let passesBottom = below + panelSize.height > safeBottom + overflowMenuFitTolerance
            top = passesBottom && above >= 0 ? above : below
        case .besideRailItem:
            minX = rightToLeft
                ? anchor.maxX + overflowMenuRailItemSpacing
                : anchor.minX - overflowMenuRailItemSpacing - panelSize.width
            top = anchor.minY
        }
        return CGPoint(
            x: clampedMinX(minX, width: panelSize.width, containerWidth: containerWidth) + panelSize.width / 2,
            y: top + panelSize.height / 2
        )
    }

    /// The tallest the panel may be where `placement` puts it: down to the safe bottom edge,
    /// or the roomier side of the anchor for the placements that may open on either side. A
    /// taller panel scrolls; it keeps at least one row on a very short window.
    static func maxHeight(
        anchor: CGRect,
        placement: OverflowMenuPlacement,
        containerHeight: CGFloat,
        topInset: CGFloat,
        bottomInset: CGFloat
    ) -> CGFloat {
        let bottomEdge = safeBottom(containerHeight: containerHeight, bottomInset: bottomInset)
        let below = bottomEdge - (anchor.maxY + overflowMenuAnchorTopOffset)
        let room: CGFloat
        switch placement {
        case .belowTrailing, .belowLeading:
            room = below
        case .aboveLeading, .belowAnchorTrailing:
            let above = anchor.minY - overflowMenuAnchorTopOffset - topInset - overflowMenuWindowMargin
            room = max(above, below)
        case .besideRailItem:
            room = bottomEdge - anchor.minY
        }
        return max(room, overflowMenuEntryMinHeight)
    }

    /// The lowest a panel may reach: the window's safe bottom edge less the menu's margin.
    static func safeBottom(containerHeight: CGFloat, bottomInset: CGFloat) -> CGFloat {
        containerHeight - bottomInset - overflowMenuWindowMargin
    }

    private static func clampedMinX(_ minX: CGFloat, width: CGFloat, containerWidth: CGFloat) -> CGFloat {
        guard containerWidth > 0, width <= containerWidth else { return minX }
        return min(max(minX, 0), containerWidth - width)
    }
}

/// Offers the panel at most `maxHeight` and keeps the height it picks, so the
/// panel hugs its rows when they fit and scrolls within the cap when they do not.
private struct OverflowMenuHeightCap: ViewModifier {
    let maxHeight: CGFloat

    func body(content: Content) -> some View {
        OverflowMenuHeightCapLayout(maxHeight: maxHeight) { content }
    }
}

private struct OverflowMenuHeightCapLayout: Layout {
    let maxHeight: CGFloat

    func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) -> CGSize {
        guard let child = subviews.first else { return .zero }
        let size = child.sizeThatFits(capped(proposal))
        return CGSize(width: size.width, height: min(size.height, maxHeight))
    }

    func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache: inout ()) {
        subviews.first?.place(
            at: bounds.origin,
            proposal: ProposedViewSize(width: bounds.width, height: bounds.height)
        )
    }

    private func capped(_ proposal: ProposedViewSize) -> ProposedViewSize {
        ProposedViewSize(width: proposal.width, height: min(proposal.height ?? maxHeight, maxHeight))
    }
}

private struct OpenCodeOverflowMenuPanel: View {
    let entries: [OpenCodeOverflowMenuEntry]
    var maxHeight: CGFloat = .infinity
    let onEntrySelected: () -> Void

    private var reservesIconColumn: Bool {
        entries.contains { $0.icon != nil }
    }

    var body: some View {
        // Compact when every row fits; otherwise as tall as the room allows, scrolling.
        ViewThatFits(in: .vertical) {
            rows
            ScrollView(.vertical) { rows }
                .scrollBounceBehavior(.basedOnSize)
        }
        .fixedSize(horizontal: true, vertical: false)
        // Not `.frame(maxHeight:)`: that frame takes all the height it is offered up to
        // the cap, so a short menu would stretch to the bottom of the window.
        .modifier(OverflowMenuHeightCap(maxHeight: maxHeight))
        .background(OpenCodeColors.surfaceRaisedBase, in: RoundedRectangle(cornerRadius: overflowMenuCornerRadius))
        .overlay {
            RoundedRectangle(cornerRadius: overflowMenuCornerRadius)
                .strokeBorder(OpenCodeColors.borderWeakBase, lineWidth: 1)
        }
        .clipShape(RoundedRectangle(cornerRadius: overflowMenuCornerRadius))
    }

    private var rows: some View {
        VStack(alignment: .leading, spacing: 0) {
            ForEach(Array(entries.enumerated()), id: \.element.id) { index, entry in
                if entry.dividerAbove {
                    Rectangle()
                        .fill(OpenCodeColors.borderWeakBase)
                        .frame(height: 1)
                        .padding(.vertical, overflowMenuDividerPaddingVertical)
                        .accessibilityHidden(true)
                }
                if let heading = entry.heading {
                    OverflowMenuHeading(text: heading, first: index == 0 || entry.dividerAbove)
                }
                Button {
                    guard entry.enabled else { return }
                    entry.action()
                    onEntrySelected()
                } label: {
                    HStack(spacing: reservesIconColumn ? overflowMenuEntryIconSpacing : 0) {
                        if reservesIconColumn {
                            Group {
                                if let icon = entry.icon {
                                    OpenCodeIconImage(icon: icon, size: overflowMenuEntryIconSize)
                                } else {
                                    Color.clear
                                        .frame(
                                            width: overflowMenuEntryIconSize,
                                            height: overflowMenuEntryIconSize
                                        )
                                }
                            }
                            .foregroundStyle(overflowEntryIconColor(entry))
                            .accessibilityHidden(true)
                        }
                        VStack(alignment: .leading, spacing: overflowMenuEntrySubtitleSpacing) {
                            Text(openCode: entry.title)
                                .font(OpenCodeTypography.body)
                                .foregroundStyle(overflowEntryTextColor(entry))
                                .lineLimit(1)
                            if let subtitle = entry.subtitle {
                                Text(openCode: subtitle)
                                    .font(OpenCodeTypography.caption)
                                    .foregroundStyle(OpenCodeColors.textWeak)
                                    .lineLimit(2)
                                    .fixedSize(horizontal: false, vertical: true)
                            }
                        }
                        .padding(.vertical, entry.subtitle == nil ? 0 : overflowMenuEntrySubtitlePaddingVertical)
                        if let trailing = entry.trailing {
                            Spacer(minLength: overflowMenuEntryTrailingSpacing)
                            OverflowMenuEntryTrailingView(trailing: trailing, enabled: entry.enabled)
                        }
                    }
                    .frame(
                        minWidth: overflowMenuMinWidth,
                        maxWidth: .infinity,
                        minHeight: overflowMenuEntryMinHeight,
                        alignment: .leading
                    )
                    .padding(.horizontal, overflowMenuEntryPaddingHorizontal)
                    // The whole row takes the tap, not just the icon and text.
                    .contentShape(Rectangle())
                    .opacity(entry.enabled ? 1 : 0.7)
                }
                .buttonStyle(.plain)
                .disabled(!entry.enabled)
                .accessibilityLabel(entry.spokenLabel)
                .modifier(OverflowEntryIdentifier(identifier: entry.accessibilityIdentifier))
                .openCodeKeyboardFocusable(
                    .insetRoundedRectangle(cornerRadius: OpenCodeRadius.small, horizontalInset: 4),
                    enabled: entry.enabled,
                    activate: {
                        entry.action()
                        onEntrySelected()
                    }
                )
            }
        }
        .openCodeFocusGroup(.vertical)
        .padding(.vertical, overflowMenuPaddingVertical)
        .fixedSize(horizontal: true, vertical: true)
    }
}

#Preview("Light") {
    OpenCodeTopBarOverflowHost(
        isPresented: .constant(true),
        entries: previewOverflowMenuEntries()
    ) {
        OpenCodeTopBar(
            title: "Session",
            leading: .back(action: {}),
            actions: [
                .icon(.moreVert, accessibilityLabel: "More options", action: {}),
            ],
            showDivider: true
        )
    }
    .openCodeTheme()
}

#Preview("Dark") {
    OpenCodeTopBarOverflowHost(
        isPresented: .constant(true),
        entries: previewOverflowMenuEntries()
    ) {
        OpenCodeTopBar(
            title: "Session",
            leading: .back(action: {}),
            showDivider: true
        )
    }
    .openCodeTheme()
    .preferredColorScheme(.dark)
}

/// Grouped entries with subtitles: the panel keeps its content width with a divider.
#Preview("Grouped") {
    OpenCodeTopBarOverflowHost(
        isPresented: .constant(true),
        entries: [
            OpenCodeOverflowMenuEntry(title: "Search sessions", icon: .search, action: {}),
            OpenCodeOverflowMenuEntry(
                title: "Archived sessions",
                subtitle: "4 in All projects",
                icon: .archive,
                action: {}
            ),
            OpenCodeOverflowMenuEntry(
                title: "Worktrees",
                subtitle: "3 across 2 projects",
                icon: .callSplit,
                action: {}
            ),
            OpenCodeOverflowMenuEntry(title: "Settings", icon: .settings, dividerAbove: true, action: {}),
        ]
    ) {
        OpenCodeTopBar(title: "Sessions", showDivider: true)
    }
    .openCodeTheme()
}

/// A group label inside the menu, styled like an `OpenCodeSectionHeader` label.
/// Headed groups with a typed-command hint and a count on the trailing edge.
#Preview("Headed") {
    OpenCodeTopBarOverflowHost(
        isPresented: .constant(true),
        entries: [
            OpenCodeOverflowMenuEntry(
                title: "Start a new session",
                icon: .add,
                heading: "Session",
                trailing: .shortcut("/new"),
                action: {}
            ),
            OpenCodeOverflowMenuEntry(title: "Rename session", icon: .edit, action: {}),
            OpenCodeOverflowMenuEntry(
                title: "Review changes",
                icon: .description,
                heading: "Inspect",
                trailing: .count(3, accessibilityLabel: "3 uncommitted files"),
                action: {}
            ),
            OpenCodeOverflowMenuEntry(title: "Delete", icon: .close, destructive: true, dividerAbove: true, action: {}),
        ]
    ) {
        OpenCodeTopBar(title: "Session", showDivider: true)
    }
    .openCodeTheme()
}

private struct OverflowMenuHeading: View {
    let text: OpenCodeText
    let first: Bool

    var body: some View {
        Text(verbatim: text.resolved.uppercased())
            .openCodeFont(.caption, weight: .semibold)
            .tracking(overflowMenuHeadingTracking)
            .foregroundStyle(OpenCodeColors.textBase)
            .lineLimit(1)
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(.horizontal, overflowMenuEntryPaddingHorizontal)
            .padding(.top, first ? overflowMenuHeadingTopPaddingFirst : overflowMenuHeadingTopPadding)
            .padding(.bottom, overflowMenuHeadingBottomPadding)
            .accessibilityLabel(text.resolved)
            .accessibilityAddTraits(.isHeader)
    }
}

private struct OverflowMenuEntryTrailingView: View {
    let trailing: OpenCodeOverflowMenuEntryTrailing
    let enabled: Bool

    var body: some View {
        switch trailing {
        case let .shortcut(text):
            Text(verbatim: text)
                .font(OpenCodeTypography.caption.monospaced())
                .foregroundStyle(OpenCodeColors.textWeak)
                .lineLimit(1)
                .accessibilityHidden(true)
        case let .count(count, _):
            Text(verbatim: "\(count)")
                .font(OpenCodeTypography.caption)
                .foregroundStyle(enabled ? OpenCodeColors.textBase : OpenCodeColors.textWeak)
                .monospacedDigit()
                .lineLimit(1)
                .accessibilityHidden(true)
        }
    }
}

private struct OverflowEntryIdentifier: ViewModifier {
    let identifier: String?

    func body(content: Content) -> some View {
        if let identifier {
            content.accessibilityIdentifier(identifier)
        } else {
            content
        }
    }
}

private func overflowEntryTextColor(_ entry: OpenCodeOverflowMenuEntry) -> Color {
    switch (entry.enabled, entry.destructive) {
    case (false, _):
        OpenCodeColors.textWeak
    case (true, true):
        OpenCodeColors.error
    case (true, false):
        OpenCodeColors.textStrong
    }
}

private func overflowEntryIconColor(_ entry: OpenCodeOverflowMenuEntry) -> Color {
    switch (entry.enabled, entry.destructive) {
    case (false, _):
        OpenCodeColors.iconBase
    case (true, true):
        OpenCodeColors.error
    case (true, false):
        OpenCodeColors.iconStrongBase
    }
}

private func previewOverflowMenuEntries() -> [OpenCodeOverflowMenuEntry] {
    [
        OpenCodeOverflowMenuEntry(
            title: "Working tree",
            icon: .check,
            accessibilityLabel: "Working tree, selected",
            action: {}
        ),
        OpenCodeOverflowMenuEntry(
            title: "Main branch",
            icon: nil,
            action: {}
        ),
        OpenCodeOverflowMenuEntry(
            title: "Disabled action",
            subtitle: "Why it is unavailable",
            icon: .settings,
            enabled: false,
            action: {}
        ),
        OpenCodeOverflowMenuEntry(
            title: "Delete",
            icon: .close,
            destructive: true,
            dividerAbove: true,
            action: {}
        ),
    ]
}
