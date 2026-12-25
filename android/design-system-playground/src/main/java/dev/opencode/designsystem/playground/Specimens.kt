package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.theme.DSTheme

/** Specimens side by side, wrapping when the page is narrow. Use one [Section] per variant or state. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecimenRow(specimens: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.md),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { specimens() }
}

/** One specimen with the variant or state name under it. */
@Composable
fun Specimen(
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        content()
        DSText(name, role = DSTextRole.caption, tone = DSTextTone.subtle)
    }
}
