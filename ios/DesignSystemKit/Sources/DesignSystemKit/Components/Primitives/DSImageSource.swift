import SwiftUI

/// Where an Image or Avatar gets its picture. `loading` and `failed` are for apps that load by themselves.
public enum DSImageSource: Sendable {
    case image(Image)
    case url(URL)
    case loading
    case failed
}

enum DSImagePhase {
    case loading, failed
    case loaded(Image)
}

/// Loads a source and draws each step.
struct DSImageLoader<Content: View>: View {
    let source: DSImageSource
    @ViewBuilder let content: (DSImagePhase) -> Content

    var body: some View {
        switch source {
        case let .image(image): content(.loaded(image))
        case .loading: content(.loading)
        case .failed: content(.failed)
        case let .url(url):
            AsyncImage(url: url) { phase in
                switch phase {
                case let .success(image): content(.loaded(image))
                case .failure: content(.failed)
                default: content(.loading)
                }
            }
        }
    }
}
