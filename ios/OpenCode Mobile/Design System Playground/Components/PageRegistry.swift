import SwiftUI

/// The specimens of one component. The same view fills its page and its Compare columns.
struct SpecimenPage {
    let content: () -> AnyView

    init(@ViewBuilder _ content: @escaping () -> some View) {
        self.content = { AnyView(content()) }
    }
}

/// Every built page. Each catalogue group has its own file in `Groups/`; add pages there, not here.
enum PageRegistry {
    static let pages: [String: SpecimenPage] = [
        PrimitivesPages.pages, ActionsPages.pages, InputsPages.pages, ListsPages.pages, DataPages.pages,
        FeedbackPages.pages, NavigationPages.pages, OverlaysPages.pages, LayoutPages.pages,
    ].reduce(into: [:]) { $0.merge($1) { first, _ in first } }

    /// The parts of the Compare overview, in catalogue order.
    static let overview: [SpecimenPage] = [
        PrimitivesPages.overview, ActionsPages.overview, InputsPages.overview, ListsPages.overview, DataPages.overview,
        FeedbackPages.overview, NavigationPages.overview, OverlaysPages.overview, LayoutPages.overview,
    ].compactMap(\.self)
}
