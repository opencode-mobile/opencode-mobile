package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.dsNaturalWidth
import dev.opencode.designsystem.theme.DSTheme

enum class DSKeyValueRowLayout { inline, stacked }

/** A label and its value, read as one. Long values wrap. */
@Composable
fun DSKeyValueRow(
    key: String,
    value: String,
    modifier: Modifier = Modifier,
    layout: DSKeyValueRowLayout = DSKeyValueRowLayout.inline,
) {
    val style = DSTheme.component("keyValueRow")
    val keyColor = if (style.option("keyColor") == "text") DSTheme.colors.text else DSTheme.colors.textMuted
    val padding =
        if (LocalDSInListGroup.current) {
            Modifier.padding(horizontal = rowInset().content, vertical = DSTheme.component("listItem").space("padY"))
        } else {
            Modifier
        }
    val merged = modifier.semantics(mergeDescendants = true) {}
    when (layout) {
        DSKeyValueRowLayout.inline -> {
            val half = remember { HalfWidth() }
            Row(
                modifier =
                    merged
                        .dsNaturalWidth()
                        .fillMaxWidth()
                        .then(padding)
                        .then(half.whole),
                horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
            ) {
                DSLabel(key, style.text("keyText"), Modifier.alignByBaseline().then(half), keyColor)
                DSLabel(value, style.text("valueText"), Modifier.weight(1f).alignByBaseline(), align = TextAlign.End)
            }
        }
        DSKeyValueRowLayout.stacked ->
            Column(
                modifier = merged.fillMaxWidth().then(padding),
                verticalArrangement = Arrangement.spacedBy(DSTheme.space.xxs),
            ) {
                DSLabel(key, style.text("keyText"), color = keyColor)
                DSLabel(value, style.text("valueText"))
            }
    }
}
