package dev.opencode.mobile.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import androidx.compose.ui.unit.dp
import dev.opencode.mobile.domain.icon.BadgeGraphemes
import dev.opencode.mobile.theme.LetterAccent
import dev.opencode.mobile.theme.LocalOpenCodeDarkTheme
import dev.opencode.mobile.theme.badgeColors
import dev.opencode.mobile.theme.openCodeColor
import dev.opencode.mobile.ui.icons.OpenCodeIcons

/**
 * What a server or project badge shows: the name's first letter, tinted in the accent's glyph
 * color, or one emoji drawn in its own colors. Each holds exactly one grapheme cluster.
 */
@Immutable
sealed interface BadgeGlyph {
    val text: String

    /** One uppercase letter or digit, or "?" for anything else. */
    data class Letter(
        override val text: String,
    ) : BadgeGlyph

    /** One emoji grapheme (modifiers, ZWJ sequences, flags and keycaps included). */
    data class Emoji(
        override val text: String,
    ) : BadgeGlyph

    companion object {
        /** The badge letter for [character]: uppercased, or "?" when it is not a letter or digit. */
        fun letter(character: Char): BadgeGlyph = Letter(normalizedBadgeLetter(character.toString()))

        /** The first grapheme of [name], uppercased, or "?" when it is not a letter or digit. */
        fun letterOf(name: String): BadgeGlyph = Letter(normalizedBadgeLetter(BadgeGraphemes.first(name.trim()).orEmpty()))
    }
}

/** First grapheme uppercased when it starts with a letter or digit; otherwise "?". */
internal fun normalizedBadgeLetter(grapheme: String): String {
    if (grapheme.isEmpty()) return "?"
    val first = grapheme.codePointAt(0)
    if (!Character.isLetterOrDigit(first)) return "?"
    return grapheme.uppercase()
}

/** Glyph point sizes per badge size, from the shared badge contract. */
internal enum class BadgeGlyphScale(
    val letter: TextUnit,
    val emoji: TextUnit,
) {
    Tile(letter = TextUnit(17f, TextUnitType.Sp), emoji = TextUnit(21f, TextUnitType.Sp)),
    Row(letter = TextUnit(14f, TextUnitType.Sp), emoji = TextUnit(18f, TextUnitType.Sp)),
    Chip(letter = TextUnit(10f, TextUnitType.Sp), emoji = TextUnit(12.5f, TextUnitType.Sp)),
    TopBar(letter = TextUnit(9f, TextUnitType.Sp), emoji = TextUnit(11f, TextUnitType.Sp)),
}

/**
 * The badge's glyph, centered in its box: a bold letter in [tint], or an untinted emoji. Letter
 * and emoji share the box so rows line up whichever one a badge shows.
 */
@Composable
internal fun BadgeGlyphText(
    glyph: BadgeGlyph,
    letterSize: TextUnit,
    emojiSize: TextUnit,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    when (glyph) {
        is BadgeGlyph.Letter ->
            Text(
                text = glyph.text,
                fontSize = letterSize,
                fontWeight = FontWeight.Bold,
                color = tint,
                textAlign = TextAlign.Center,
                maxLines = 1,
                modifier = modifier,
            )
        is BadgeGlyph.Emoji ->
            Text(
                text = glyph.text,
                // Emoji ignore the tint and the bold weight; a unit line height keeps them centered.
                style = TextStyle(fontSize = emojiSize, lineHeight = emojiSize, textAlign = TextAlign.Center),
                maxLines = 1,
                modifier = modifier,
            )
    }
}

/** A round badge of [size] in [accent]'s colors showing [glyph]. Decorative: the row carries the label. */
@Composable
internal fun BadgeCircle(
    glyph: BadgeGlyph,
    accent: LetterAccent,
    letterSize: TextUnit,
    emojiSize: TextUnit,
    modifier: Modifier = Modifier,
) {
    val (fill, tint) = accent.badgeColors(LocalOpenCodeDarkTheme.current)
    Box(
        modifier =
            modifier
                .clip(CircleShape)
                .background(fill)
                .semantics { hideFromAccessibility() },
        contentAlignment = Alignment.Center,
    ) {
        BadgeGlyphText(glyph = glyph, letterSize = letterSize, emojiSize = emojiSize, tint = tint)
    }
}

/** The surface under an editable badge; the pencil mark's ring takes its color. */
enum class BadgeEditRing(
    internal val token: String,
) {
    /** The screen background. */
    Background("background-base"),

    /** A sheet or a card row ([OpenCodeListItemStyle.Card]). */
    Surface("surface-base"),

    /** A raised surface, such as a selected card row. */
    RaisedSurface("surface-raised-base"),
}

/**
 * Pencil mark on an editable badge's bottom-end corner: a 16 dp circle in the strong fill, an
 * inverted pencil, and a 2 dp ring in [ringColor] (the surface behind the badge).
 */
@Composable
internal fun BadgeEditMark(
    ringColor: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .offset(x = 3.dp, y = 3.dp)
                .size(BadgeEditMarkSize)
                .clip(CircleShape)
                .background(ringColor)
                .padding(2.dp)
                .clip(CircleShape)
                .background(openCodeColor("text-strong"))
                .semantics { hideFromAccessibility() },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = OpenCodeIcons.Edit,
            contentDescription = null,
            tint = openCodeColor("background-base"),
            modifier = Modifier.size(8.dp),
        )
    }
}

internal val BadgeEditMarkSize = 16.dp
