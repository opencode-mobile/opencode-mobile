import SwiftUI

/// How a Card or a Surface stands in the item of a Carousel around it.
enum DSCarouselItemKind { case own, equal }

extension EnvironmentValues {
    /// Nil outside of a Carousel. With `equal` a Card or a Surface is as tall as its item.
    @Entry var dsCarouselItem: DSCarouselItemKind?
}

/// Reaches out over the text edge at both sides. In a Carousel it does not, where it would stand over its neighbours.
struct DSOutset: ViewModifier {
    let distance: CGFloat
    @Environment(\.dsCarouselItem) private var carouselItem

    func body(content: Content) -> some View { content.padding(.horizontal, carouselItem == nil ? -distance : 0) }
}
