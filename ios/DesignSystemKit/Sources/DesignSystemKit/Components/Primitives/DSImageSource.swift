import ImageIO
import SwiftUI

/// Where an Image or Avatar gets its picture. `loading` and `failed` are for apps that load by themselves.
public enum DSImageSource: Sendable {
    case image(Image)
    case url(URL)
    /// One of the spec's invented pictures.
    case sample(DSSamplePicture)
    case loading
    case failed

    /// A picture by its name: `sample:1` to `sample:6`, or an address. Anything else is `failed`.
    public init(_ name: String) {
        if let picture = DSSamplePicture(rawValue: name) {
            self = .sample(picture)
        } else if let url = URL(string: name), url.scheme != nil, !name.hasPrefix("sample:") {
            self = .url(url)
        } else {
            self = .failed
        }
    }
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
        case let .sample(picture): content(.loaded(picture.image))
        case .loading: content(.loading)
        case .failed: content(.failed)
        case let .url(url):
            DSRemoteImage(url: url, content: content)
        }
    }
}

/// A small picture that is a part of a control: it covers the place it is given, without the frame of an Image.
struct DSBarePicture: View {
    let source: DSImageSource
    @Environment(\.dsTheme) private var theme

    var body: some View {
        DSImageLoader(source: source) { phase in
            Color.clear.overlay {
                switch phase {
                case let .loaded(image): image.resizable().scaledToFill()
                case .loading: DSPulse { DSIcon(.image, tone: .muted) }
                case .failed: DSIcon(.warning, tone: .danger)
                }
            }
        }
        .background(theme.colors.surfaceSunken)
        .allowsHitTesting(false)
        .accessibilityHidden(true)
    }
}

/// Loads by itself and not with `AsyncImage`, which can stay in its loading phase after a failure.
private struct DSRemoteImage<Content: View>: View {
    let url: URL
    @ViewBuilder let content: (DSImagePhase) -> Content
    @State private var phase = DSImagePhase.loading

    var body: some View {
        content(phase).task(id: url) {
            phase = .loading
            let image = await DSImageFetch.image(at: url)
            guard !Task.isCancelled else { return } // Gone, or on to another address.
            phase = image.map(DSImagePhase.loaded) ?? .failed
        }
    }
}

enum DSImageFetch {
    /// Longest side in pixels. A larger picture is scaled down, to bound its memory.
    private static let largestSide = 2048

    /// Nil when the address does not answer or holds no picture; the caller shows that as failed.
    @concurrent static func image(at url: URL) async -> Image? {
        guard let (data, response) = try? await URLSession.shared.data(from: url) else { return nil }
        if let status = (response as? HTTPURLResponse)?.statusCode, !(200 ..< 300).contains(status) { return nil }
        let options = [
            kCGImageSourceCreateThumbnailFromImageAlways: true,
            kCGImageSourceCreateThumbnailWithTransform: true,
            kCGImageSourceThumbnailMaxPixelSize: largestSide,
        ] as CFDictionary
        guard let source = CGImageSourceCreateWithData(data as CFData, nil),
              let picture = CGImageSourceCreateThumbnailAtIndex(source, 0, options)
        else { return nil }
        return Image(decorative: picture, scale: 1)
    }
}
