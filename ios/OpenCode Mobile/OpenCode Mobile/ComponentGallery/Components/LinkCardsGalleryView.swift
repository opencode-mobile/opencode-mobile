import SwiftUI

struct LinkCardsGalleryView: View {
    private static let reply =
        "Found it: the [event stream](https://example.com/docs/events) closes in the background. "
            + "Same as https://github.com/example/app/issues/12. Schema: http://localhost:4096/doc"
    private static let prompt = "Can you check https://example.com/guide and https://example.org/changelog?"
    private static let many =
        "https://example.com/a https://example.com/b https://example.com/c https://example.com/d https://example.com/e"

    @State private var replyDocument = OpenCodeRenderedMarkdownParser.parse(reply, variant: .assistantMessage)
    @State private var promptDocument = OpenCodeRenderedMarkdownParser.parse(prompt, variant: .outgoingMessage)
    @State private var manyDocument = OpenCodeRenderedMarkdownParser.parse(many)

    var body: some View {
        VStack(alignment: .leading, spacing: 16) {
            heading("In an assistant message")
            OpenCodeAssistantMessage(text: Self.reply, renderedMarkdown: replyDocument, links: replyDocument.links)
            heading("In an outgoing message")
            OpenCodeOutgoingMessage(
                text: Self.prompt,
                renderedMarkdown: promptDocument,
                metadataLabel: "",
                links: promptDocument.links
            )
            heading("More than three links")
            Text("The first three show; the more row reveals the rest.")
                .font(OpenCodeTypography.bodySecondary)
                .foregroundStyle(OpenCodeColors.textBase)
            OpenCodeLinkCards(links: manyDocument.links)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
    }

    private func heading(_ title: String) -> some View {
        Text(title)
            .font(OpenCodeTypography.heading)
            .foregroundStyle(OpenCodeColors.textStrong)
    }
}

#Preview {
    ScrollView {
        LinkCardsGalleryView()
            .padding()
    }
    .openCodeTheme()
}
