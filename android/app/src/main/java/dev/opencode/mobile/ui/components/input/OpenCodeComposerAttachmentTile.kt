package dev.opencode.mobile.ui.components

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.OpenCodeMediumShape
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.text.currentLocale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.text.NumberFormat

/** What a tile that is not a picture says inside itself. */
internal enum class ComposerAttachmentTileLabel {
    /** The kind over the file name, for the composer's own row. */
    Name,

    /** An icon and the kind, where the name stands under the tile. */
    Kind,
}

/**
 * One pending attachment as a tile: a cropped picture, or a file's name and kind, with a remove
 * control in the corner. A picture opens with [onOpen]; other files have nothing to show.
 */
@Composable
internal fun ComposerAttachmentTile(
    attachment: OpenCodeAttachmentPresentation,
    label: ComposerAttachmentTileLabel,
    onOpen: (String) -> Unit,
    onRemove: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val upload = attachment.uploadState as? OpenCodeAttachmentUploadState.InProgress
    val detail =
        when {
            upload == null -> attachment.variant.kindLabel()
            upload.percent == null -> stringResource(R.string.component_attachment_uploading)
            else -> stringResource(R.string.component_attachment_uploading_percent, upload.percent)
        }
    val description = stringResource(R.string.component_attachment_accessibility_label, attachment.filename, detail)
    Box(modifier) {
        AttachmentTileFrame(
            description = description,
            onClickLabel = stringResource(R.string.component_image_view_full_screen),
            onClick = if (attachment.opensInViewer) ({ onOpen(attachment.id) }) else null,
        ) {
            if (attachment.variant == OpenCodeAttachmentVariant.Image) {
                AttachmentThumbnail(attachment)
            } else {
                AttachmentFileLabel(attachment, label)
            }
            if (upload != null) UploadCover(upload)
        }
        RemoveControl(
            description =
                stringResource(
                    if (upload == null) R.string.component_attachment_remove else R.string.component_attachment_cancel_upload,
                    attachment.filename,
                ),
            onClick = { onRemove(attachment.id) },
            modifier = Modifier.align(Alignment.TopEnd),
        )
    }
}

/** The last tile of a full row: the next attachment dimmed under "+N, Show all". */
@Composable
internal fun ComposerAttachmentOverflowTile(
    next: OpenCodeAttachmentPresentation,
    hiddenCount: Int,
    description: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    AttachmentTileFrame(description = description, onClickLabel = null, onClick = onClick, modifier = modifier) {
        if (next.variant == OpenCodeAttachmentVariant.Image) AttachmentThumbnail(next)
        Column(
            modifier = Modifier.fillMaxSize().background(TileScrim).padding(horizontal = 2.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "+${NumberFormat.getIntegerInstance(currentLocale()).format(hiddenCount)}",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = Color.White,
                maxLines = 1,
            )
            Text(
                text = stringResource(R.string.component_composer_attachments_show_all),
                style = MaterialTheme.typography.labelSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** Only pictures have something to show full screen. */
internal val OpenCodeAttachmentPresentation.opensInViewer: Boolean
    get() = variant == OpenCodeAttachmentVariant.Image && (imageBytes != null || imageSource != null)

@Composable
private fun AttachmentTileFrame(
    description: String,
    onClickLabel: String?,
    onClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier =
            modifier
                .fillMaxSize()
                .clip(OpenCodeMediumShape)
                .background(openCodeColor("background-base"))
                .then(
                    if (onClick != null) {
                        Modifier
                            .openCodeFocusRing(OpenCodeMediumShape)
                            .clickable(onClickLabel = onClickLabel, role = Role.Button, onClick = onClick)
                    } else {
                        Modifier
                    },
                ).semantics(mergeDescendants = true) { contentDescription = description },
    ) {
        // The tile keeps its size, so its text stops growing before it no longer fits. The sheet
        // shows every name at the full text size.
        val density = LocalDensity.current
        CompositionLocalProvider(
            LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(TILE_MAX_FONT_SCALE)),
        ) {
            content()
        }
        // Over the picture, so a white or black screenshot keeps an edge on the composer.
        Box(Modifier.matchParentSize().border(1.dp, openCodeColor("border-weak-base"), OpenCodeMediumShape))
    }
}

@Composable
private fun BoxScope.AttachmentThumbnail(attachment: OpenCodeAttachmentPresentation) {
    val bitmap = rememberAttachmentThumbnail(attachment)
    if (bitmap != null) {
        Image(
            bitmap = bitmap.asImageBitmap(),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            alignment = Alignment.TopCenter,
            modifier = Modifier.matchParentSize(),
        )
    } else {
        Icon(
            OpenCodeIcons.Description,
            contentDescription = null,
            tint = openCodeColor("icon-base"),
            modifier = Modifier.align(Alignment.Center).size(20.dp),
        )
    }
}

@Composable
private fun BoxScope.AttachmentFileLabel(
    attachment: OpenCodeAttachmentPresentation,
    label: ComposerAttachmentTileLabel,
) {
    val kind: @Composable () -> Unit = {
        Text(
            text = attachment.variant.kindLabel(),
            style = MaterialTheme.typography.labelSmall,
            color = openCodeColor("text-base"),
            maxLines = 1,
        )
    }
    when (label) {
        ComposerAttachmentTileLabel.Name ->
            Column(
                modifier = Modifier.matchParentSize().padding(horizontal = 10.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                kind()
                Text(
                    text = attachment.filename,
                    style = MaterialTheme.typography.bodySmall,
                    color = openCodeColor("text-strong"),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        ComposerAttachmentTileLabel.Kind ->
            Column(
                modifier = Modifier.align(Alignment.Center),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Icon(
                    OpenCodeIcons.Description,
                    contentDescription = null,
                    tint = openCodeColor("icon-base"),
                    modifier = Modifier.size(20.dp),
                )
                kind()
            }
    }
}

/** An upload in flight: the tile dims under its percentage, with a hairline along the bottom. */
@Composable
private fun BoxScope.UploadCover(upload: OpenCodeAttachmentUploadState.InProgress) {
    val fraction = ((upload.percent ?: 0) / 100f).coerceIn(0f, 1f)
    Box(Modifier.matchParentSize().background(TileScrim), contentAlignment = Alignment.Center) {
        Text(
            text = NumberFormat.getPercentInstance(currentLocale()).format(fraction),
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            maxLines = 1,
        )
    }
    Box(
        Modifier
            .align(Alignment.BottomStart)
            .fillMaxWidth(fraction)
            .height(3.dp)
            .background(openCodeColor("text-interactive-base")),
    )
}

@Composable
private fun RemoveControl(
    description: String,
    onClick: () -> Unit,
    modifier: Modifier,
) {
    Box(
        modifier =
            modifier
                .size(RemoveTargetSize)
                .openCodeFocusRing(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = description }
                .padding(4.dp),
        contentAlignment = Alignment.TopEnd,
    ) {
        Box(
            modifier =
                Modifier
                    .size(20.dp)
                    .background(TileScrim, CircleShape)
                    .border(1.dp, Color.White.copy(alpha = 0.25f), CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(OpenCodeIcons.Close, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
        }
    }
}

/** The small preview, decoded off the main thread once per attachment. */
@Composable
private fun rememberAttachmentThumbnail(attachment: OpenCodeAttachmentPresentation): Bitmap? {
    val cached = remember(attachment.id) { OpenCodeImageBitmapCache.get(attachment.id, THUMBNAIL_DECODE_MAX_DIMENSION) }
    val bitmap by produceState(cached, attachment.id, attachment.imageBytes) {
        val bytes = attachment.imageBytes
        if (value != null || bytes == null) return@produceState
        value =
            withContext(Dispatchers.Default) { decodeScaledBitmap(bytes, THUMBNAIL_DECODE_MAX_DIMENSION) }
                ?.also { OpenCodeImageBitmapCache.put(attachment.id, THUMBNAIL_DECODE_MAX_DIMENSION, it) }
    }
    return bitmap
}

private const val TILE_MAX_FONT_SCALE = 1.2f
private val RemoveTargetSize = 36.dp

// Sits on pictures, not on theme surfaces, so it stays dark in both themes.
private val TileScrim = Color.Black.copy(alpha = 0.66f)
