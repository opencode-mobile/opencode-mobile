import DesignSystemKit
import SwiftUI

/// Pages of the `layout` group, by catalogue id.
enum LayoutPages {
    static let pages: [String: SpecimenPage] = [
        "screenScaffold": SpecimenPage { ScreenScaffoldSpecimens() },
        "readableColumn": SpecimenPage { ReadableColumnSpecimens() },
        "flowLayout": SpecimenPage { FlowLayoutSpecimens() },
        "grid": SpecimenPage { GridSpecimens() },
        "bottomFade": SpecimenPage { BottomFadeSpecimens() },
    ]

    /// This group's part of the Compare overview.
    static let overview: SpecimenPage? = SpecimenPage { LayoutOverview() }
}

private struct LayoutOverview: View {
    var body: some View {
        SampleFlow()
        DSGrid(columns: .three) { SampleCells(count: 3) }
        FadedNotes()
    }
}

/// A labelled cell for the layouts to place.
private struct SampleCell: View {
    let text: String
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSSurface {
            DSText(text, role: .label)
                .frame(maxWidth: .infinity, maxHeight: .infinity, alignment: .leading)
                .padding(theme.space.lg)
        }
    }
}

private struct SampleCells: View {
    let count: Int

    var body: some View {
        ForEach(1 ... count, id: \.self) { SampleCell(text: "\($0)") }
    }
}

private struct SampleNotes: View {
    @Environment(\.dsTheme) private var theme

    private static let notes = [
        "Pack the small tent", "Book the early train", "Charge the camera", "Fill two bottles",
        "Check the tide table", "Bring a paper map", "Call the campsite", "Leave the key next door",
    ]

    var body: some View {
        VStack(spacing: theme.space.sm) {
            ForEach(Self.notes, id: \.self) { SampleCell(text: $0).fixedSize(horizontal: false, vertical: true) }
        }
    }
}

private struct SampleFlow: View {
    private static let labels = ["Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers"]

    var body: some View {
        DSFlowLayout {
            ForEach(Self.labels, id: \.self) { DSTag($0) }
        }
    }
}

private struct ScreenScaffoldSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("All slots") {
            DSScreenScaffold {
                SampleNotes()
            } topBar: {
                DSTopBar("Packing list", actions: [DSBarAction(.search, label: "Search") {}])
            } bottomBar: {
                DSToolbar { DSButton("Share list", width: .fill) {} }
            } floating: {
                DSFloatingActionButton(.plus, labelContent: "Add item") {}
            }
            .modifier(SamplePhone())
        }
        ForEach(["floating", "docked"], id: \.self) { container in
            SpecimenSection("A button beside a \(container) Tab Bar") {
                DSScreenScaffold {
                    SampleNotes()
                } bottomBar: {
                    SampleShortTabBar()
                } besideTabBar: {
                    DSFloatingActionButton(.edit, labelContent: "New note") {}
                }
                .environment(\.dsTheme, theme.overriding("tabBar", ["container": container]))
                .modifier(SamplePhone())
            }
        }
        SpecimenSection("Content only, bgSubtle") {
            DSScreenScaffold { SampleNotes() }
                .overlay(alignment: .bottom) { DSBottomFade() }
                .environment(\.dsTheme, theme.overriding("screenScaffold", ["fill": "bgSubtle"]))
                .modifier(SamplePhone())
        }
    }
}

private struct SampleShortTabBar: View {
    @State private var selection = "home"

    var body: some View {
        DSTabBar([
            DSTabBarItem(id: "home", glyph: .home, label: "Home"),
            DSTabBarItem(id: "search", glyph: .search, label: "Search"),
            DSTabBarItem(id: "inbox", glyph: .inbox, label: "Inbox"),
        ], selection: $selection, labels: .none)
    }
}

/// A phone-shaped frame around a sample screen.
private struct SamplePhone: ViewModifier {
    @Environment(\.dsTheme) private var theme

    func body(content: Content) -> some View {
        let shape = dsShape(theme.shape.xl)
        Color.clear
            .aspectRatio(9 / 17, contentMode: .fit)
            .overlay { content }
            .clipShape(shape)
            .overlay { shape.strokeBorder(theme.colors.borderStrong, lineWidth: theme.stroke.thick).allowsHitTesting(false) }
            .frame(maxWidth: theme.size.touch * 8)
    }
}

private struct ReadableColumnSpecimens: View {
    @Environment(\.dsTheme) private var theme

    private static let text = """
    The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. \
    Stop there. The light is best just before six, and the last bus waits at the bottom of the hill until half past seven.
    """

    var body: some View {
        SpecimenSection("Width, scroll sideways on a phone") {
            ScrollView(.horizontal) {
                VStack(alignment: .leading, spacing: theme.space.md) {
                    ForEach(DSReadableColumnWidth.allCases, id: \.self) { width in
                        DSReadableColumn(width: width) { DSText("\(width.rawValue): \(Self.text)") }
                            .fixedSize(horizontal: true, vertical: false)
                            .background { Outline() }
                    }
                }
            }
        }
        SpecimenSection("In this page") {
            DSReadableColumn { DSText(Self.text) }
        }
    }
}

/// Shows how much room a layout was given.
private struct Outline: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        Rectangle().fill(theme.colors.surfaceSunken)
    }
}

private struct FlowLayoutSpecimens: View {
    var body: some View {
        SpecimenSection("Wraps") { SampleFlow() }
        SpecimenSection("Items of different heights") {
            DSFlowLayout {
                DSButton("Regular", emphasis: .secondary) {}
                DSButton("Compact", emphasis: .secondary, size: .compact) {}
                DSText("Text")
                DSIconButton(.plus, accessibilityLabel: "Add") {}
            }
        }
    }
}

private struct GridSpecimens: View {
    var body: some View {
        ForEach(DSGridColumns.allCases, id: \.self) { columns in
            SpecimenSection("Columns, \(columns.rawValue)") {
                DSGrid(columns: columns) { SampleCells(count: 6) }
            }
        }
    }
}

/// A list that scrolls out under a fade.
private struct FadedNotes: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScrollView { SampleNotes() }
            .frame(height: theme.size.row * 4)
            .overlay(alignment: .bottom) { DSBottomFade() }
    }
}

private struct BottomFadeSpecimens: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        SpecimenSection("Over scrolling content") { FadedNotes() }
        SpecimenSection("Over a plain block") {
            Rectangle().fill(theme.colors.surfaceInverse)
                .frame(height: theme.size.row * 2)
                .overlay(alignment: .bottom) { DSBottomFade() }
        }
    }
}
