import SwiftUI

struct RenderedMarkdownGalleryView: View {
    @State private var viewModel = RenderedMarkdownGalleryViewModel()

    var body: some View {
        VStack(alignment: .leading, spacing: 14) {
            ScrollView(.horizontal, showsIndicators: false) {
                HStack(spacing: 8) {
                    ForEach(RenderedMarkdownGalleryMocks.samples) { sample in
                        OpenCodeChoiceBadge(label: .verbatim(sample.label), selected: sample.id == viewModel.selectedSample.id) {
                            viewModel.selectSample(sample.id)
                        }
                    }
                }
            }

            Self.render(viewModel.selectedSample)
        }
    }

    /// A sample where the app shows it: in a message, or straight on the app background.
    /// Captures reuse it.
    @ViewBuilder
    static func render(_ sample: RenderedMarkdownGalleryMocks.Sample) -> some View {
        switch sample.variant {
        case .assistantMessage:
            OpenCodeAssistantMessage(text: sample.rawMarkdown, renderedMarkdown: sample.document)
        case .outgoingMessage:
            OpenCodeOutgoingMessage(
                text: sample.rawMarkdown,
                renderedMarkdown: sample.document,
                metadataLabel: "Build · Claude Sonnet · just now"
            )
        case .standalone:
            OpenCodeRenderedMarkdown(document: sample.document, variant: sample.variant)
        }
    }
}

#Preview {
    RenderedMarkdownGalleryView()
        .padding()
        .openCodeTheme()
}
