package dev.opencode.mobile.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.opencode.mobile.R
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.OpenCodePillShape
import dev.opencode.mobile.theme.OpenCodeRadius
import dev.opencode.mobile.theme.OpenCodeTheme
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.theme.openCodeTextScaled
import dev.opencode.mobile.ui.icons.OpenCodeIcons

private val ListItemLetterBadgeSize = 32.dp
private const val LIST_ITEM_TITLE_HIGHLIGHT_ALPHA = 0.24f
private const val LIST_ITEM_SWITCH_DISABLED_ALPHA = 0.38f
private val ListItemLetterStatusDotSize = 10.dp
private val BadgeEditTouchTarget = 48.dp
private val ListItemIconDecoratorSize = 24.dp
private val ListItemIconCircleGlyphSize = 16.dp
private val ListItemCornerRadius = OpenCodeRadius.small

// Plain-style selection and press highlights are inset from the row edges so they read as
// a compact rounded highlight; the row frame, padding, and tap target are unchanged.
private val ListItemSelectionHorizontalInset = 8.dp
private val ListItemSelectionVerticalInset = 2.dp
private val ListItemSelectionShape = RoundedCornerShape(OpenCodeRadius.medium)
private val ListItemVerticalPadding = 12.dp
private val ListItemTitleSubtitleSpacing = 2.dp
private val ListItemMetaSpacing = 4.dp
private val SubtitleIconWidth = 1.15.em
private val SubtitleIconHeight = 1.em
private val ListItemTitleTagSpacing = 6.dp
private val StatusChipShape = OpenCodePillShape
private const val ListItemPressedScale = 0.965f
private const val ListItemPopPeakScale = 1.035f

private fun subtitleIconId(index: Int): String = "subtitle-icon-$index"

private val OpenCodeListItemTextFlow.maxLines: Int
    get() =
        when (this) {
            OpenCodeListItemTextFlow.SingleLine -> 1
            OpenCodeListItemTextFlow.Wrapped -> Int.MAX_VALUE
        }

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

@OptIn(ExperimentalFoundationApi::class)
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
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    val isFocused by interactionSource.collectIsFocusedAsState()
    val haptic = LocalHapticFeedback.current
    val popScale = remember { Animatable(1f) }
    var popTick by remember { mutableIntStateOf(0) }
    var isPopping by remember { mutableStateOf(false) }
    val pressScale by animateFloatAsState(
        targetValue = if (enabled && isPressed && !isPopping) ListItemPressedScale else 1f,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium),
        label = "listItemPressScale",
    )
    LaunchedEffect(popTick) {
        if (popTick == 0) return@LaunchedEffect
        isPopping = true
        popScale.snapTo(ListItemPressedScale)
        popScale.animateTo(
            ListItemPopPeakScale,
            animationSpec = spring(dampingRatio = 0.48f, stiffness = Spring.StiffnessMediumLow),
        )
        popScale.animateTo(
            1f,
            animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMedium),
        )
        isPopping = false
    }
    val combinedScale = if (isPopping) popScale.value else pressScale
    val surfaceBase = openCodeColor("surface-base")
    val surfaceRaised = openCodeColor("surface-raised-base")
    val isPlain = style == OpenCodeListItemStyle.Plain
    val containerColor =
        when {
            style == OpenCodeListItemStyle.Card && selected -> surfaceRaised
            style == OpenCodeListItemStyle.Card -> surfaceBase
            else -> Color.Transparent
        }
    val highlightsFooter = isPlain && selected && footer != null
    val plainHighlightColor =
        when {
            highlightsFooter -> Color.Transparent
            selected -> surfaceRaised
            enabled && isPressed -> surfaceRaised.copy(alpha = 0.92f)
            else -> Color.Transparent
        }
    // Plain rows draw their ripple on the inset highlight layer below, so the row-level
    // clickable keeps the full-width tap target without a full-bleed ripple.
    val rowIndication = if (isPlain) null else ripple(bounded = true)
    val containerShape = RoundedCornerShape(ListItemCornerRadius)
    val contentColor =
        if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    val textStrong = openCodeColor("text-strong")
    val textBase = openCodeColor("text-base")
    val textWeaker = openCodeColor("text-weaker")
    val borderWeaker = openCodeColor("border-weaker-base")
    val hasMeta = status != null || !caption.isNullOrEmpty() || captionMark != null
    val playContextPop: () -> Unit = {
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        popTick += 1
    }
    // A switch row with no click of its own toggles as a whole, so the switch needs no touch
    // target of its own and the row stays as short as its text.
    val rowToggle = (accessory as? OpenCodeListItemAccessory.Toggle)?.takeIf { onClick == null && onLongPress == null }
    val interactionModifier =
        when {
            onClick != null && onLongPress != null ->
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = rowIndication,
                    enabled = enabled,
                    onClick = onClick,
                    onLongClick = {
                        playContextPop()
                        onLongPress()
                    },
                    onLongClickLabel = stringResource(R.string.component_list_item_show_actions),
                )
            onClick != null ->
                Modifier.clickable(
                    interactionSource = interactionSource,
                    indication = rowIndication,
                    enabled = enabled,
                    onClick = onClick,
                )
            onLongPress != null ->
                Modifier.combinedClickable(
                    interactionSource = interactionSource,
                    indication = rowIndication,
                    enabled = enabled,
                    onClick = {},
                    onLongClick = {
                        playContextPop()
                        onLongPress()
                    },
                    onLongClickLabel = stringResource(R.string.component_list_item_show_actions),
                )
            rowToggle != null ->
                Modifier.toggleable(
                    value = rowToggle.checked,
                    interactionSource = interactionSource,
                    indication = rowIndication,
                    enabled = enabled,
                    role = Role.Switch,
                    onValueChange = rowToggle.onCheckedChange,
                )
            else -> Modifier
        }

    CompositionLocalProvider(LocalContentColor provides contentColor) {
        Column(
            modifier =
                modifier
                    .fillMaxWidth()
                    .scale(combinedScale)
                    .clip(containerShape)
                    .background(containerColor, containerShape)
                    .then(if (highlightsFooter) Modifier.listItemSelectionBackground(surfaceRaised) else Modifier)
                    .then(
                        if (style == OpenCodeListItemStyle.Card) {
                            Modifier.border(1.dp, borderWeaker, containerShape)
                        } else {
                            Modifier
                        },
                    ),
        ) {
            Box(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .openCodeFocusRing(focused = isFocused && !isPlain, shape = containerShape)
                        .then(if (interactionModifier === Modifier) Modifier else Modifier.openCodeControl(enabled))
                        // A secondary click opens the same actions as a long-press.
                        .openCodeSecondaryClick(enabled = enabled && onLongPress != null) { onLongPress?.invoke() }
                        .then(interactionModifier)
                        .then(
                            if (choiceSelected == null) {
                                Modifier
                            } else {
                                // The chosen row may have no click to merge its text for it.
                                Modifier.semantics(mergeDescendants = onClick == null) {
                                    role = Role.RadioButton
                                    // `this.`: the row's own `selected` parameter shadows the property.
                                    this.selected = choiceSelected
                                }
                            },
                        ),
            ) {
                if (isPlain) {
                    Box(
                        modifier =
                            Modifier
                                .matchParentSize()
                                .padding(
                                    horizontal = ListItemSelectionHorizontalInset,
                                    vertical = ListItemSelectionVerticalInset,
                                ).clip(ListItemSelectionShape)
                                .background(plainHighlightColor, ListItemSelectionShape)
                                .indication(interactionSource, ripple(bounded = true))
                                .openCodeFocusRing(focused = isFocused, shape = ListItemSelectionShape),
                    )
                }
                if (variant == OpenCodeListItemVariant.Compact) {
                    CompactListItemContent(
                        title = title,
                        titleEmphasized = titleEmphasized,
                        titleHighlight = titleHighlight,
                        path = path,
                        subtitle = subtitle,
                        subtitleReadsLeftToRight = subtitleReadsLeftToRight,
                        status = status,
                        caption = caption,
                        startDecorator = startDecorator,
                        enabled = enabled,
                        trailing = trailing,
                        captionMark = captionMark,
                    )
                } else {
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = ListItemVerticalPadding),
                        verticalAlignment =
                            if (textFlow == OpenCodeListItemTextFlow.Wrapped) Alignment.Top else Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        ListItemStartDecoration(decorator = startDecorator, enabled = enabled)
                        val textMaxLines = if (style == OpenCodeListItemStyle.Card) Int.MAX_VALUE else textFlow.maxLines

                        Column(
                            // Wrapped rows align to the top for the start decorator; next to a
                            // switch a single line of text centers on it instead.
                            modifier =
                                Modifier
                                    .weight(1f)
                                    .then(
                                        if (accessory is OpenCodeListItemAccessory.Toggle) {
                                            Modifier.align(Alignment.CenterVertically)
                                        } else {
                                            Modifier
                                        },
                                    ),
                            verticalArrangement = Arrangement.spacedBy(ListItemTitleSubtitleSpacing),
                        ) {
                            val titleText = @Composable { titleModifier: Modifier ->
                                Text(
                                    text = listItemTitleText(title, titleHighlight),
                                    color = if (enabled) titleTone?.foreground() ?: textStrong else textWeaker,
                                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.SemiBold),
                                    maxLines = textMaxLines,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = titleModifier,
                                )
                            }
                            if (titleTag.isNullOrBlank() && !isNew) {
                                titleText(Modifier)
                            } else {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(ListItemTitleTagSpacing),
                                ) {
                                    titleText(Modifier.weight(1f, fill = false))
                                    if (!titleTag.isNullOrBlank()) OpenCodeTag(title = titleTag, size = OpenCodeTagSize.Small)
                                    if (isNew) {
                                        OpenCodeTag(
                                            title = stringResource(R.string.common_new),
                                            size = OpenCodeTagSize.Small,
                                            tone = OpenCodeTagTone.Accent,
                                        )
                                    }
                                }
                            }
                            if (subtitleSegments != null) {
                                ListItemSegmentsText(subtitleSegments, enabled)
                            } else if (subtitle != null) {
                                Text(
                                    text = subtitle,
                                    style =
                                        MaterialTheme.typography.labelMedium.let {
                                            if (subtitleReadsLeftToRight) it.leftToRightLiteral() else it
                                        },
                                    color = if (enabled) textBase else textWeaker,
                                    maxLines = textMaxLines,
                                    overflow = subtitleOverflow,
                                )
                            }
                            if (!detailSegments.isNullOrEmpty()) {
                                ListItemSegmentsText(detailSegments, enabled)
                            }
                        }

                        if (hasMeta) {
                            ListItemMetaColumn(
                                status = status,
                                caption = caption,
                                captionMark = captionMark,
                                enabled = enabled,
                                textBase = textBase,
                                textWeaker = textWeaker,
                            )
                        }

                        if (trailing != null) {
                            Box(contentAlignment = Alignment.Center) { trailing() }
                        }

                        when (val itemAccessory = accessory) {
                            null -> Unit
                            OpenCodeListItemAccessory.Disclosure -> {
                                Icon(
                                    imageVector = OpenCodeIcons.ChevronRight,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = if (enabled) openCodeColor("text-base") else openCodeColor("text-weaker"),
                                )
                            }
                            is OpenCodeListItemAccessory.Toggle -> {
                                Switch(
                                    checked = itemAccessory.checked,
                                    onCheckedChange = itemAccessory.onCheckedChange.takeIf { rowToggle == null },
                                    enabled = enabled,
                                    colors = listItemSwitchColors(),
                                    modifier = Modifier.align(Alignment.CenterVertically),
                                )
                            }
                        }
                    }
                }
            }
            if (footer != null) {
                if (!highlightsFooter) {
                    HorizontalDivider(color = borderWeaker, modifier = Modifier.padding(horizontal = 16.dp))
                }
                footer()
            }
        }
    }
}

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

/** [title] with [highlight] marked on the interactive tint; plain when there is nothing to mark. */
@Composable
internal fun listItemTitleText(
    title: String,
    highlight: IntRange?,
): AnnotatedString {
    val range = highlight?.let { listItemTitleHighlightRange(title, it) } ?: return AnnotatedString(title)
    val background = openCodeColor("interactive").copy(alpha = LIST_ITEM_TITLE_HIGHLIGHT_ALPHA)
    return buildAnnotatedString {
        append(title)
        addStyle(SpanStyle(background = background), range.first, range.last + 1)
    }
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
private fun ListItemMetaColumn(
    status: OpenCodeListItemStatus?,
    caption: String?,
    captionMark: OpenCodeListItemCaptionMark?,
    enabled: Boolean,
    textBase: Color,
    textWeaker: Color,
) {
    Column(
        modifier = Modifier.width(IntrinsicSize.Max),
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(ListItemMetaSpacing),
    ) {
        if (!caption.isNullOrEmpty() || captionMark != null) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(end = 2.dp),
                horizontalArrangement = Arrangement.spacedBy(ListItemCaptionMarkSpacing, Alignment.End),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (captionMark != null) ListItemCaptionMarkIcon(captionMark, enabled)
                if (!caption.isNullOrEmpty()) {
                    Text(
                        text = caption,
                        color = if (enabled) textBase else textWeaker,
                        style = MaterialTheme.typography.labelMedium,
                        textAlign = TextAlign.End,
                        maxLines = 1,
                    )
                }
            }
        }
        if (status != null) {
            ListItemStatusPill(status = status, enabled = enabled)
        }
    }
}

/** Gap between a [OpenCodeListItemCaptionMark] and the caption after it. */
internal val ListItemCaptionMarkSpacing = 4.dp

/** The [OpenCodeListItemCaptionMark] glyph: 14 dp, muted, read with the row. */
@Composable
internal fun ListItemCaptionMarkIcon(
    mark: OpenCodeListItemCaptionMark,
    enabled: Boolean,
) {
    Icon(
        imageVector = mark.icon,
        contentDescription = mark.description,
        tint = if (enabled) openCodeColor("text-weak") else openCodeColor("text-weaker"),
        modifier = Modifier.size(14.dp),
    )
}

/** Status chip. */
@Composable
internal fun ListItemStatusPill(
    status: OpenCodeListItemStatus,
    enabled: Boolean,
) {
    val foreground = if (enabled) status.tone.foreground() else openCodeColor("text-weaker")
    val background = if (enabled) status.tone.background() else openCodeColor("surface-raised-base")
    Text(
        text = status.text,
        color = foreground,
        textAlign = TextAlign.Center,
        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        modifier =
            Modifier
                .clip(StatusChipShape)
                .background(background)
                .padding(horizontal = 8.dp, vertical = 3.dp),
    )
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

@Composable
internal fun ListItemStartDecoration(
    decorator: StartDecorator,
    enabled: Boolean,
) {
    if (decorator is StartDecorator.None) return
    val emphasize =
        Modifier.then(
            if (enabled) Modifier else Modifier.alpha(0.7f),
        )
    when (decorator) {
        is StartDecorator.Letter -> {
            val backgroundBase = openCodeColor("background-base")
            val onEdit = decorator.onEdit
            Box(
                modifier =
                    Modifier
                        // Grows with the row's text inside a text region (#1044).
                        .size(openCodeTextScaled(ListItemLetterBadgeSize))
                        .then(emphasize),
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
        is StartDecorator.Icon -> {
            val tint =
                if (enabled) {
                    openCodeColor("icon-strong-base")
                } else {
                    openCodeColor("icon-base")
                }
            Icon(
                imageVector = decorator.imageVector,
                contentDescription = decorator.contentDescription,
                modifier = Modifier.size(ListItemIconDecoratorSize).then(emphasize),
                tint = tint,
            )
        }
        is StartDecorator.IconCircle -> {
            val textStrong = openCodeColor("text-strong")
            val tone = decorator.tone
            Box(
                modifier =
                    Modifier
                        .size(ListItemLetterBadgeSize)
                        .clip(CircleShape)
                        .background(tone?.background() ?: textStrong.copy(alpha = 0.10f))
                        .then(emphasize),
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
        is StartDecorator.Tile -> ListItemTile(decorator = decorator, modifier = emphasize)
        is StartDecorator.None -> Unit
    }
}

/** One line of semantic segments with inline icons, cut with an ellipsis at its end. */
@Composable
private fun ListItemSegmentsText(
    segments: List<OpenCodeListItemSubtitleSegment>,
    enabled: Boolean,
) {
    val textBase = openCodeColor("text-base")
    val textWeak = openCodeColor("text-weak")
    val textWeaker = openCodeColor("text-weaker")
    val diffAdd = openCodeColor("diff-add")
    val diffDelete = openCodeColor("diff-delete")
    val segmentColors =
        segments.map { segment ->
            if (!enabled) {
                textWeaker
            } else {
                when (segment.tone) {
                    OpenCodeListItemSubtitleTone.Secondary -> textBase
                    OpenCodeListItemSubtitleTone.Tertiary -> textWeak
                    OpenCodeListItemSubtitleTone.Addition -> diffAdd
                    OpenCodeListItemSubtitleTone.Deletion -> diffDelete
                    OpenCodeListItemSubtitleTone.Removed -> textWeaker
                }
            }
        }
    val inlineIcons =
        segments
            .mapIndexedNotNull { index, segment ->
                val icon = segment.icon ?: return@mapIndexedNotNull null
                subtitleIconId(index) to
                    InlineTextContent(
                        Placeholder(
                            width = SubtitleIconWidth,
                            height = SubtitleIconHeight,
                            placeholderVerticalAlign = PlaceholderVerticalAlign.TextCenter,
                        ),
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = null,
                            tint = segmentColors[index],
                            modifier = Modifier.fillMaxSize().padding(end = 2.dp),
                        )
                    }
            }.toMap()
    Text(
        text =
            buildAnnotatedString {
                segments.forEachIndexed { index, segment ->
                    // Decorative icon: alternate text must be non-empty, so use a zero-width space
                    // rather than the default replacement character screen readers announce.
                    if (segment.icon != null) appendInlineContent(subtitleIconId(index), "\u200B")
                    val decoration =
                        if (segment.tone == OpenCodeListItemSubtitleTone.Removed) TextDecoration.LineThrough else null
                    withStyle(SpanStyle(color = segmentColors[index], textDecoration = decoration)) { append(segment.text) }
                }
            },
        inlineContent = inlineIcons,
        style = MaterialTheme.typography.labelMedium,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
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
