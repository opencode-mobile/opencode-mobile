package dev.opencode.designsystem.components.lists

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.InlineTextContent
import androidx.compose.foundation.text.appendInlineContent
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.isSpecified
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.Placeholder
import androidx.compose.ui.text.PlaceholderVerticalAlign
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.em
import dev.opencode.designsystem.components.data.tabular
import dev.opencode.designsystem.draw.DSGlyphMark
import dev.opencode.designsystem.draw.DSLabel
import dev.opencode.designsystem.draw.DSMark
import dev.opencode.designsystem.draw.cased
import dev.opencode.designsystem.draw.inkOnGlass
import dev.opencode.designsystem.draw.readable
import dev.opencode.designsystem.draw.tightLines
import dev.opencode.designsystem.draw.titleInk
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.spec.DSTypeRole
import dev.opencode.designsystem.spec.weighted
import dev.opencode.designsystem.theme.DSComponentStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** `stale` is a state that no longer moves, such as one kept from before the connection was lost. */
enum class DSListItemStatusTone { accent, success, warning, danger, neutral, stale }

/** A word or two on how it stands with the thing of a row. The colour repeats what the [label] says. */
@Immutable
data class DSListItemStatus(
    val label: String,
    val tone: DSListItemStatusTone = DSListItemStatusTone.neutral,
)

/** A small glyph before the caption of a row. A screen reader hears [accessibilityLabel] and then the caption. */
@Immutable
data class DSListItemCaptionMark(
    val glyph: DSGlyph,
    val accessibilityLabel: String,
)

/** `default` is the colour of the line that the piece stands in. */
enum class DSListItemRunTone { default, subtle, faint, success, danger }

/** One piece of a line that has several, with a small [glyph] before it. [struck] is what is gone. [color] is one that the caller owns. */
@Immutable
data class DSListItemRun(
    val text: String,
    val tone: DSListItemRunTone = DSListItemRunTone.default,
    val glyph: DSGlyph? = null,
    val struck: Boolean = false,
    val color: Color = Color.Unspecified,
)

/** What the title of a row is written in. */
internal fun DSComponentStyle.titleWords(emphasized: Boolean): DSTypeRole =
    text("titleText").weighted(if (emphasized) "semibold" else option("titleWeight"))

/** What the subtitle, the detail and `meta` of a row are written in. */
internal fun DSComponentStyle.subtitleWords(): DSTypeRole =
    (textBetween("subtitleWords") ?: text("subtitleText")).weighted(option("subtitleWeight"))

/** The part of [title] from the first to the last of [asked], or null when that is not all in it. */
internal fun foundIn(
    title: String,
    asked: IntRange?,
): IntRange? = asked?.takeIf { !it.isEmpty() && it.first >= 0 && it.last < title.length }

/** How strong the tint behind what a search found is. A disabled row has its own where the style says so. */
internal fun DSComponentStyle.foundStrength(enabled: Boolean): Float {
    val off = if (enabled) null else sizeBetween("highlightDisabled")
    return (off ?: sizeBetween("highlight"))?.value ?: FOUND
}

/** The title with the part a search [found] on a tint. */
@Composable
internal fun FoundTitle(
    look: DSListItemLook?,
    title: String,
    found: IntRange,
    type: DSTypeRole,
    color: Color,
    maxLines: Int,
    enabled: Boolean,
    modifier: Modifier,
) {
    val tint = DSTheme.colors.accent.copy(alpha = DSTheme.component("listItem", look).foundStrength(enabled))
    val words = type.cased(title)
    val marked =
        remember(words, found, tint) {
            buildAnnotatedString {
                append(words)
                // Upper case can make a word longer, and then the place is not the same.
                if (words.length == title.length) addStyle(SpanStyle(background = tint), found.first, found.last + 1)
            }
        }
    BasicText(
        text = marked,
        modifier = modifier.readable(title, type.text).tightLines(type.text),
        style = type.text.copy(color = inkOnGlass(titleInk(color, type), DSMark.word)),
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** A line of short pieces, cut at its end. [faint] is one ink for all of them, or null. */
@Composable
internal fun RunsLine(
    runs: List<DSListItemRun>,
    type: DSTypeRole,
    color: Color,
    faint: Color?,
    modifier: Modifier = Modifier,
) {
    val colors = DSTheme.colors
    val inks =
        runs.map { run ->
            val ink =
                when {
                    faint != null -> faint
                    run.color.isSpecified -> run.color
                    else ->
                        when (run.tone) {
                            DSListItemRunTone.default -> color
                            DSListItemRunTone.subtle -> colors.textSubtle
                            DSListItemRunTone.faint -> colors.textFaint
                            DSListItemRunTone.success -> colors.success
                            DSListItemRunTone.danger -> colors.dangerText
                        }
                }
            inkOnGlass(ink, DSMark.word)
        }
    val words =
        remember(runs, inks) {
            buildAnnotatedString {
                runs.forEachIndexed { index, run ->
                    // It needs some text, and a screen reader says nothing for this one.
                    if (run.glyph != null) appendInlineContent(index.toString(), "\u200B")
                    val line = if (run.struck) TextDecoration.LineThrough else null
                    withStyle(SpanStyle(color = inks[index], textDecoration = line)) { append(run.text) }
                }
            }
        }
    val after = DSTheme.space.xxs
    // As large as the letters, less the room after it.
    val size = with(LocalDensity.current) { minOf(type.text.fontSize.toDp() * GLYPH_ROOM - after, type.text.fontSize.toDp()) }
    val room = Modifier.fillMaxSize().padding(end = after)
    val glyphs =
        remember(runs, inks, size) {
            runs
                .mapIndexedNotNull { index, run ->
                    val glyph = run.glyph ?: return@mapIndexedNotNull null
                    val place = Placeholder(GLYPH_ROOM.em, 1.em, PlaceholderVerticalAlign.TextCenter)
                    index.toString() to InlineTextContent(place) { DSGlyphMark(glyph, size, color = inks[index], room = room) }
                }.toMap()
        }
    BasicText(
        text = words,
        modifier = modifier.readable(words.text, type.text).tightLines(type.text),
        style = type.text.copy(color = color),
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        inlineContent = glyphs,
    )
}

/** What a row says of itself apart from its name. */
@Immutable
internal class RowSide(
    val look: DSListItemLook?,
    val caption: String?,
    val mark: DSListItemCaptionMark?,
    val status: DSListItemStatus?,
    /** One ink for all of it: that of a tonal row, or of a disabled one that is faint. */
    val ink: Color?,
    val isFaint: Boolean,
    /** Where its words are drawn as they are given, the direction of the layout. */
    val direction: TextDirection = TextDirection.Unspecified,
    /** The mark and the caption are two things for a screen reader. */
    val apart: Boolean = false,
) {
    val hasCaption: Boolean get() = !caption.isNullOrEmpty() || mark != null
    val isEmpty: Boolean get() = !hasCaption && status == null
}

/** The caption over the status, after the words of the row. */
@Composable
internal fun SideColumn(side: RowSide) {
    val style = DSTheme.component("listItem", side.look)
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs), horizontalAlignment = Alignment.End) {
        if (side.hasCaption) Caption(side, Modifier.padding(end = style.sizeBetween("captionEnd") ?: DSTheme.space.none))
        side.status?.let { StatusWord(side, it) }
    }
}

@Composable
internal fun Caption(
    side: RowSide,
    modifier: Modifier = Modifier,
) {
    val style = DSTheme.component("listItem", side.look)
    val color = side.ink ?: style.color("captionColor")
    val plain = style.text("captionText").weighted(style.option("subtitleWeight"))
    val type = if (style.option("captionDigits") == "tabular") remember(plain) { plain.tabular() } else plain
    val mark = side.mark
    val words: @Composable (Modifier) -> Unit = {
        if (!side.caption.isNullOrEmpty()) {
            DSLabel(side.caption, type, it, color, maxLines = 1, align = TextAlign.End, direction = side.direction, clips = true)
        }
    }
    if (mark == null) {
        words(modifier)
        return
    }
    val spoken = listOfNotNull(mark.accessibilityLabel, side.caption?.ifEmpty { null }).joinToString()
    Row(
        modifier = if (side.apart) modifier else modifier.clearAndSetSemantics { text = AnnotatedString(spoken) },
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.xs),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val ink = side.ink ?: if (style.option("captionMarkColor") == "textSubtle") DSTheme.colors.textSubtle else color
        DSGlyphMark(
            glyph = mark.glyph,
            size = style.sizeBetween("captionMark") ?: DSTheme.size.iconSm,
            color = ink,
            accessibilityLabel = mark.accessibilityLabel.takeIf { side.apart },
        )
        words(Modifier)
    }
}

@Composable
internal fun StatusWord(
    side: RowSide,
    status: DSListItemStatus,
) {
    val style = DSTheme.component("listItem", side.look)
    val colors = DSTheme.colors
    val own =
        when (status.tone) {
            DSListItemStatusTone.accent -> colors.accentText
            DSListItemStatusTone.success -> colors.success
            DSListItemStatusTone.warning -> colors.warning
            DSListItemStatusTone.danger -> colors.dangerText
            DSListItemStatusTone.neutral -> colors.textMuted
            DSListItemStatusTone.stale -> style.color("staleColor")
        }
    val ink = side.ink ?: own
    val usual = style.text("statusText")
    if (style.option("status") == "text") {
        val words = (style.textBetween("subtitleWords") ?: usual).weighted("semibold")
        DSLabel(status.label, words, color = ink, maxLines = 1, direction = side.direction, clips = true)
        return
    }
    val ground =
        when {
            side.isFaint -> colors.surface
            status.tone == DSListItemStatusTone.neutral -> colors.text.copy(alpha = style.sizeBetween("quietWash")?.value ?: QUIET)
            status.tone == DSListItemStatusTone.stale -> colors.text.copy(alpha = style.sizeBetween("staleWash")?.value ?: STALE)
            else -> ink.copy(alpha = GROUND)
        }
    DSLabel(
        text = status.label,
        type = usual.weighted("semibold"),
        modifier =
            Modifier
                .clip(dsShape(DSTheme.shape.full))
                .background(ground)
                .padding(
                    horizontal = style.sizeBetween("statusX") ?: DSTheme.space.sm,
                    vertical = style.sizeBetween("statusY") ?: DSTheme.space.xxs,
                ),
        color = ink,
        maxLines = 1,
        align = TextAlign.Center,
        direction = side.direction,
        clips = true,
    )
}

/**
 * Words that give way to what stands at the [end] of their own line. Where the row [showsWhole] its words, that goes below before one of
 * them breaks.
 */
@Composable
internal fun LineWithEnd(
    showsWhole: Boolean,
    end: (@Composable () -> Unit)?,
    words: @Composable (Modifier) -> Unit,
) {
    val gap = DSTheme.space.sm
    when {
        end == null -> words(Modifier)
        showsWhole -> TitleRow(besideGap = gap, end = end) { words(Modifier) }
        else ->
            Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
                words(takesTheRest())
                end()
            }
    }
}

private fun RowScope.takesTheRest(): Modifier = Modifier.weight(1f)

/** The strength of the tint behind what a search found. */
private const val FOUND = 0.2f

/** The strength of the ground of a status in its own tone, and of one that is `neutral` or `stale`. */
private const val GROUND = 0.12f
private const val QUIET = 0.1f
private const val STALE = 0.08f

/** The room of a glyph in a line, in sizes of its letters. */
private const val GLYPH_ROOM = 1.15f
