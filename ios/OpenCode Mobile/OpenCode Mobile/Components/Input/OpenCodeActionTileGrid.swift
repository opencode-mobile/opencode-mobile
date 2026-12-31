import DesignSystemKit
import SwiftUI

struct OpenCodeActionTileGrid<Item: Hashable>: View {
    let items: [Item]
    let tile: (Item) -> OpenCodeActionTile

    var body: some View {
        DSGrid(
            columns: .adaptive,
            minItemWidth: OpenCodeLayout.actionTileGridMinColumnWidth,
            minColumns: OpenCodeLayout.actionTileGridMinColumns,
            maxColumns: OpenCodeLayout.actionTileGridMaxColumns
        ) {
            ForEach(items, id: \.self) { tile($0) }
        }
        .padding(.horizontal, OpenCodeLayout.actionTileGridPaddingHorizontal)
    }
}
