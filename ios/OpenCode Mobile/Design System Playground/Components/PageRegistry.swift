import SwiftUI

/// Every built page. Each catalogue group has its own file in `Groups/`; add pages there, not here.
enum PageRegistry {
    static let pages: [String: SpecimenPage] = [
        PrimitivesPages.pages, ActionsPages.pages, InputsPages.pages, ListsPages.pages, DataPages.pages,
        FeedbackPages.pages, NavigationPages.pages, OverlaysPages.pages, LayoutPages.pages,
    ].reduce(into: [:]) { $0.merge($1) { first, _ in first } }

    /// Those that follow a finger sideways without scrolling. What scrolls sideways is found without a name.
    static let sideways: Set = ["slider", "swipeActions", "reorderableList", "navigationDrawer", "splitPane", "imageViewer", "carousel"]
}
