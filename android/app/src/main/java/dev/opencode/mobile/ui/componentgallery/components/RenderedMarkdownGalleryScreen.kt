package dev.opencode.mobile.ui.componentgallery.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import dev.opencode.mobile.ui.components.OpenCodeAssistantMessage
import dev.opencode.mobile.ui.components.OpenCodeChoiceBadge
import dev.opencode.mobile.ui.components.OpenCodeOutgoingMessage
import dev.opencode.mobile.ui.components.OpenCodeRenderedMarkdown
import dev.opencode.mobile.ui.components.OpenCodeRenderedMarkdownVariant

@Composable
fun RenderedMarkdownGalleryScreen(
    modifier: Modifier = Modifier,
    viewModel: RenderedMarkdownGalleryViewModel = viewModel(),
) {
    val samples = RenderedMarkdownGalleryMocks.samples
    val selected = viewModel.selectedSample

    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(samples, key = { it.id }) { sample ->
                OpenCodeChoiceBadge(
                    label = sample.label,
                    selected = sample.id == selected.id,
                    onClick = { viewModel.selectSample(sample.id) },
                )
            }
        }

        RenderedMarkdownSample(selected)
    }
}

/** A sample where the app shows it: in a message, or straight on the app background. */
@Composable
internal fun RenderedMarkdownSample(sample: RenderedMarkdownGalleryMock) {
    when (sample.variant) {
        OpenCodeRenderedMarkdownVariant.AssistantMessage ->
            OpenCodeAssistantMessage(text = sample.rawMarkdown, renderedMarkdown = sample.document, modifier = Modifier.fillMaxWidth())
        OpenCodeRenderedMarkdownVariant.OutgoingMessage ->
            OpenCodeOutgoingMessage(
                text = sample.rawMarkdown,
                renderedMarkdown = sample.document,
                metadataLabel = "Build · Claude Sonnet · just now",
                modifier = Modifier.fillMaxWidth(),
            )
        OpenCodeRenderedMarkdownVariant.Standalone ->
            OpenCodeRenderedMarkdown(document = sample.document, variant = sample.variant, modifier = Modifier.fillMaxWidth())
    }
}
