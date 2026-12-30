package dev.opencode.designsystem.playground

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import dev.opencode.designsystem.components.data.DSMarkdownDocument
import dev.opencode.designsystem.components.data.DSMarkdownSamples
import dev.opencode.designsystem.components.data.DSRenderedMarkdown
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextTone

/** One of the spec's sample texts. Without it the place says why it is empty, and everything round it is still there. */
@Composable
internal fun SampleMarkdown(
    name: String,
    onLink: (String) -> Unit,
) {
    val context = LocalContext.current
    val sample = remember(context, name) { sampleDocument(name) { DSMarkdownSamples.load(context) } }
    sample.fold(
        onSuccess = { DSRenderedMarkdown(it, "Image", "Copy", "Copied", "Table", onLink = onLink) },
        onFailure = { DSText("Cannot be drawn: ${it.message}", tone = DSTextTone.danger) },
    )
}

/** The document called [name], or what is wrong with the samples. */
internal fun sampleDocument(
    name: String,
    load: () -> Map<String, DSMarkdownDocument>,
): Result<DSMarkdownDocument> = runCatching { load()[name] ?: error("no sample \"$name\"") }
