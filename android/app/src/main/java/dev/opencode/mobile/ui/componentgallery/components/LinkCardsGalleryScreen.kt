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

internal const val LINK_CARDS_GALLERY_REPLY =
    "Found it: the event stream closes in the background, see the " +
        "[docs](https://example.com/docs/events). Same as https://github.com/example/app/issues/12, fixed in " +
        "[Reopen the stream](https://github.com/example/app/pull/34)."

internal const val LINK_CARDS_GALLERY_PROMPT =
    "Can you check https://github.com/example/app/issues/12 and https://github.com/example/app/pull/34?"

internal const val LINK_CARDS_GALLERY_MANY =
    "https://github.com/example/app/issues/12 https://github.com/example/app/issues/13 " +
        "https://github.com/example/app/issues/14 https://github.com/example/app/issues/15 " +
        "https://github.com/example/app/issues/16"

@Composable
fun LinkCardsGalleryScreen(modifier: Modifier = Modifier) {
    val reply = remember { OpenCodeMarkdownParser.parse(LINK_CARDS_GALLERY_REPLY) }
    val prompt = remember { OpenCodeMarkdownParser.parse(LINK_CARDS_GALLERY_PROMPT) }
    val many = remember { OpenCodeMarkdownParser.parse(LINK_CARDS_GALLERY_MANY) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(text = "In an assistant message", style = MaterialTheme.typography.titleMedium)
        OpenCodeAssistantMessage(text = LINK_CARDS_GALLERY_REPLY, renderedMarkdown = reply, links = reply.links)
        Text(text = "In an outgoing message", style = MaterialTheme.typography.titleMedium)
        OpenCodeOutgoingMessage(
            text = LINK_CARDS_GALLERY_PROMPT,
            metadataLabel = "",
            renderedMarkdown = prompt,
            links = prompt.links,
        )
        Text(text = "More than three links", style = MaterialTheme.typography.titleMedium)
        Text(
            text = "The first three show; the more row reveals the rest.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        OpenCodeLinkCards(links = many.links)
    }
}
