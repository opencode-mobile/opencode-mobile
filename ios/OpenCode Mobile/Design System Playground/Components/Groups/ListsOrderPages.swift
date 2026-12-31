import DesignSystemKit
import PlaygroundCore
import SwiftUI

extension ListsPages {
    /// The components of the `lists` group with columns, levels or an order.
    static let orders: [String: SpecimenPage] = ["table": table, "treeRow": treeRow, "reorderableList": reorderableList]

    // MARK: Table

    private static let table = SpecimenPage.wide(ownStates: ["sorted"], extra: [
        ExtraBlock("more columns than fit", ExtraItem(isWide: true) { PartsTable(isWide: true) }),
    ], settings: [
        ExtraBlock("table", setting: "container", ["plain", "card"], isWide: true) { PartsTable() },
        ExtraBlock("radius", cardRadius("none"), cardRadius("md"), cardRadius("xl")),
        ExtraBlock("table", setting: "stripes", ["none", "rows"], isWide: true) { PartsTable() },
        ExtraBlock("table", setting: "headerFill", ["none", "sunken"], isWide: true) { PartsTable() },
        ExtraBlock("table", setting: "stroke", ["none", "hairline", "thick"], isWide: true) { PartsTable() },
    ]) { PartsTable(density: $0.variant("density"), isSortable: $0.state == "sorted") }

    private static func cardRadius(_ radius: String) -> ExtraItem {
        ExtraItem(radius, isWide: true) { PartsTable().specimenSettings("table", ["container": "card", "radius": radius]) }
    }

    // MARK: Tree Row

    private static let treeRow = SpecimenPage.wide(ownStates: ["collapsed", "expanded", "selected"], extra: [
        ExtraBlock("a tree", ExtraItem("try it", isWide: true) { shelf }),
        ExtraBlock("depth", leaf(0), leaf(1), leaf(2), leaf(6)),
        ExtraBlock("trailing, long title", ExtraItem(isWide: true) {
            DSTreeRow("Everything we want to walk before the autumn storms", glyph: .folder, words: .sample, trailing: {
                DSBadge(kind: .count, tone: .neutral, count: 3)
            })
        }),
        ExtraBlock("two lines, a tag, dimmed, on its way", ExtraItem(isWide: true) { parts }),
    ], settings: [
        ExtraBlock("treeRow", setting: "indicator", ["start", "end", "none"], isWide: true) { shelf },
        ExtraBlock("treeRow", setting: "indent", ["glyph", "tight"], isWide: true) { shelf },
        ExtraBlock("treeRow", setting: "guide", ["none", "line"], isWide: true) { shelf },
        ExtraBlock("treeRow", setting: "selected", ["tonal", "text", "surface"], isWide: true) { selected },
        ExtraBlock("treeRow", setting: "radius", ["none", "md", "full"], isWide: true) { selected },
        ExtraBlock("treeRow", setting: "subtitleColor", ["textMuted", "textSubtle", "textFaint"], isWide: true) { parts },
        ExtraBlock("treeRow", setting: "chevronColor", ["textMuted", "glyphMuted", "glyphFaint"], isWide: true) { shelf },
        ExtraBlock("treeRow", setting: "glyphColor", ["textMuted", "glyphMuted"], isWide: true) { shelf },
    ]) { props in
        DSTreeRow(
            "Weekend walks", kind: props.variant("kind"), glyph: .folder, isExpanded: props.state == "expanded", isSelected: props.state == "selected",
            words: .sample
        )
    }

    private static var selected: some View { DSTreeRow("Weekend walks", kind: .leaf, glyph: .folder, isSelected: true, words: .sample) }

    private static var parts: some View {
        DSTreeRow(items: [
            DSTreeItem(glyph: .folder, title: "Weekend walks", subtitle: "Four of them by the water", items: []),
            DSTreeItem(glyph: .folder, title: "Winter", tag: "Closed", isDimmed: true, items: []),
            DSTreeItem(glyph: .folder, title: "Shared with you", isLoading: true, loadingLabel: "Loading", items: []),
        ], accessibilityLabel: "Collections", words: .sample) { _ in }
    }

    private static func leaf(_ depth: Int) -> ExtraItem {
        ExtraItem(depth.formatted(), isWide: true) { DSTreeRow("Harbour and back", kind: .leaf, glyph: .pin, depth: depth, words: .sample) }
    }

    private static var shelf: some View {
        DSTreeRow(items: [
            DSTreeItem(glyph: .folder, title: "Weekend walks", isOpen: true, items: [
                DSTreeItem(glyph: .pin, title: "Harbour and back"),
                DSTreeItem(glyph: .folder, title: "With the dog", isOpen: true, items: [
                    DSTreeItem(glyph: .pin, title: "Canal at dusk"), DSTreeItem(glyph: .pin, title: "Lake shore"),
                ]),
            ]),
            DSTreeItem(glyph: .folder, title: "Rainy days", items: [DSTreeItem(glyph: .pin, title: "Old town loop")]),
        ], accessibilityLabel: "Collections", words: .sample) { _ in }
    }

    // MARK: Reorderable List

    private static let reorderableList = SpecimenPage.wide(ownStates: ["lifted"], extra: [
        ExtraBlock("rows of two lines, with a leading icon", ExtraItem(isWide: true) {
            StopsSample(stops: [("Ferry steps", "Start here"), ("Harbour light", "Ring the bell"), ("Fish market", "Closed on Mondays")])
        }),
    ], settings: [
        ExtraBlock("reorderableList", setting: "handle", ["grip", "bars"], isWide: true) { StopsSample() },
        ExtraBlock("reorderableList", setting: "separator", ["none", "divider"], isWide: true) { StopsSample() },
        lifted("liftFill", ["raised", "tonal"]), lifted("place", ["empty", "sunken", "line"]), lifted("liftElevation", ["none", "low", "high"]),
        lifted("liftStroke", ["none", "thin", "thick"]), lifted("liftRadius", ["none", "md", "xl"]),
    ]) { props in
        StopsSample(handleSide: props.variant("handleSide")).dsPreviewState(props.state == "lifted" ? .pressed : nil)
    }

    private static func lifted(_ setting: String, _ values: [String]) -> ExtraBlock {
        ExtraBlock("reorderableList", setting: setting, values, isWide: true) { StopsSample().dsPreviewState(.pressed).isPicture() }
    }
}

/// The parts of a walk. The numbers sort as numbers.
private struct PartsTable: View {
    var density = DSTableDensity.regular
    var isSortable = false
    /// With more columns than fit on a phone.
    var isWide = false
    @SpecimenValue private var sort = DSTableSort(column: 1)

    private static let parts: [(name: String, numbers: [Double], more: [String])] = [
        ("Ferry steps", [0.6, 8, 4], ["Paved", "Steps at both ends"]),
        ("Harbour light", [0.9, 12, 9], ["Stone, uneven", "Under water at a spring tide"]),
        ("Fish market", [1.4, 15, 6], ["Paved", "Closed on Mondays"]),
    ]

    var body: some View {
        DSTable(
            columns: [DSTableColumn("Part", isSortable: isSortable)] + ["Distance", "Time", "Climb"].map { DSTableColumn($0, align: .number, isSortable: isSortable) }
                + (isWide ? ["Surface", "What to know"].map { DSTableColumn($0) } : []),
            rows: parts.map { part in
                [part.name] + zip(part.numbers, ["km", "min", "m"]).map { "\($0.formatted()) \($1)" } + (isWide ? part.more : [])
            },
            sort: isSortable ? sort : nil, density: density, accessibilityLabel: "Parts of the walk", ascendingLabel: "Sorted, lowest first",
            descendingLabel: "Sorted, highest first", unsortedLabel: "Not sorted"
        ) { sort = $0 }
    }

    private var parts: [(name: String, numbers: [Double], more: [String])] {
        guard isSortable else { return Self.parts }
        let sorted = Self.parts.sorted { sort.column == 0 ? $0.name < $1.name : $0.numbers[sort.column - 1] < $1.numbers[sort.column - 1] }
        return sort.direction == .ascending ? sorted : sorted.reversed()
    }
}

private struct StopsSample: View {
    private struct Stop: Identifiable {
        let title, detail: String
        var id: String { title }
    }

    let handleSide: DSReorderableListHandleSide
    @SpecimenValue private var stops: [Stop]

    init(handleSide: DSReorderableListHandleSide = .end, stops: [(String, String)] = ["Ferry steps", "Harbour light", "Fish market", "Corner bakery"].map { ($0, "") }) {
        self.handleSide = handleSide
        _stops = SpecimenValue(wrappedValue: stops.map { Stop(title: $0.0, detail: $0.1) })
    }

    var body: some View {
        DSReorderableList(rows: stops, handleSide: handleSide, accessibilityLabel: "Stops", words: .sample, name: \.title) { from, to in
            stops.insert(stops.remove(at: from), at: to)
        } row: { stop in
            if stop.detail.isEmpty { DSListItem(stop.title) } else {
                DSListItem(stop.title, subtitle: stop.detail, lines: .two, leading: .icon, leadingContent: { DSIcon(.pin) })
            }
        }
    }
}
