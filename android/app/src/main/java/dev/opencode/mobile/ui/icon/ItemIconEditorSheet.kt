package dev.opencode.mobile.ui.icon

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.opencode.mobile.R
import dev.opencode.mobile.ui.components.OpenCodeBottomSheet
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeaderTextAction
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetHeight
import dev.opencode.mobile.ui.components.OpenCodeBottomSheetKeyboard
import dev.opencode.mobile.ui.components.OpenCodeIconEditorOptions
import dev.opencode.mobile.ui.components.OpenCodeIconEditorPreview
import dev.opencode.mobile.ui.components.openCodeBottomSheetContentInset

/**
 * The server or project icon editor sheet, shown while [viewModel] has a target open. Done saves
 * the draft; any dismissal discards it.
 */
@Composable
fun ItemIconEditorSheet(viewModel: ItemIconEditorViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val current = state
    OpenCodeBottomSheet(
        visible = current != null,
        title =
            when (current?.target) {
                is ItemIconTarget.Project -> stringResource(R.string.item_icon_title_project)
                else -> stringResource(R.string.item_icon_title_server)
            },
        onDismissRequest = viewModel::dismiss,
        headerTrailingAction =
            OpenCodeBottomSheetHeaderTextAction(
                title = stringResource(R.string.common_done),
                onClick = viewModel::done,
                testTag = ItemIconEditorTags.DONE,
            ),
        // Letter wraps its few rows; Emoji grows to show the grid without scrolling.
        height = OpenCodeBottomSheetHeight.FitAllContent,
        keyboard = OpenCodeBottomSheetKeyboard.Expand,
        pinnedTop = {
            // Stays under the header so the icon is in view while its color or emoji is picked.
            if (current != null) {
                OpenCodeIconEditorPreview(
                    state = current.editor,
                    onEmojiChange = viewModel::setEmoji,
                    modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 16.dp),
                )
            }
        },
    ) {
        if (current != null) {
            OpenCodeIconEditorOptions(
                state = current.editor,
                onEmojiChange = viewModel::setEmoji,
                onColorChange = viewModel::setColor,
                onReset = viewModel::reset,
                modifier = Modifier.openCodeBottomSheetContentInset().padding(bottom = 16.dp),
            )
        }
    }
}

object ItemIconEditorTags {
    const val DONE = "item_icon_editor_done"
}
