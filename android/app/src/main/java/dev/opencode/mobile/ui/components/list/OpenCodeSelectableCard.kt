package dev.opencode.mobile.ui.components

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import dev.opencode.designsystem.components.data.DSSelectableCard
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeMediumShape
import dev.opencode.mobile.theme.OpenCodeTheme

/** Raised card with a title, blurb, selected check, and a preview slot. The Design System library draws it. */
@Composable
fun OpenCodeSelectableCard(
    title: String,
    blurb: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    require(title.isNotBlank()) { "Selectable Card requires a non-blank title" }
    OpenCodeLibraryPress(lineOver = true) {
        DSSelectableCard(
            title = title,
            selected = selected,
            onClick = onClick,
            // Cut out as well as filled, which the round corners show.
            modifier = modifier.clip(OpenCodeMediumShape).openCodeLibraryControl(),
            body = blurb,
            role = Role.Button,
            markLabel = stringResource(R.string.common_selected),
            preview = preview,
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeSelectableCardPreview() {
    OpenCodeTheme {
        OpenCodeSelectableCard(
            title = "Porcelain",
            blurb = "Warm paper and ink.",
            selected = true,
            onClick = {},
        ) {
            Text("Preview", style = MaterialTheme.typography.bodySmall)
        }
    }
}
