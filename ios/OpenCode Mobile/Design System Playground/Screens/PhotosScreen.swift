import DesignSystemKit
import PlaygroundCore
import SwiftUI

struct PhotosScreen: View {
    private static let photos: [(sample: DSSamplePicture, label: String)] = [
        (.one, "Hills from the old bridge"), (.three, "The shore at first light"), (.five, "Lit windows by the market"),
        (.two, "Hills on the way back"), (.four, "Low tide at the boathouse"), (.six, "The last street before home"),
    ]

    @State private var isOpen = false
    @State private var current = 0
    @State private var notices = ScreenNotices()
    @Environment(PlaygroundModel.self) private var model

    var body: some View {
        DSScreenScaffold {
            ScreenColumn {
                part("On the way out", 0 ..< 3)
                part("On the way back", 3 ..< 6)
            }
        } topBar: {
            DSTopBar("Photos", leading: .back, leadingLabel: "Back", onLeading: { model.open(page: nil) })
        } floating: {
            DSSnackbarHost(notices.host)
        }
        .dsImageViewer(
            isPresented: $isOpen, title: "Photos", pictures: Self.photos.map { DSViewerPicture(.sample($0.sample), label: $0.label) }, current: $current,
            actions: [DSBarAction(.share, label: "Share") {
                isOpen = false
                notices.tap("Share")
            }],
            labels: DSImageViewerLabels(
                close: "Close", zoomIn: "Zoom in", zoomOut: "Zoom out", previous: "Previous", next: "Next", position: { "\($0) of \($1)" }
            )
        )
        .startsWith("viewer") { isOpen = true }
    }

    private func part(_ title: String, _ places: Range<Int>) -> some View {
        ScreenGroup {
            DSSectionHeader(title)
            DSGrid(columns: .three) {
                ForEach(places, id: \.self) { place in
                    DSMediaTile(.sample(Self.photos[place].sample), accessibilityLabel: Self.photos[place].label) {
                        current = place
                        isOpen = true
                    }
                }
            }
        }
    }
}
