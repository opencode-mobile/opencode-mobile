package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchColors
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemCaptionMark
import dev.opencode.designsystem.components.lists.DSListItemHook
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemRole
import dev.opencode.designsystem.components.lists.DSListItemRun
import dev.opencode.designsystem.components.lists.DSListItemRunTone
import dev.opencode.designsystem.components.lists.DSListItemStatus
import dev.opencode.designsystem.components.lists.DSListItemStatusTone
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.draw.DSPressHook
import dev.opencode.designsystem.draw.LocalDSPressHook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.theme.openCodeTextScaled
import dev.opencode.mobile.ui.icons.OpenCodeIcons
import dev.opencode.mobile.ui.icons.requiredGlyph

private val ListItemLetterBadgeSize = 32.dp
private const val LIST_ITEM_SWITCH_DISABLED_ALPHA = 0.38f
private val ListItemLetterStatusDotSize = 10.dp
private val BadgeEditTouchTarget = 48.dp
private val ListItemIconCircleGlyphSize = 16.dp
private val RowLook = DSListItemLook.own("opencode.row")
private val CardLook = DSListItemLook.own("opencode.card")
private val CompactLook = DSListItemLook.own("opencode.compact")

enum class OpenCodeListItemStyle {
    Plain,
    Card,
}

enum class OpenCodeListItemVariant {
    /** Title, subtitle and detail lines, with caption and status stacked at the end. */
    Standard,

    /**
     * Two lines of fixed height: the title and caption, then a path and a coloured status label.
     * Pairs with [StartDecorator.Tile].
     */
    Compact,
}

/** How a Standard row's title and subtitle use the width they have. */
enum class OpenCodeListItemTextFlow {
    /**
     * One line each, ending in an ellipsis. [OpenCodeListItemStyle.Card] rows name a setting or
     * destination, so their title and plain subtitle wrap instead, keeping longer translations whole.
     */
    SingleLine,

    /**
     * Every word shows, for rows whose text is the choice being made. The start decorator stays
     * beside the first line. Put these rows in a container that scrolls.
     */
    Wrapped,
}

enum class OpenCodeListItemSubtitleTone {
    Secondary,

    /** Quieter than [Secondary], for the detail line under the subtitle. */
    Tertiary,
    Addition,
    Deletion,

    /** Something that no longer exists (a removed worktree): weaker and struck through. */
    Removed,
}

data class OpenCodeListItemSubtitleSegment(
    val text: String,
    val tone: OpenCodeListItemSubtitleTone,
    /** Small mark drawn before [text] in the segment's color (e.g. a branch). */
    val icon: ImageVector? = null,
)

enum class OpenCodeListItemStatusTone {
    Interactive,
    Success,
    Warning,
    Error,
    Info,
    Stale,
}

data class OpenCodeListItemStatus(
    val text: String,
    val tone: OpenCodeListItemStatusTone,
)

/**
 * A small muted glyph just before a row's caption (its time), such as the mark of a session
 * removed from Recents. Decorative to the eye: [description] is read with the row by
 * accessibility services, and the glyph takes no focus of its own. The caption and the mark
 * are never cut; the title gives way.
 */
data class OpenCodeListItemCaptionMark(
    val icon: ImageVector,
    val description: String,
)

/** Built-in trailing control. Custom trailing composables stay available for anything else. */
sealed class OpenCodeListItemAccessory {
    /** Navigation chevron. The row click owns the tap. */
    data object Disclosure : OpenCodeListItemAccessory()

    /**
     * Switch. A row without its own click is the switch: a tap anywhere on it toggles. With an
     * `onClick` or `onLongPress` the row keeps those and only the switch toggles.
     */
    data class Toggle(
        val checked: Boolean,
        val onCheckedChange: (Boolean) -> Unit,
    ) : OpenCodeListItemAccessory()
}

/** A row of a list. The Design System library draws it; the start decorators and the switch are the app's own. */
@Composable
fun OpenCodeListItem(
    title: String,
    subtitle: String? = null,
    subtitleSegments: List<OpenCodeListItemSubtitleSegment>? = null,
    /**
     * The plain [subtitle] is a path, URL, address or command, which reads left to right in every
     * language (`~/Projects/app` stays whole in a right-to-left layout). Pass the plain string.
     */
    subtitleReadsLeftToRight: Boolean = false,
    /** Where a one-line Standard [subtitle] is cut. MiddleEllipsis keeps both ends of a server address. */
    subtitleOverflow: TextOverflow = TextOverflow.Ellipsis,
    /** Optional third line under the subtitle, such as a branch. Truncates on its own. */
    detailSegments: List<OpenCodeListItemSubtitleSegment>? = null,
    status: OpenCodeListItemStatus? = null,
    caption: String? = null,
    /** Small tag after the title, such as "git". The title truncates; the tag never does. */
    titleTag: String? = null,
    /** Small muted glyph just before [caption], such as a session removed from Recents. */
    captionMark: OpenCodeListItemCaptionMark? = null,
    /** Accent "New" tag after the title (and [titleTag]), for a feature this install has not opened yet. */
    isNew: Boolean = false,
    selected: Boolean = false,
    enabled: Boolean = true,
    style: OpenCodeListItemStyle = OpenCodeListItemStyle.Plain,
    startDecorator: StartDecorator = StartDecorator.None,
    accessory: OpenCodeListItemAccessory? = null,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
    /** [OpenCodeListItemVariant.Compact] draws two fixed lines: title and caption, then [path] and status. */
    variant: OpenCodeListItemVariant = OpenCodeListItemVariant.Standard,
    /** Compact line 2: `project / worktree`. Falls back to [subtitle]. */
    path: OpenCodeListItemPath? = null,
    /** Compact title in a heavier weight, for finished work not opened yet. */
    titleEmphasized: Boolean = false,
    /** Part of [title] to mark, such as the text a search matched; out-of-range parts are ignored. */
    titleHighlight: IntRange? = null,
    /** Standard rows only; Compact keeps its two fixed lines. */
    textFlow: OpenCodeListItemTextFlow = OpenCodeListItemTextFlow.SingleLine,
    /**
     * Content below the row, inside the card and under a divider. A selected Plain row has no
     * divider: one highlight covers the row and its footer. It owns its own taps; the row click
     * does not cover it.
     */
    footer: (@Composable () -> Unit)? = null,
    /**
     * The row is one option of a single-choice list: accessibility reads it as a radio button,
     * selected when true. Null for ordinary rows. Visual only via the caller's trailing indicator.
     */
    choiceSelected: Boolean? = null,
    /** Standard rows: colours the title of an action that sits next to choices, such as Add project…. */
    titleTone: OpenCodeListItemStatusTone? = null,
) {
    require(subtitle == null || subtitleSegments == null) {
        "List Item accepts either a plain subtitle or semantic segments"
    }
    val isCompact = variant == OpenCodeListItemVariant.Compact
    if (selected && footer != null && !isCompact && style == OpenCodeListItemStyle.Plain) {
        // The library fills the row alone and draws a line above the footer.
        Column(modifier.listItemSelectionBackground(openCodeColor("surface-raised-base"))) {
            OpenCodeListItem(
                title = title,
                subtitle = subtitle,
                subtitleSegments = subtitleSegments,
                subtitleReadsLeftToRight = subtitleReadsLeftToRight,
                subtitleOverflow = subtitleOverflow,
                detailSegments = detailSegments,
                status = status,
                caption = caption,
                titleTag = titleTag,
                captionMark = captionMark,
                isNew = isNew,
                enabled = enabled,
                startDecorator = startDecorator,
                accessory = accessory,
                onClick = onClick,
                onLongPress = onLongPress,
                trailing = trailing,
                titleHighlight = titleHighlight,
                textFlow = textFlow,
                choiceSelected = choiceSelected,
                titleTone = titleTone,
            )
            footer()
        }
        return
    }
    val wraps = !isCompact && textFlow == OpenCodeListItemTextFlow.Wrapped
    val mostLines = if (!isCompact && (style == OpenCodeListItemStyle.Card || wraps)) Int.MAX_VALUE else 1
    val toggle = accessory as? OpenCodeListItemAccessory.Toggle
    // A switch row with no click of its own toggles as a whole, so the switch needs no touch
    // target of its own and the row stays as short as its text.
    val rowToggle = toggle?.takeIf { onClick == null && onLongPress == null }
    val icon = startDecorator as? StartDecorator.Icon
    val hook =
        remember(icon?.contentDescription, subtitleReadsLeftToRight) {
            DSListItemHook(leadingLabel = icon?.contentDescription, subtitleLeftToRight = subtitleReadsLeftToRight)
        }
    val outside = LocalDSPressHook.current
    val end = listItemEnd(accessory, hasTrailing = trailing != null, isCompact = isCompact)
    // The library fades a disabled row as a whole, so nothing in it has a weaker colour of its own but the switch, which it leaves alone.
    val ink = MaterialTheme.colorScheme.onSurface
    CompositionLocalProvider(LocalDSPressHook provides OpenCodeLibraryPressHook, LocalContentColor provides ink) {
        DSListItem(
            title = title,
            // The chosen row may have no click to merge its text for it.
            modifier = if (choiceSelected != null && onClick == null) modifier.semantics(mergeDescendants = true) {} else modifier,
            subtitle = subtitle.takeUnless { isCompact && (path != null || it.isNullOrEmpty()) },
            lines = DSListItemLines.two,
            leading =
                when {
                    startDecorator is StartDecorator.None -> DSListItemLeading.none
                    icon != null -> DSListItemLeading.icon
                    else -> DSListItemLeading.avatar
                },
            trailing = end,
            leadingIcon = icon?.imageVector?.requiredGlyph,
            leadingContent =
                if (icon != null || startDecorator is StartDecorator.None) {
                    null
                } else {
                    { ListItemStartDecoration(decorator = startDecorator, enabled = enabled) }
                },
            trailingContent = {
                if (trailing != null) ListItemSlot(outside, trailing)
                if (end == DSListItemTrailing.control && toggle != null) {
                    ListItemSwitch(toggle, isRow = rowToggle != null, enabled = enabled)
                }
            },
            selected = selected,
            checked = rowToggle?.checked ?: choiceSelected,
            enabled = enabled,
            onClick = if (rowToggle == null) onClick else ({ rowToggle.onCheckedChange(!rowToggle.checked) }),
            look = listItemLook(style, isCompact),
            tone = titleTone?.titleTone ?: DSListItemTone.default,
            emphasized = isCompact && titleEmphasized,
            wrap = wraps,
            highlight = titleHighlight?.let { listItemTitleHighlightRange(title, it) },
            titleContent =
                if (isCompact || (titleTag.isNullOrBlank() && !isNew)) null else ({ ListItemTags(titleTag, isNew) }),
            subtitleRuns = if (isCompact) null else subtitleSegments?.let { listItemRuns(it) },
            subtitleContent =
                when {
                    isCompact -> compactSecondLine(path, subtitle)
                    subtitleOverflow == TextOverflow.Ellipsis || subtitle.isNullOrEmpty() || mostLines > 1 -> null
                    else -> ({ CutSubtitle(subtitle, subtitleReadsLeftToRight, subtitleOverflow) })
                },
            detailRuns = if (isCompact) null else detailSegments?.let { listItemRuns(it) },
            caption = caption,
            captionMark = captionMark?.let { DSListItemCaptionMark(it.icon.requiredGlyph, it.description) },
            status = status?.let { DSListItemStatus(it.text, it.tone.libraryTone) },
            titleMaxLines = mostLines,
            subtitleMaxLines = mostLines,
            longPress = onLongPress,
            longPressLabel = if (onLongPress == null) null else stringResource(R.string.component_list_item_show_actions),
            footer = footer?.let { { Box { CompositionLocalProvider(LocalDSPressHook provides outside, content = it) } } },
            role = if (choiceSelected == null) null else DSListItemRole.radio,
            hook = hook,
        )
    }
}

private val ListItemSelectionHorizontalInset = 8.dp
private val ListItemSelectionVerticalInset = 2.dp

/** A subtitle that is cut elsewhere than at its end, which the library always does. */
@Composable
private fun CutSubtitle(
    text: String,
    readsLeftToRight: Boolean,
    overflow: TextOverflow,
) = Text(
    text = text,
    style = MaterialTheme.typography.labelMedium.let { if (readsLeftToRight) it.leftToRightLiteral() else it },
    color = openCodeColor("text-base"),
    maxLines = 1,
    overflow = overflow,
)

/** The inset selection highlight, drawn behind everything the item holds. */
private fun Modifier.listItemSelectionBackground(color: Color): Modifier =
    drawBehind {
        val inset = Offset(ListItemSelectionHorizontalInset.toPx(), ListItemSelectionVerticalInset.toPx())
        drawRoundRect(
            color = color,
            topLeft = inset,
            size = Size(size.width - inset.x * 2, size.height - inset.y * 2),
            cornerRadius = CornerRadius(OpenCodeRadius.medium.toPx()),
        )
    }

/** The library colours a title in one of these, or not at all. */
private val OpenCodeListItemStatusTone.titleTone: DSListItemTone
    get() =
        when (this) {
            OpenCodeListItemStatusTone.Interactive -> DSListItemTone.accent
            OpenCodeListItemStatusTone.Error -> DSListItemTone.danger
            OpenCodeListItemStatusTone.Stale -> DSListItemTone.muted
            OpenCodeListItemStatusTone.Success, OpenCodeListItemStatusTone.Warning, OpenCodeListItemStatusTone.Info -> DSListItemTone.default
        }

private fun listItemLook(
    style: OpenCodeListItemStyle,
    isCompact: Boolean,
): DSListItemLook =
    when {
        isCompact -> CompactLook
        style == OpenCodeListItemStyle.Card -> CardLook
        else -> RowLook
    }

/** What the library draws at the row's end. A compact row has no accessory. */
private fun listItemEnd(
    accessory: OpenCodeListItemAccessory?,
    hasTrailing: Boolean,
    isCompact: Boolean,
): DSListItemTrailing =
    when {
        !isCompact && accessory is OpenCodeListItemAccessory.Toggle -> DSListItemTrailing.control
        !isCompact && accessory == OpenCodeListItemAccessory.Disclosure -> DSListItemTrailing.chevron
        hasTrailing -> DSListItemTrailing.badge
        else -> DSListItemTrailing.none
    }

/** A [content] of the caller's, which shows its own presses as it does [outside] of the row. */
@Composable
private fun ListItemSlot(
    outside: DSPressHook?,
    content: @Composable () -> Unit,
) = CompositionLocalProvider(LocalDSPressHook provides outside) {
    Box(contentAlignment = Alignment.Center) { content() }
}

/** The switch of a [toggle]. Where it [isRow], the row takes the tap and says how it stands. */
@Composable
private fun ListItemSwitch(
    toggle: OpenCodeListItemAccessory.Toggle,
    isRow: Boolean,
    enabled: Boolean,
) = Switch(
    checked = toggle.checked,
    onCheckedChange = toggle.onCheckedChange.takeUnless { isRow },
    enabled = enabled,
    colors = listItemSwitchColors(),
)

/** The tags after the title: they keep their width, and the title gives way. */
@Composable
private fun ListItemTags(
    titleTag: String?,
    isNew: Boolean,
) {
    if (!titleTag.isNullOrBlank()) OpenCodeTag(title = titleTag, size = OpenCodeTagSize.Small)
    if (isNew) {
        OpenCodeTag(title = stringResource(R.string.common_new), size = OpenCodeTagSize.Small, tone = OpenCodeTagTone.Accent)
    }
}

/**
 * The second line of a compact row that the library has no words for: the [path], or nothing, which
 * still keeps the line's place. Null for a plain [subtitle].
 */
@Composable
private fun compactSecondLine(
    path: OpenCodeListItemPath?,
    subtitle: String?,
): (@Composable () -> Unit)? =
    when {
        path != null -> ({ ListItemPathText(path = path) })
        subtitle.isNullOrEmpty() -> ({})
        else -> null
    }

private val OpenCodeListItemStatusTone.libraryTone: DSListItemStatusTone
    get() =
        when (this) {
            OpenCodeListItemStatusTone.Interactive -> DSListItemStatusTone.accent
            OpenCodeListItemStatusTone.Success -> DSListItemStatusTone.success
            OpenCodeListItemStatusTone.Warning -> DSListItemStatusTone.warning
            OpenCodeListItemStatusTone.Error -> DSListItemStatusTone.danger
            OpenCodeListItemStatusTone.Info -> DSListItemStatusTone.neutral
            OpenCodeListItemStatusTone.Stale -> DSListItemStatusTone.stale
        }

/** One line of semantic segments as the library's pieces. */
@Composable
private fun listItemRuns(segments: List<OpenCodeListItemSubtitleSegment>): List<DSListItemRun> {
    val added = openCodeColor("diff-add")
    val deleted = openCodeColor("diff-delete")
    return remember(segments, added, deleted) { segments.map { it.libraryRun(added, deleted) } }
}

private fun OpenCodeListItemSubtitleSegment.libraryRun(
    added: Color,
    deleted: Color,
): DSListItemRun {
    val glyph = icon?.requiredGlyph
    return when (tone) {
        OpenCodeListItemSubtitleTone.Secondary -> DSListItemRun(text, glyph = glyph)
        OpenCodeListItemSubtitleTone.Tertiary -> DSListItemRun(text, DSListItemRunTone.subtle, glyph)
        OpenCodeListItemSubtitleTone.Addition -> DSListItemRun(text, glyph = glyph, color = added)
        OpenCodeListItemSubtitleTone.Deletion -> DSListItemRun(text, glyph = glyph, color = deleted)
        OpenCodeListItemSubtitleTone.Removed -> DSListItemRun(text, DSListItemRunTone.faint, glyph, struck = true)
    }
}

/**
 * The switch in the theme's ink instead of Material's primary tint: an ink track with an inverted
 * thumb when on, a raised track with a muted thumb when off.
 */
@Composable
private fun listItemSwitchColors(): SwitchColors {
    val ink = openCodeColor("button-primary-base")
    val inverted = openCodeColor("icon-invert-base")
    val offTrack = openCodeColor("surface-raised-base")
    val offThumb = openCodeColor("icon-base")
    val offBorder = openCodeColor("text-weaker")
    return SwitchDefaults.colors(
        checkedThumbColor = inverted,
        checkedTrackColor = ink,
        checkedBorderColor = Color.Transparent,
        uncheckedThumbColor = offThumb,
        uncheckedTrackColor = offTrack,
        uncheckedBorderColor = offBorder,
        disabledCheckedThumbColor = inverted.copy(alpha = LIST_ITEM_SWITCH_DISABLED_ALPHA),
        disabledCheckedTrackColor = ink.copy(alpha = LIST_ITEM_SWITCH_DISABLED_ALPHA),
        disabledCheckedBorderColor = Color.Transparent,
        disabledUncheckedThumbColor = offThumb.copy(alpha = LIST_ITEM_SWITCH_DISABLED_ALPHA),
        disabledUncheckedTrackColor = offTrack.copy(alpha = LIST_ITEM_SWITCH_DISABLED_ALPHA),
        disabledUncheckedBorderColor = offBorder.copy(alpha = LIST_ITEM_SWITCH_DISABLED_ALPHA),
    )
}

/** [highlight] clipped to [title]; null when nothing of it is inside. */
internal fun listItemTitleHighlightRange(
    title: String,
    highlight: IntRange,
): IntRange? {
    val start = highlight.first.coerceAtLeast(0)
    val end = highlight.last.coerceAtMost(title.length - 1)
    return if (start > end) null else start..end
}

@Composable
internal fun OpenCodeListItemStatusTone.foreground(): Color =
    when (this) {
        OpenCodeListItemStatusTone.Interactive -> openCodeColor("interactive")
        OpenCodeListItemStatusTone.Success -> openCodeColor("success")
        OpenCodeListItemStatusTone.Warning -> openCodeColor("warning")
        OpenCodeListItemStatusTone.Error -> openCodeColor("error")
        OpenCodeListItemStatusTone.Info -> openCodeColor("text-base")
        OpenCodeListItemStatusTone.Stale -> openCodeColor("text-weak")
    }

@Composable
internal fun OpenCodeListItemStatusTone.background(): Color =
    when (this) {
        OpenCodeListItemStatusTone.Interactive -> openCodeColor("interactive").copy(alpha = 0.12f)
        OpenCodeListItemStatusTone.Success -> openCodeColor("success").copy(alpha = 0.12f)
        OpenCodeListItemStatusTone.Warning -> openCodeColor("warning").copy(alpha = 0.12f)
        OpenCodeListItemStatusTone.Error -> openCodeColor("error").copy(alpha = 0.12f)
        OpenCodeListItemStatusTone.Info -> openCodeColor("text-strong").copy(alpha = 0.10f)
        OpenCodeListItemStatusTone.Stale -> openCodeColor("text-strong").copy(alpha = 0.08f)
    }

/** What leads a row, at full strength: the library fades it with a row that is not [enabled], and draws an icon itself. */
@Composable
internal fun ListItemStartDecoration(
    decorator: StartDecorator,
    enabled: Boolean,
) {
    when (decorator) {
        is StartDecorator.Letter -> {
            val backgroundBase = openCodeColor("background-base")
            val onEdit = decorator.onEdit
            Box(
                modifier =
                    Modifier
                        // Grows with the row's text inside a text region (#1044).
                        .size(openCodeTextScaled(ListItemLetterBadgeSize)),
            ) {
                BadgeCircle(
                    glyph = decorator.glyph,
                    accent = decorator.accent,
                    letterSize = BadgeGlyphScale.Row.letter,
                    emojiSize = BadgeGlyphScale.Row.emoji,
                    modifier = Modifier.fillMaxSize(),
                )
                if (decorator.editable) {
                    BadgeEditMark(ringColor = openCodeColor(decorator.editRing.token), modifier = Modifier.align(Alignment.BottomEnd))
                }
                val statusTone = decorator.statusDot
                val showWorktree = decorator.worktree
                if (statusTone != null && showWorktree) {
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.BottomEnd)
                                .offset(x = 1.dp, y = 1.dp)
                                .size(ListItemLetterStatusDotSize + 4.dp)
                                .border(2.dp, backgroundBase, CircleShape)
                                .clip(CircleShape)
                                .background(statusTone.foreground()),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = OpenCodeIcons.CallSplit,
                            contentDescription = stringResource(R.string.component_worktree),
                            modifier = Modifier.size(10.dp),
                            tint = backgroundBase,
                        )
                    }
                } else {
                    statusTone?.let { tone ->
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 1.dp, y = 1.dp)
                                    .size(ListItemLetterStatusDotSize)
                                    .border(2.dp, backgroundBase, CircleShape)
                                    .clip(CircleShape)
                                    .background(tone.foreground())
                                    .semantics { hideFromAccessibility() },
                        )
                    }
                    if (showWorktree) {
                        Box(
                            modifier =
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .offset(x = 1.dp, y = 1.dp)
                                    .size(ListItemLetterStatusDotSize + 4.dp)
                                    .border(2.dp, backgroundBase, CircleShape)
                                    .clip(CircleShape)
                                    .background(openCodeColor("surface-raised-base")),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = OpenCodeIcons.CallSplit,
                                contentDescription = stringResource(R.string.component_worktree),
                                modifier = Modifier.size(10.dp),
                                tint = openCodeColor("icon-strong-base"),
                            )
                        }
                    }
                }
                if (onEdit != null) {
                    // A 48 dp target centered on the 32 dp badge: required size overflows the
                    // badge's box, so the row keeps its layout while the badge meets the minimum.
                    Box(
                        modifier =
                            Modifier
                                .align(Alignment.Center)
                                .requiredSize(BadgeEditTouchTarget)
                                .clickable(
                                    interactionSource = null,
                                    indication = ripple(bounded = false, radius = BadgeEditTouchTarget / 2),
                                    enabled = enabled,
                                    onClickLabel = decorator.editLabel,
                                    role = Role.Button,
                                    onClick = onEdit,
                                ).semantics { decorator.editLabel?.let { contentDescription = it } },
                    )
                }
            }
        }
        is StartDecorator.IconCircle -> {
            val textStrong = openCodeColor("text-strong")
            val tone = decorator.tone
            Box(
                modifier =
                    Modifier
                        .size(ListItemLetterBadgeSize)
                        .clip(CircleShape)
                        .background(tone?.background() ?: textStrong.copy(alpha = 0.10f)),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = decorator.imageVector,
                    contentDescription = decorator.contentDescription,
                    modifier = Modifier.size(ListItemIconCircleGlyphSize),
                    tint = tone?.foreground() ?: textStrong,
                )
            }
        }
        is StartDecorator.Tile -> ListItemTile(decorator = decorator)
        is StartDecorator.Icon, is StartDecorator.None -> Unit
    }
}

@Preview(showBackground = true)
@Composable
private fun OpenCodeListItemPreview() {
    OpenCodeTheme(darkTheme = true) {
        Column {
            OpenCodeListItem(
                title = "Material Design Icons integration plan",
                subtitle = "http://127.0.0.1:4096/",
                status = OpenCodeListItemStatus(text = "Working · 14m", tone = OpenCodeListItemStatusTone.Interactive),
                caption = "sidebar-v2-concepts",
                startDecorator = StartDecorator.Letter('A', LetterAccent.Violet),
            )
            OpenCodeListItem(
                title = "contact.html",
                subtitleSegments =
                    listOf(
                        OpenCodeListItemSubtitleSegment("Modified · ", OpenCodeListItemSubtitleTone.Secondary),
                        OpenCodeListItemSubtitleSegment("+51", OpenCodeListItemSubtitleTone.Addition),
                        OpenCodeListItemSubtitleSegment(" ", OpenCodeListItemSubtitleTone.Secondary),
                        OpenCodeListItemSubtitleSegment("−7", OpenCodeListItemSubtitleTone.Deletion),
                    ),
            )
            OpenCodeListItem(
                title = "Sidebar v2 UX Redesign",
                subtitle = "~/Projects/opencode-mobile",
                status = OpenCodeListItemStatus(text = "Running", tone = OpenCodeListItemStatusTone.Interactive),
                caption = "now",
                startDecorator = StartDecorator.Letter('t', LetterAccent.Blue),
            )
            OpenCodeListItem(
                title = "Retry provider error",
                subtitle = "~/Projects/opencode-mobile",
                status = OpenCodeListItemStatus(text = "Retrying", tone = OpenCodeListItemStatusTone.Warning),
                caption = "now",
                startDecorator = StartDecorator.Letter('O', LetterAccent.Violet),
            )
            OpenCodeListItem(
                title = "Idle session",
                subtitle = "~/Projects/playground",
                status = OpenCodeListItemStatus(text = "Idle", tone = OpenCodeListItemStatusTone.Info),
                caption = "14m ago",
                startDecorator = StartDecorator.Letter('P', LetterAccent.Cyan),
            )
            OpenCodeListItem(
                title = "Cached running session",
                subtitle = "~/Projects/opencode-mobile",
                status = OpenCodeListItemStatus(text = "Running", tone = OpenCodeListItemStatusTone.Stale),
                caption = "now",
                startDecorator = StartDecorator.Letter('O', LetterAccent.Violet),
            )
            OpenCodeListItem(
                title = "Keep split pane in step with the sidebar",
                subtitleSegments =
                    listOf(
                        OpenCodeListItemSubtitleSegment(
                            "opencode-mobile-enterprise-edition",
                            OpenCodeListItemSubtitleTone.Secondary,
                            OpenCodeIcons.Folder,
                        ),
                    ),
                detailSegments =
                    listOf(
                        OpenCodeListItemSubtitleSegment(
                            "feature/ope-1042-show-worktree-and-project-on-home-rows",
                            OpenCodeListItemSubtitleTone.Tertiary,
                            OpenCodeIcons.CallSplit,
                        ),
                        OpenCodeListItemSubtitleSegment(" · opencode-mobile-1042", OpenCodeListItemSubtitleTone.Tertiary),
                    ),
                status = OpenCodeListItemStatus(text = "Running", tone = OpenCodeListItemStatusTone.Interactive),
                caption = "13m ago",
                startDecorator = StartDecorator.Letter('O', LetterAccent.Red),
            )
            OpenCodeListItem(
                title = "All projects",
                subtitle = "8 projects",
                startDecorator = StartDecorator.IconCircle(OpenCodeIcons.Widgets, null),
            )
        }
    }
}
