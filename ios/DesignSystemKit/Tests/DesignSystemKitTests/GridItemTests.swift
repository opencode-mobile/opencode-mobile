import AppKit
import SwiftUI
import Testing
@testable import DesignSystemKit

/// A Grid asks each item how narrow it can get, and any component can be one.
@MainActor
struct GridItemTests {
    /// Stands for the largest text size, which a Mac does not have: words three times as large, glyphs twice.
    private static func theme() throws -> DSTheme {
        let usual = DSTheme(style: try testStyle([:])).type
        let roles: [(String, DSTextStyle)] = [
            ("display", usual.display), ("title", usual.title), ("heading", usual.heading), ("body", usual.body), ("bodyStrong", usual.bodyStrong),
            ("label", usual.label), ("labelSmall", usual.labelSmall), ("caption", usual.caption), ("overline", usual.overline), ("code", usual.code),
        ]
        let large = Dictionary(uniqueKeysWithValues: roles.map { ($0, ["size": $1.size * 3, "lineHeight": $1.lineHeight * 3]) })
        return DSTheme(style: try testStyle(["typography": large]))
    }

    @Test func everyComponentIsHere() {
        #expect(Set(Self.items.keys) == Set(DSLibrary.shared.catalog.components.map(\.id)))
    }

    @Test(arguments: DSLibrary.shared.catalog.components.map(\.id)) func everyComponentCanBeAnItem(id: String) throws {
        let item = try #require(Self.items[id], "a component without an item here"), theme = try Self.theme()
        for columns in DSGridColumns.allCases {
            for width in [120, 288] as [CGFloat] {
                let log = Log()
                let grid = DSGrid(columns: columns) {
                    Asked(log: log) { item() }
                    DSText("Beside")
                }
                let host = NSHostingView(rootView: grid.frame(width: width).environment(\.dsIconGrowth, 2).dynamicTypeSize(.accessibility5).drawnStill(in: theme))
                host.frame = CGRect(x: 0, y: 0, width: width, height: 2000)
                host.layoutSubtreeIfNeeded()
                let size = host.fittingSize
                #expect(size.height.isFinite && size.height > 0 && size.width.isFinite, "\(columns) in \(width): \(size)")
                #expect(log.answers.contains { $0.asked.width == 0 }, "asked how narrow it can get")
                for (asked, answer) in log.answers {
                    #expect(answer.width.isFinite && answer.height.isFinite && answer.width >= 0 && answer.height >= 0, "\(columns): \(asked) gives \(answer)")
                }
                #expect(log.placed.width > 0 && log.placed.height > 0, "\(columns) in \(width): \(log.placed)")
            }
        }
    }

    // MARK: What a Grid asks

    private final class Log {
        var answers: [(asked: ProposedViewSize, size: CGSize)] = []
        var placed = CGSize.zero
    }

    private struct Asked: Layout {
        let log: Log

        func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
            let size = subviews.first?.sizeThatFits(proposal) ?? .zero
            log.answers.append((proposal, size))
            return size
        }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache nothing: inout ()) {
            // A Grid does not ask one that is too wide for its cell already.
            for width in [0, 1, bounds.width / 2] { _ = sizeThatFits(proposal: ProposedViewSize(width: width, height: nil), subviews: subviews, cache: &nothing) }
            log.placed = subviews.first?.sizeThatFits(proposal) ?? .zero
            subviews.first?.place(at: bounds.origin, proposal: proposal)
        }
    }

    // MARK: One of each

    private static let options = [DSInputOption("Quiet"), DSInputOption("Neighbourhood")]
    private static let bar = [DSBarAction(.plus, label: "Add") {}, DSBarAction(.more, label: "More") {}]
    private static let tabs = [DSTabBarItem(id: 0, glyph: .plus, label: "Home"), DSTabBarItem(id: 1, glyph: .more, label: "Neighbourhood")]
    private static let words = "The ferry leaves a little later on Sundays."
    private static let markdown = DSMarkdownWords(list: { "List, \($0) items" }, quote: "Quote", table: "Table", copy: "Copy", copied: "Copied")
    private static let tree = DSTreeWords(expanded: "Open", collapsed: "Closed") { level, place, count in "Level \(level), \(place) of \(count)" }
    private static let reorder = DSReorderWords(
        handle: { "Move \($0)" }, lifted: { name, _, _ in name }, moved: { place, _ in "\(place)" }, dropped: { name, _, _ in name },
        cancelled: { name, _, _ in name }, moveUp: "Up", moveDown: "Down", moveToTop: "Top", moveToBottom: "Bottom"
    )
    private struct Row: Identifiable { let id: String }

    private static func some(_ view: @escaping @MainActor () -> some View) -> @MainActor () -> AnyView { { AnyView(view()) } }

    private static let items: [String: @MainActor () -> AnyView] = primitives.merging(inputs) { $1 }.merging(rows) { $1 }.merging(data) { $1 }.merging(around) { $1 }

    private static let primitives: [String: @MainActor () -> AnyView] = [
        "text": some { DSText(words) }, "icon": some { DSIcon(.plus) }, "surface": some { DSSurface { DSText(words) } }, "divider": some { DSDivider() },
        "image": some { DSImage(.sample(.one)) }, "avatar": some { DSAvatar("RO", size: .xl) },
        "avatarGroup": some { DSAvatarGroup(["RO", "MI", "KA"].map { DSAvatarGroupItem($0, name: $0) }) }, "skeleton": some { DSSkeleton() },
        "focusRing": some { DSFocusRing { DSText("Ring") } }, "button": some { DSButton("Share the list", leadingIcon: .plus, trailingIcon: .chevronDown) {} },
        "iconButton": some { DSIconButton(.plus, accessibilityLabel: "Neighbourhood", size: .large, label: .below) {} },
        "buttonGroup": some { DSButtonGroup(["Take", "Neighbourhood"].map { DSButtonGroupItem($0) {} }, distribution: .fill) },
        "splitButton": some { DSSplitButton("Share", menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {} },
        "fab": some { DSFloatingActionButton(.plus, labelContent: "New note", label: .extended) {} },
        "link": some { DSLink("Read the rest", trailingIcon: .chevronRight) {} },
        "actionTile": some {
            VStack {
                ForEach(DSActionTile.Layout.allCases, id: \.self) { layout in
                    DSActionTile(label: "Neighbourhood", layout: layout) {}
                    DSActionTile(label: "Neighbourhood", layout: layout, action: {}, trailing: { DSIconButton(.more, accessibilityLabel: "More") {} })
                }
            }
        },
        "swipeActions": some { DSSwipeActions(trailing: [DSSwipeAction(.plus, label: "Keep") {}]) { DSListItem("Seats") } },
    ]

    private static let inputs: [String: @MainActor () -> AnyView] = [
        "textInput": some { DSTextInput(text: .constant("Harbour"), placeholder: "Place") }, "textArea": some { DSTextArea(text: .constant(words)) },
        "searchField": some { DSSearchField(text: .constant("Soup"), placeholder: "Search", clearLabel: "Clear") },
        "formField": some { DSFormField("Neighbourhood") { DSTextInput(text: .constant("")) } },
        "fieldGroup": some { DSFieldGroup(fields: [DSGroupField { DSTextInput(text: .constant("From")) }, DSGroupField { DSTextInput(text: .constant("To")) }]) },
        "switch": some { DSSwitch(isOn: .constant(true), accessibilityLabel: "On") }, "checkbox": some { DSCheckbox("Neighbourhood", isChecked: .constant(true)) },
        "radioGroup": some { DSRadioGroup(options, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "segmentedControl": some { DSSegmentedControl(options, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "slider": some { DSSlider(value: .constant(0.5), accessibilityLabel: "Loud") },
        "stepper": some { DSStepper(value: .constant(2), in: 0 ... 9, accessibilityLabel: "Seats") },
        "select": some { DSSelect(options, selection: .constant("Quiet"), placeholder: "Kind") },
        "picker": some { DSPicker(options: ["Quiet", "Garden"].map { DSPickerOption($0, label: $0) }, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "dateTimePicker": some { DSDateAndTimePicker(accessibilityLabel: "Day") },
        "chips": some { DSChips(options, selection: .constant("Quiet"), layout: .wrap, accessibilityLabel: "Kind") },
        "inputChips": some { DSInputChips(tokens: .constant([DSInputToken("Neighbourhood")])) { $0 } },
        "codeInput": some { DSCodeInput(value: .constant("27")) },
    ]

    private static let rows: [String: @MainActor () -> AnyView] = [
        "listItem": some { DSListItem("Neighbourhood", subtitle: words, leading: .icon, trailing: .chevron) },
        "listGroup": some { DSListGroup { DSListItem("Seats"); DSListItem("Neighbourhood") } },
        "sectionHeader": some { DSSectionHeader("Neighbourhood") }, "keyValueRow": some { DSKeyValueRow("Neighbourhood", value: "4,118.20") },
        "treeRow": some { DSTreeRow("Neighbourhood", words: tree) },
        "reorderableList": some {
            DSReorderableList(rows: [Row(id: "Tea"), Row(id: "Soup")], accessibilityLabel: "List", words: reorder, name: \.id, onMove: { _, _ in }) { DSListItem($0.id) }
        },
        "accordion": some { DSAccordion([DSAccordionItem("Neighbourhood", content: words)], expandedLabel: "Open", collapsedLabel: "Closed") },
        "table": some { DSTable(columns: [DSTableColumn("Place"), DSTableColumn("Seats")], rows: [["Harbour", "4,118.20"]], accessibilityLabel: "Seats") },
        "featureItem": some { DSFeatureItem(.plus, title: "Neighbourhood") },
        "stepList": some { DSStepList([DSStep("Neighbourhood", state: .done), DSStep("Harbour", state: .upcoming)]) { "\($0)" } },
    ]

    private static let data: [String: @MainActor () -> AnyView] = [
        "card": some { DSCard("Neighbourhood", body: words) }, "selectableCard": some { DSSelectableCard("Neighbourhood", isSelected: true) {} },
        "tag": some { DSTag("Neighbourhood") }, "badge": some { DSBadge() }, "statTile": some { DSStatTile(value: "4,118.20", label: "Neighbourhood") },
        "charts": some { DSCharts(points: [DSChartPoint("Mon", value: 2), DSChartPoint("Tue", value: 5)], accessibilityLabel: "Rain", summary: "More", emptyText: "None") },
        "meter": some { DSMeter("Neighbourhood", value: 0.4) }, "mediaTile": some { DSMediaTile(.sample(.one), title: "Neighbourhood") {} },
        "carousel": some { DSCarousel(count: 3, accessibilityLabel: "Cards") { DSText("Card \($0)") } },
        "pageIndicator": some { DSPageIndicator(count: 5, current: 1, accessibilityLabel: "Page") },
        "codeSnippet": some { DSCodeSnippet("let soup = 2", copyLabel: "Copy", copiedLabel: "Copied") },
        "renderedMarkdown": some { DSRenderedMarkdown(DSMarkdownDocument([.paragraph([.text(words)])]), imageLabel: "Image", words: markdown) { _ in } },
        "chatMessage": some { DSChatMessage(.sent, text: words) },
        "chatThread": some { DSChatThread([.message(1, DSChatMessage(.reply, text: words))], accessibilityLabel: "Talk") },
        "clampedContent": some { DSClampedContent(moreLabel: "More") { DSText(words) } },
        "pictureOverlay": some { DSPictureOverlay { DSImage(.sample(.one)) } }, "spinner": some { DSSpinner() },
        "progressBar": some { DSProgressBar(accessibilityLabel: "Done") }, "progressRing": some { DSProgressRing(value: 0.4, label: "40%", size: .large) },
        "inlineNotice": some { DSInlineNotice(title: "Neighbourhood", body: words) }, "banner": some { DSBanner(words) }, "snackbar": some { DSSnackbar(words) },
        "emptyState": some { DSEmptyState(title: "Neighbourhood") },
        "statusStack": some {
            DSStatusStack(notices: [DSStatusStackNotice(id: "a", DSInlineNotice(body: words))], accessibilityLabel: "News", moreLabel: { "\($0)" }, lessLabel: "Less")
        },
        "statusLabel": some { DSStatusLabel("Neighbourhood") },
        "pullToRefresh": some { DSPullToRefresh(refreshLabel: "Refresh", refreshingLabel: "Busy", action: {}) { DSText(words) } },
    ]

    /// Bars, layouts and what lies over a page.
    private static let around: [String: @MainActor () -> AnyView] = [
        "topBar": some { DSTopBar("Neighbourhood", leading: .back, leadingLabel: "Back", actions: bar) }, "pageHeader": some { DSPageHeader("Neighbourhood") },
        "tabBar": some { DSTabBar(tabs, selection: .constant(0)) },
        "tabs": some { DSTabs([DSTabsItem(id: 0, label: "Day"), DSTabsItem(id: 1, label: "Neighbourhood")], selection: .constant(0), width: .fill) },
        "navigationRail": some { DSNavigationRail(tabs, selection: .constant(0), accessibilityLabel: "Places") },
        "navigationDrawer": some { DSNavigationDrawer([DSNavigationDrawerSection(items: tabs)], selection: .constant(0), accessibilityLabel: "Places") },
        "breadcrumbs": some { DSBreadcrumbs([DSBreadcrumb("Harbour"), DSBreadcrumb("Neighbourhood")], accessibilityLabel: "Path", moreLabel: "More") },
        "miniPlayer": some { DSMiniPlayer("Neighbourhood", source: .sample(.one), actions: [DSMiniPlayerAction(.plus, label: "Add") {}]) {} },
        "toolbar": some { DSToolbar(bar) }, "floatingDock": some { DSFloatingDock(bar) },
        "splitPane": some { DSSplitPane(label: "Panes", closedLabel: "Closed", showsSecondary: .constant(false)) { DSText(words) } secondary: { DSText(words) } },
        "mediaHeader": some { DSMediaHeader { DSImage(.sample(.one)) } },
        "bottomSheet": some { DSBottomSheet("Neighbourhood") { DSText(words) } },
        "dialog": some { DSDialog("Neighbourhood", message: words, actions: [DSOverlayAction("Close")]) },
        "modal": some { DSModal("Neighbourhood", leadingLabel: "Close") { DSText(words) } }, "menu": some { DSMenu([[.plain("Neighbourhood") {}]]) },
        "contextMenu": some { DSContextMenu([[.plain("Neighbourhood") {}]]) { DSText(words) } },
        "popover": some { DSPopover("Neighbourhood") { DSText("Here") } content: { DSText(words) } }, "tooltip": some { DSTooltip("Neighbourhood") },
        "imageViewer": some {
            DSImageViewer(
                "Harbour", pictures: [DSViewerPicture(.sample(.one), label: "One")], current: .constant(0),
                labels: DSImageViewerLabels(close: "Close", zoomIn: "In", zoomOut: "Out", previous: "Back", next: "Next") { "\($0) of \($1)" }
            )
        },
        "screenScaffold": some { DSScreenScaffold { DSText(words) } topBar: { DSTopBar("Neighbourhood", actions: bar) } },
        "readableColumn": some { DSReadableColumn { DSText(words) } }, "flowLayout": some { DSFlowLayout { DSTag("Harbour"); DSTag("Neighbourhood") } },
        "grid": some { DSGrid { DSText("Harbour"); DSText("Neighbourhood") } }, "bottomFade": some { DSBottomFade() },
        "splitRow": some { DSSplitRow { DSText("Neighbourhood") } end: { DSText("4,118.20") } },
        "edgeToEdge": some { DSEdgeToEdge { DSText(words) } }, "pageSection": some { DSPageSection { DSText(words) } },
    ]
}
