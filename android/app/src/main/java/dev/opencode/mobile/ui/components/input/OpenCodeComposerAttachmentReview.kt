package dev.opencode.mobile.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.openCodeColor

/** What the composer shows over itself for its attachments: every one of them, or one picture. */
@Stable
internal class ComposerAttachmentReviewState(
    allShown: Boolean = false,
    viewedId: String? = null,
    confirmingRemoveAll: Boolean = false,
) {
    var allShown by mutableStateOf(allShown)
        private set
    var viewedId by mutableStateOf(viewedId)
        private set
    var confirmingRemoveAll by mutableStateOf(confirmingRemoveAll)

    fun showAll() {
        allShown = true
    }

    fun hideAll() {
        allShown = false
        confirmingRemoveAll = false
    }

    fun view(id: String?) {
        viewedId = id
    }

    fun close() {
        hideAll()
        viewedId = null
    }

    companion object {
        val Saver: Saver<ComposerAttachmentReviewState, Any> =
            listSaver(
                save = { listOf(it.allShown, it.viewedId, it.confirmingRemoveAll) },
                restore = { ComposerAttachmentReviewState(it[0] as Boolean, it[1] as String?, it[2] as Boolean) },
            )
    }
}

@Composable
internal fun rememberComposerAttachmentReview(): ComposerAttachmentReviewState =
    rememberSaveable(saver = ComposerAttachmentReviewState.Saver) { ComposerAttachmentReviewState() }

/** The picture to show once [removedId] is gone: the one that takes its place, else the last. */
internal fun composerAttachmentViewedAfterRemoving(
    ids: List<String>,
    removedId: String,
): String? {
    val index = ids.indexOf(removedId)
    val left = ids - removedId
    return left.getOrNull(index) ?: left.lastOrNull()
}

/**
 * The "Show all" sheet, the full-screen viewer and the "Remove all" confirmation. Stays composed
 * while there are no attachments, so the sheet can finish closing after the last one goes.
 */
@Composable
internal fun OpenCodeComposerAttachmentReview(
    state: ComposerAttachmentReviewState,
    attachments: List<OpenCodeAttachmentPresentation>,
    addEnabled: Boolean,
    onAdd: () -> Unit,
    onRemove: (String) -> Unit,
    onRemoveAll: () -> Unit,
) {
    LaunchedEffect(attachments.isEmpty()) {
        if (attachments.isEmpty()) state.close()
    }
    val removeAll = stringResource(R.string.component_composer_attachments_remove_all)
    OpenCodeBottomSheet(
        visible = state.allShown && attachments.isNotEmpty(),
        title = pluralStringResource(R.plurals.component_composer_attachments_count, attachments.size, attachments.size),
        onDismissRequest = state::hideAll,
        headerTrailingAction =
            OpenCodeBottomSheetHeaderTextAction(title = removeAll, onClick = { state.confirmingRemoveAll = true }),
        height = OpenCodeBottomSheetHeight.FitAllContent,
        pinnedBottom = {
            OpenCodeButton(
                variant = OpenCodeButtonVariant.FullWidthText(stringResource(R.string.component_composer_add_attachment)),
                contrast = OpenCodeButtonContrast.Low,
                enabled = addEnabled,
                onClick = {
                    state.hideAll()
                    onAdd()
                },
            )
        },
    ) {
        AttachmentGrid(
            attachments = attachments,
            onOpen = state::view,
            onRemove = onRemove,
            modifier = Modifier.openCodeBottomSheetContentInset().testTag("sessionComposerAllAttachments"),
        )
    }
    OpenCodeDialog(
        visible = state.confirmingRemoveAll,
        title = stringResource(R.string.component_composer_attachments_remove_all_title),
        primaryOption =
            OpenCodeDialogOption(
                title = removeAll,
                destructive = true,
                onClick = {
                    state.close()
                    onRemoveAll()
                },
            ),
        secondaryOption =
            OpenCodeDialogOption(
                title = stringResource(R.string.common_cancel),
                onClick = { state.confirmingRemoveAll = false },
            ),
        onDismissRequest = { state.confirmingRemoveAll = false },
    )
    AttachmentViewer(state = state, pictures = attachments.filter { it.opensInViewer }, onRemove = onRemove)
}

@Composable
private fun AttachmentGrid(
    attachments: List<OpenCodeAttachmentPresentation>,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val columns = ((maxWidth + GridSpacing) / (GridMinTile + GridSpacing)).toInt().coerceAtLeast(1)
        val tileWidth = (maxWidth - GridSpacing * (columns - 1)) / columns
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            attachments.chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(GridSpacing)) {
                    row.forEach { attachment ->
                        key(attachment.id) {
                            Column(Modifier.width(tileWidth), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                ComposerAttachmentTile(
                                    attachment = attachment,
                                    label = ComposerAttachmentTileLabel.Kind,
                                    onOpen = onOpen,
                                    onRemove = onRemove,
                                    modifier = Modifier.fillMaxWidth().aspectRatio(3f / 4f),
                                )
                                Text(
                                    text = attachment.filename,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = openCodeColor("text-base"),
                                    maxLines = 1,
                                    overflow = TextOverflow.MiddleEllipsis,
                                    // The tile above already says the name.
                                    modifier = Modifier.clearAndSetSemantics {},
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentViewer(
    state: ComposerAttachmentReviewState,
    pictures: List<OpenCodeAttachmentPresentation>,
    onRemove: (String) -> Unit,
) {
    val index = pictures.indexOfFirst { it.id == state.viewedId }
    if (index < 0) return
    val serverLoader = LocalOpenCodeAttachmentImageLoader.current
    val currentPictures by rememberUpdatedState(pictures)
    val loader =
        remember(serverLoader) {
            object : OpenCodeGalleryImageLoader {
                private fun picture(id: String) = currentPictures.firstOrNull { it.id == id }

                override fun preview(id: String): ByteArray? = picture(id)?.imageBytes

                override suspend fun load(id: String): ByteArray? = picture(id)?.let { loadAttachmentBytes(it, serverLoader) }
            }
        }
    CompositionLocalProvider(LocalOpenCodeGalleryImageLoader provides loader) {
        OpenCodeImageGalleryViewer(
            images = pictures.map { OpenCodeGalleryImage(id = it.id, name = it.filename) },
            index = index,
            onIndexChange = { page -> currentPictures.getOrNull(page)?.let { state.view(it.id) } },
            onDismiss = { state.view(null) },
            onRemove = { page ->
                currentPictures.getOrNull(page)?.let { removed ->
                    state.view(composerAttachmentViewedAfterRemoving(currentPictures.map { it.id }, removed.id))
                    onRemove(removed.id)
                }
            },
        )
    }
}

private val GridSpacing = 8.dp
private val GridMinTile = 76.dp
