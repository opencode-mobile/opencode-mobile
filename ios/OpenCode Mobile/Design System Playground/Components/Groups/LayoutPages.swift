import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `layout` group, by catalogue id.
enum LayoutPages {
    static let pages: [String: SpecimenPage] = [
        "screenScaffold": .wide(extra: [
            ExtraBlock("wash", ExtraItem(isWide: true) { SampleScaffold(wash: DSSamplePicture.two.sky) }),
        ]) { SampleScaffold(placement: $0.variant("placement")) },
        "pageSection": pageSection,
        "edgeToEdge": .wide { EdgeSample(kind: $0.variant("kind"), flush: $0.variant("flush")) },
        "readableColumn": .wide { props in DSReadableColumn(width: props.variant("width")) { DSText(shore) } },
        "flowLayout": .wide { _ in
            DSFlowLayout {
                ForEach(["Beach", "Mountains", "Quiet", "Near a station", "Dogs welcome", "Open all year", "Showers"], id: \.self) {
                    DSButton($0, emphasis: .secondary, size: .compact) {}
                }
            }
        },
        "grid": .wide { props in DSGrid(columns: props.variant("columns")) { ForEach(1 ... 6, id: \.self) { SampleCell(text: "\($0)") } } },
        "bottomFade": .wide(extra: [ExtraBlock("over scrolling content", ExtraItem(isWide: true) { FadedNotes() })]) { _ in
            DSBottomFade()
        },
        "splitRow": .wide(extra: [
            ExtraBlock("Buttons", ExtraItem(isWide: true) {
                DSSplitRow {
                    DSButton("Decline", emphasis: .danger, size: .compact) {}
                } end: {
                    DSButton("Later", emphasis: .secondary, size: .compact) {}
                    DSButton("Accept", size: .compact) {}
                }
            }),
            ExtraBlock("glyphEdge, compact", ExtraItem(isWide: true) {
                SplitSample(startGap: .none, endGap: .none, glyphEdge: .both, size: .compact)
            }),
            ExtraBlock("too long for one line", ExtraItem(isWide: true) { SplitSample(isLong: true) }),
        ], settings: [
            ExtraBlock("splitRow", setting: "gap", ["xs", "sm", "lg"], isWide: true) { SplitSample() },
            ExtraBlock("splitRow", setting: "lineGap", ["none", "sm", "lg"], isWide: true) { SplitSample(isLong: true) },
        ]) {
            SplitSample(align: $0.variant("align"), startGap: $0.variant("startGap"), endGap: $0.variant("endGap"), glyphEdge: $0.variant("glyphEdge"))
        },
    ]

    private static let shore = """
    The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. \
    Stop there. The light is best just before six, and the last bus waits at the bottom of the hill until half past seven.
    """
}

private struct SplitSample: View {
    var align = DSSplitRowAlign.center
    var startGap = DSSplitRowGap.regular
    var endGap = DSSplitRowGap.regular
    var glyphEdge = DSSplitRowGlyphEdge.none
    var size = DSIconButton.Size.regular
    var isLong = false

    var body: some View {
        // What a gap of `none` and `glyphEdge` are for.
        let hasEdge = glyphEdge != .none
        DSSplitRow(align: align, startGap: startGap, endGap: endGap, glyphEdge: glyphEdge) {
            if hasEdge || startGap == .none {
                button(.download, "Download")
                button(.share, "Share")
            } else {
                DSAvatar("MW", size: .medium)
                DSText(isLong ? "Everyone has arrived at the hut" : "Morning walk", role: .label)
            }
        } end: {
            if hasEdge || endGap == .none {
                button(.bookmark, "Save")
                button(.more, "More")
            } else {
                DSIcon(.clock, size: .small, tone: .muted)
                DSText(isLong ? "Updated a minute ago" : "now", role: .caption, tone: .muted)
            }
        }
    }

    private func button(_ glyph: DSGlyph, _ label: String) -> some View {
        DSIconButton(glyph, accessibilityLabel: label, emphasis: .tertiary, size: size) {}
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

/// The top of a page between its edges.
private struct EdgeSample: View {
    let kind: DSEdgeToEdgeKind
    let flush: DSEdgeToEdgeFlush
    @Environment(\.dsTheme) private var theme

    var body: some View {
        VStack(spacing: theme.space.lg) {
            if flush == .none { SampleCell(text: "Pack the small tent") }
            DSEdgeToEdge(kind: kind, flush: flush) {
                if kind == .scroll {
                    InputDemo(String?.some("Near water")) {
                        DSChips(ChipsSample.filters, selection: $0, accessibilityLabel: "Sample")
                    }
                } else {
                    DSBanner("The path by the river is closed.", tone: .info)
                }
            }
            SampleCell(text: flush == .none ? "Book the early train" : "Pack the small tent")
        }
        .fixedSize(horizontal: false, vertical: true)
        .dsScreenInset()
        .padding(.vertical, theme.space.md)
        .clipped()
        .overlay { Rectangle().strokeBorder(theme.colors.borderStrong, lineWidth: theme.stroke.thin).allowsHitTesting(false) }
    }
}

private struct SampleScaffold: View {
    var placement = DSScreenScaffoldPlacement.top
    var wash: Color?

    var body: some View {
        DSScreenScaffold(placement: placement, wash: wash) {
            if placement == .top || placement == .fill { SampleNotes() } else { cell("Pack the small tent") }
        } foot: {
            if placement == .spread { cell("Leave the key next door") }
        } topBar: {
            DSTopBar("Packing list", actions: [DSBarAction(.search, label: "Search") {}])
        } bottomBar: {
            DSToolbar { DSButton("Share list", width: .fill) {} }
        } floating: {
            if placement == .top { DSFloatingActionButton(.plus, labelContent: "Add item") {} }
        }
        .modifier(SamplePhone())
    }

    private func cell(_ text: String) -> some View { SampleCell(text: text).fixedSize(horizontal: false, vertical: true) }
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

/// A list that scrolls out under a fade.
private struct FadedNotes: View {
    @Environment(\.dsTheme) private var theme

    var body: some View {
        ScrollView { SampleNotes() }
            .frame(height: theme.size.row * 4)
            .overlay(alignment: .bottom) { DSBottomFade() }
    }
}
