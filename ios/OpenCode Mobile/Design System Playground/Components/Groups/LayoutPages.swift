import DesignSystemKit
import PlaygroundCore
import SwiftUI

/// Pages of the `layout` group, by catalogue id.
enum LayoutPages {
    static let pages: [String: SpecimenPage] = [
        "screenScaffold": .wide(extra: [
            ExtraBlock("wash", ExtraItem(isWide: true) { SampleScaffold(wash: DSSamplePicture.two.sky) }),
        ]) { _ in SampleScaffold() },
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
    ]

    private static let shore = """
    The path follows the shore for an hour, then climbs through pines to a flat rock where the whole bay opens up. \
    Stop there. The light is best just before six, and the last bus waits at the bottom of the hill until half past seven.
    """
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

private struct SampleScaffold: View {
    var wash: Color?

    var body: some View {
        DSScreenScaffold(wash: wash) {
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
