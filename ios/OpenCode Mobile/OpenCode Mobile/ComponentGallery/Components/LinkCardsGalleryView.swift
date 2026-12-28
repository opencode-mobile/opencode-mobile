import SwiftUI

struct LinkCardsGalleryView: View {
    static let reply =
        "Found it: the event stream closes in the background, see the "
            + "[docs](https://example.com/docs/events). Same as https://github.com/example/app/issues/12, fixed in "
            + "[Reopen the stream](https://github.com/example/app/pull/34)."
    static let prompt =
        "Can you check https://github.com/example/app/issues/12 and https://github.com/example/app/pull/34?"
    static let many =
        "https://github.com/example/app/issues/12 https://github.com/example/app/issues/13 "
            + "https://github.com/example/app/issues/14 https://github.com/example/app/issues/15 "
            + "https://github.com/example/app/issues/16"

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
