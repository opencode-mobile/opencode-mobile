package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.markdown.OpenCodeMarkdownParser
import dev.opencode.mobile.ui.components.OpenCodeAssistantMessage
import dev.opencode.mobile.ui.components.OpenCodeLinkCards
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessage

private const val GALLERY_REPLY =
    "Found it: the [event stream](https://example.com/docs/events) closes in the background. " +
        "Same as https://github.com/example/app/issues/12. Schema: http://localhost:4096/doc"

private const val GALLERY_PROMPT = "Can you check https://example.com/guide and https://example.org/changelog?"

private const val GALLERY_MANY =
    "https://example.com/a https://example.com/b https://example.com/c https://example.com/d https://example.com/e"

@Composable
fun LinkCardsGalleryScreen(modifier: Modifier = Modifier) {
    val reply = remember { OpenCodeMarkdownParser.parse(GALLERY_REPLY) }
    val prompt = remember { OpenCodeMarkdownParser.parse(GALLERY_PROMPT) }
    val many = remember { OpenCodeMarkdownParser.parse(GALLERY_MANY) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(text = "In an assistant message", style = MaterialTheme.typography.titleMedium)
        OpenCodeAssistantMessage(text = GALLERY_REPLY, renderedMarkdown = reply, links = reply.links)
        Text(text = "In an outgoing message", style = MaterialTheme.typography.titleMedium)
        OpenCodeOutgoingMessage(text = GALLERY_PROMPT, metadataLabel = "", renderedMarkdown = prompt, links = prompt.links)
        Text(text = "More than three links", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "The first three show; the more row reveals the rest.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OpenCodeLinkCards(links = many.links)
    }
}
