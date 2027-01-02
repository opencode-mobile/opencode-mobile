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

    /// Every component but the ones this package still owes.
    nonisolated static let drawn = DSLibrary.shared.catalog.components.map(\.id).filter { !CatalogPending.components.contains($0) }

    @Test func everyComponentIsHere() {
        #expect(Set(Self.items.keys) == Set(Self.drawn))
    }

    @Test(arguments: GridItemTests.drawn) func everyComponentCanBeAnItem(id: String) throws {
        let item = try #require(Self.items[id], "a component without an item here"), theme = try Self.theme()
        for columns in DSGridColumns.allCases {
            for width in [120, 288] as [CGFloat] {
                let log = Log()
                let grid = DSGrid(columns: columns) {
                    Asked(log: log) { item(Words()) }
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

    /// A Grid has a column less where a word needs a wider one, which it only knows when the item says so.
    @Test(arguments: GridItemTests.drawn) func noWordBreaksWhileAColumnCanGo(id: String) throws {
        guard #available(macOS 15, *), !Self.overTheWindow.contains(id) else { return }
        let item = try #require(Self.items[id]), theme = try Self.theme(), gap = theme.component("grid").space("gap")
        /// The lines of the text that has the most.
        func most(_ lines: Lines, in view: some View, _ width: CGFloat) throws -> Int {
            let view = view.frame(width: width).environment(\.dsIconGrowth, 2).dynamicTypeSize(.accessibility5).drawnStill(in: theme)
            _ = try #require(ImageRenderer(content: view).cgImage)
            return lines.most
        }
        func inGrid(_ columns: DSGridColumns, _ width: CGFloat) throws -> (lines: Int, cell: CGFloat) {
            let log = Log(), lines = Lines()
            return (try most(lines, in: DSGrid(columns: columns) { Asked(log: log) { item(.single).textRenderer(lines) } }, width), log.cell)
        }
        func alone(_ width: CGFloat) throws -> Int {
            let lines = Lines()
            return try most(lines, in: item(.single).textRenderer(lines), width)
        }
        for columns in [DSGridColumns.two, .three] {
            for width in [240, 288, 340, 400, 480, 560, 640] as [CGFloat] {
                let (lines, cell) = try inGrid(columns, width)
                guard lines > 1, cell < width - 1 else { continue }
                // One that is no wider in a wider cell, such as a Navigation Rail, breaks it there too.
                let count = Int(((width + gap) / (cell + gap)).rounded())
                let wider = try (1 ..< count).map { try alone((width - gap * CGFloat($0 - 1)) / CGFloat($0)) }
                #expect(wider.allSatisfy { $0 > 1 }, "\(columns) in \(width), a cell of \(cell)")
            }
        }
    }

    /// These take the whole window and are never in a cell.
    private static let overTheWindow: Set = ["bottomSheet", "modal", "navigationDrawer", "imageViewer"]

    /// Finds the texts of more than one line.
    @available(macOS 15, *) private final class Lines: TextRenderer, @unchecked Sendable {
        nonisolated(unsafe) var most = 0
        nonisolated init() {}
        nonisolated func draw(layout: Text.Layout, in context: inout GraphicsContext) {
            most = max(most, layout.count)
            for line in layout { context.draw(line) }
        }
    }

    // MARK: What a Grid asks

    private final class Log {
        var answers: [(asked: ProposedViewSize, size: CGSize)] = []
        var placed = CGSize.zero
        var cell: CGFloat = 0
    }

    private struct Asked: Layout {
        let log: Log

        func sizeThatFits(proposal: ProposedViewSize, subviews: Subviews, cache _: inout ()) -> CGSize {
            let size = subviews.first?.sizeThatFits(proposal) ?? .zero
            log.answers.append((proposal, size))
            return size
        }

        func placeSubviews(in bounds: CGRect, proposal: ProposedViewSize, subviews: Subviews, cache nothing: inout ()) {
            log.cell = proposal.width ?? 0
            // A Grid does not ask one that is too wide for its cell already.
            for width in [0, 1, bounds.width / 2] { _ = sizeThatFits(proposal: ProposedViewSize(width: width, height: nil), subviews: subviews, cache: &nothing) }
            log.placed = subviews.first?.sizeThatFits(proposal) ?? .zero
            subviews.first?.place(at: bounds.origin, proposal: proposal)
        }
    }

    // MARK: One of each

    /// What the items say: their titles, and their longer texts.
    private struct Words {
        var title = "Neighbourhood", text = "The ferry leaves a little later on Sundays."
        /// One word everywhere, so a text of two lines is a broken word.
        static let single = Words(title: "Harbour", text: "Harbour")
        var options: [DSInputOption<String>] { [DSInputOption("Quiet"), DSInputOption(title)] }
        var tabs: [DSTabBarItem<Int>] { [DSTabBarItem(id: 0, glyph: .plus, label: "Home"), DSTabBarItem(id: 1, glyph: .more, label: title)] }
    }

    private typealias Item = @MainActor (Words) -> AnyView
    private static let bar = [DSBarAction(.plus, label: "Add") {}, DSBarAction(.more, label: "More") {}]
    private static let markdown = DSMarkdownWords(list: { "List, \($0) items" }, quote: "Quote", table: "Table", copy: "Copy", copied: "Copied")
    private static let tree = DSTreeWords(expanded: "Open", collapsed: "Closed") { level, place, count in "Level \(level), \(place) of \(count)" }
    private static let reorder = DSReorderWords(
        handle: { "Move \($0)" }, lifted: { name, _, _ in name }, moved: { place, _ in "\(place)" }, dropped: { name, _, _ in name },
        cancelled: { name, _, _ in name }, moveUp: "Up", moveDown: "Down", moveToTop: "Top", moveToBottom: "Bottom"
    )
    private struct Row: Identifiable { let id: String }

    private static func some(_ view: @escaping @MainActor (Words) -> some View) -> Item { { AnyView(view($0)) } }

    private static let items: [String: Item] = primitives.merging(inputs) { $1 }.merging(rows) { $1 }.merging(data) { $1 }.merging(around) { $1 }

    private static let primitives: [String: Item] = [
        "text": some { it in DSText(it.text) }, "icon": some { _ in DSIcon(.plus) }, "surface": some { it in DSSurface { DSText(it.text) } }, "divider": some { _ in DSDivider() },
        "image": some { _ in DSImage(.sample(.one)) }, "avatar": some { _ in DSAvatar("RO", size: .xl) },
        "avatarGroup": some { _ in DSAvatarGroup(["RO", "MI", "KA"].map { DSAvatarGroupItem($0, name: $0) }) }, "skeleton": some { _ in DSSkeleton() },
        "focusRing": some { _ in DSFocusRing { DSText("Ring") } }, "button": some { it in DSButton(it.title, leadingIcon: .plus, trailingIcon: .chevronDown) {} },
        "iconButton": some { it in DSIconButton(.plus, accessibilityLabel: it.title, size: .large, label: .below) {} },
        "buttonGroup": some { it in DSButtonGroup(["Take", it.title].map { DSButtonGroupItem($0) {} }, distribution: .fill) },
        "actionRow": some { it in DSActionRow { DSButton("Deny", emphasis: .secondary) {}; DSButton(it.title) {} } },
        "splitButton": some { _ in DSSplitButton("Share", menuAccessibilityLabel: "More", isMenuOpen: .constant(false)) {} },
        "fab": some { it in DSFloatingActionButton(.plus, labelContent: it.title, label: .extended) {} },
        "link": some { it in DSLink(it.title, trailingIcon: .chevronRight) {} },
        "actionTile": some { it in
            VStack {
                ForEach(DSActionTile.Layout.allCases, id: \.self) { layout in
                    DSActionTile(label: it.title, layout: layout) {}
                    DSActionTile(label: it.title, layout: layout, action: {}, trailing: { DSIconButton(.more, accessibilityLabel: "More") {} })
                }
            }
        },
        "swipeActions": some { _ in DSSwipeActions(trailing: [DSSwipeAction(.plus, label: "Keep") {}]) { DSListItem("Seats") } },
    ]

    private static let inputs: [String: Item] = [
        "textInput": some { _ in DSTextInput(text: .constant("Harbour"), placeholder: "Place") }, "textArea": some { it in DSTextArea(text: .constant(it.text)) },
        "searchField": some { _ in DSSearchField(text: .constant("Soup"), placeholder: "Search", clearLabel: "Clear") },
        "formField": some { it in DSFormField(it.title) { DSTextInput(text: .constant("")) } },
        "fieldGroup": some { _ in DSFieldGroup(fields: [DSGroupField { DSTextInput(text: .constant("From")) }, DSGroupField { DSTextInput(text: .constant("To")) }]) },
        "switch": some { _ in DSSwitch(isOn: .constant(true), accessibilityLabel: "On") }, "checkbox": some { it in DSCheckbox(it.title, isChecked: .constant(true)) },
        "radioGroup": some { it in DSRadioGroup(it.options, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "segmentedControl": some { it in DSSegmentedControl(it.options, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "slider": some { _ in DSSlider(value: .constant(0.5), accessibilityLabel: "Loud") },
        "stepper": some { _ in DSStepper(value: .constant(2), in: 0 ... 9, accessibilityLabel: "Seats") },
        "select": some { it in DSSelect(it.options, selection: .constant("Quiet"), placeholder: "Kind") },
        "picker": some { _ in DSPicker(options: ["Quiet", "Garden"].map { DSPickerOption($0, label: $0) }, selection: .constant("Quiet"), accessibilityLabel: "Kind") },
        "dateTimePicker": some { _ in DSDateAndTimePicker(accessibilityLabel: "Day") },
        "chips": some { it in DSChips(it.options, selection: .constant("Quiet"), layout: .wrap, accessibilityLabel: "Kind") },
        "inputChips": some { it in DSInputChips(tokens: .constant([DSInputToken(it.title)])) { $0 } },
        "codeInput": some { _ in DSCodeInput(value: .constant("27")) },
    ]

    private static let rows: [String: Item] = [
        "listItem": some { it in DSListItem(it.title, subtitle: it.text, leading: .icon, trailing: .chevron) },
        "listGroup": some { it in DSListGroup { DSListItem("Seats"); DSListItem(it.title) } },
        "sectionHeader": some { it in DSSectionHeader(it.title) }, "keyValueRow": some { it in DSKeyValueRow(it.title, value: "4,118.20") },
        "treeRow": some { it in DSTreeRow(it.title, words: tree) },
        "reorderableList": some { _ in
            DSReorderableList(rows: [Row(id: "Tea"), Row(id: "Soup")], accessibilityLabel: "List", words: reorder, name: \.id, onMove: { _, _ in }) { DSListItem($0.id) }
        },
        "accordion": some { it in DSAccordion([DSAccordionItem(it.title, content: it.text)], expandedLabel: "Open", collapsedLabel: "Closed") },
        "table": some { _ in DSTable(columns: [DSTableColumn("Place"), DSTableColumn("Seats")], rows: [["Harbour", "4,118.20"]], accessibilityLabel: "Seats") },
        "featureItem": some { it in DSFeatureItem(.plus, title: it.title) },
        "stepList": some { it in DSStepList([DSStep(it.title, state: .done), DSStep("Harbour", state: .upcoming)]) { "\($0)" } },
    ]

    private static let data: [String: Item] = [
        "card": some { it in DSCard(it.title, body: it.text) }, "selectableCard": some { it in DSSelectableCard(it.title, isSelected: true) {} },
        "tag": some { it in DSTag(it.title) }, "badge": some { _ in DSBadge() }, "statTile": some { it in DSStatTile(value: "4,118.20", label: it.title) },
        "charts": some { _ in DSCharts(points: [DSChartPoint("Mon", value: 2), DSChartPoint("Tue", value: 5)], accessibilityLabel: "Rain", summary: "More", emptyText: "None") },
        "meter": some { it in DSMeter(it.title, value: 0.4) }, "mediaTile": some { it in DSMediaTile(.sample(.one), title: it.title) {} },
        "carousel": some { it in DSCarousel(count: 3, accessibilityLabel: "Cards") { DSText($0 == 0 ? it.title : "Card") } },
        "pageIndicator": some { _ in DSPageIndicator(count: 5, current: 1, accessibilityLabel: "Page") },
        "codeSnippet": some { it in DSCodeSnippet(it.title, copyLabel: "Copy", copiedLabel: "Copied") },
        "renderedMarkdown": some { it in DSRenderedMarkdown(DSMarkdownDocument([.paragraph([.text(it.text)])]), imageLabel: "Image", words: markdown) { _ in } },
        "chatMessage": some { it in DSChatMessage(.sent, text: it.text) },
        "chatThread": some { it in DSChatThread([.message(1, DSChatMessage(.reply, text: it.text))], accessibilityLabel: "Talk") },
        "clampedContent": some { it in DSClampedContent(moreLabel: "More") { DSText(it.text) } },
        "pictureOverlay": some { _ in DSPictureOverlay { DSImage(.sample(.one)) } }, "spinner": some { _ in DSSpinner() },
        "progressBar": some { _ in DSProgressBar(accessibilityLabel: "Done") }, "progressRing": some { _ in DSProgressRing(value: 0.4, label: "40%", size: .large) },
        "inlineNotice": some { it in DSInlineNotice(title: it.title, body: it.text) }, "banner": some { it in DSBanner(it.text) }, "snackbar": some { it in DSSnackbar(it.text) },
        "emptyState": some { it in DSEmptyState(title: it.title) },
        "statusStack": some { it in
            DSStatusStack(notices: [DSStatusStackNotice(id: "a", DSInlineNotice(body: it.text))], accessibilityLabel: "News", moreLabel: { "\($0)" }, lessLabel: "Less")
        },
        "statusLabel": some { it in DSStatusLabel(it.title) },
        "pullToRefresh": some { it in DSPullToRefresh(refreshLabel: "Refresh", refreshingLabel: "Busy", action: {}) { DSText(it.text) } },
    ]

    /// Bars, layouts and what lies over a page.
    private static let around: [String: Item] = [
        "topBar": some { it in DSTopBar(it.title, leading: .back, leadingLabel: "Back", actions: bar) }, "pageHeader": some { it in DSPageHeader(it.title) },
        "tabBar": some { it in DSTabBar(it.tabs, selection: .constant(0)) },
        "tabs": some { it in DSTabs([DSTabsItem(id: 0, label: "Day"), DSTabsItem(id: 1, label: it.title)], selection: .constant(0), width: .fill) },
        "navigationRail": some { it in DSNavigationRail(it.tabs, selection: .constant(0), accessibilityLabel: "Places") },
        "navigationDrawer": some { it in DSNavigationDrawer([DSNavigationDrawerSection(items: it.tabs)], selection: .constant(0), accessibilityLabel: "Places") },
        "breadcrumbs": some { it in DSBreadcrumbs([DSBreadcrumb("Harbour"), DSBreadcrumb(it.title)], accessibilityLabel: "Path", moreLabel: "More") },
        "miniPlayer": some { it in DSMiniPlayer(it.title, source: .sample(.one), actions: [DSMiniPlayerAction(.plus, label: "Add") {}]) {} },
        "toolbar": some { _ in DSToolbar(bar) }, "floatingDock": some { _ in DSFloatingDock(bar) },
        "splitPane": some { it in DSSplitPane(label: "Panes", closedLabel: "Closed", showsSecondary: .constant(false)) { DSText(it.text) } secondary: { DSText(it.text) } },
        "mediaHeader": some { _ in DSMediaHeader { DSImage(.sample(.one)) } },
        "bottomSheet": some { it in DSBottomSheet(it.title) { DSText(it.text) } },
        "dialog": some { it in DSDialog(it.title, message: it.text, actions: [DSOverlayAction("Close")]) },
        "modal": some { it in DSModal(it.title, leadingLabel: "Close") { DSText(it.text) } }, "menu": some { it in DSMenu([[.plain(it.title) {}]]) },
        "contextMenu": some { it in DSContextMenu([[.plain(it.title) {}]]) { DSText(it.text) } },
        "popover": some { it in DSPopover(it.title) { DSText("Here") } content: { DSText(it.text) } }, "tooltip": some { it in DSTooltip(it.title) },
        "imageViewer": some { _ in
            DSImageViewer(
                "Harbour", pictures: [DSViewerPicture(.sample(.one), label: "One")], current: .constant(0),
                labels: DSImageViewerLabels(close: "Close", zoomIn: "In", zoomOut: "Out", previous: "Back", next: "Next") { "\($0) of \($1)" }
            )
        },
        "screenScaffold": some { it in DSScreenScaffold { DSText(it.text) } topBar: { DSTopBar(it.title, actions: bar) } },
        "readableColumn": some { it in DSReadableColumn { DSText(it.text) } }, "flowLayout": some { it in DSFlowLayout { DSTag("Harbour"); DSTag(it.title) } },
        "grid": some { it in DSGrid { DSText("Harbour"); DSText(it.title) } }, "bottomFade": some { _ in DSBottomFade() },
        "splitRow": some { it in DSSplitRow { DSText(it.title) } end: { DSText("4,118.20") } },
        "edgeToEdge": some { it in DSEdgeToEdge { DSText(it.text) } }, "pageSection": some { it in DSPageSection { DSText(it.text) } },
    ]
}
