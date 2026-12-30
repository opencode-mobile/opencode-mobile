import DesignSystemKit
import SwiftUI

struct OpenCodeListGroup<Data: RandomAccessCollection, ID: Hashable, RowContent: View>: View {
    private let items: [Data.Element]
    private let itemID: KeyPath<Data.Element, ID>
    private let rowContent: (Data.Element) -> RowContent

    init(
        _ data: Data,
        id: KeyPath<Data.Element, ID>,
        @ViewBuilder rowContent: @escaping (Data.Element) -> RowContent
    ) {
        items = Array(data)
        itemID = id
        self.rowContent = rowContent
    }

    var body: some View {
        if !items.isEmpty {
            DSListGroup(items, id: itemID, row: rowContent)
                .openCodeFocusGroup(.vertical)
        }
    }
}

#Preview("List Group") {
    OpenCodeListGroup(["Sources/App.swift", "README.md", "Tests/AppTests.swift"], id: \.self) { path in
        OpenCodeListItem(title: .verbatim(path), accessory: .disclosure)
    }
    .padding()
    .openCodeTheme()
}
