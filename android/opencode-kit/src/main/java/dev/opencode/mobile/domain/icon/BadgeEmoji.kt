package dev.opencode.mobile.domain.icon

/**
 * Grapheme clusters for badge glyphs. A small, platform-independent subset of Unicode extended
 * grapheme segmentation (UAX #29): combining marks, variation selectors, emoji modifiers, tags,
 * ZWJ sequences, keycaps, and regional indicator pairs stay in one cluster. Kept in pure Kotlin
 * so JVM tests and every Android version segment emoji the same way.
 */
object BadgeGraphemes {
    fun clusters(text: String): List<String> {
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var previous = -1
        var regionalIndicators = 0
        var offset = 0
        while (offset < text.length) {
            val codePoint = text.codePointAt(offset)
            val joins =
                previous >= 0 &&
                    when {
                        previous == CR && codePoint == LF -> true
                        isExtend(codePoint) -> true
                        previous == ZWJ && isExtendedPictographic(codePoint) -> true
                        isRegionalIndicator(codePoint) && isRegionalIndicator(previous) -> regionalIndicators % 2 == 1
                        else -> false
                    }
            if (!joins && current.isNotEmpty()) {
                result += current.toString()
                current.setLength(0)
                regionalIndicators = 0
            }
            current.appendCodePoint(codePoint)
            if (isRegionalIndicator(codePoint)) regionalIndicators++
            previous = codePoint
            offset += Character.charCount(codePoint)
        }
        if (current.isNotEmpty()) result += current.toString()
        return result
    }

    fun first(text: String): String? = clusters(text).firstOrNull()

    internal fun isExtend(codePoint: Int): Boolean =
        codePoint == ZWJ ||
            codePoint == COMBINING_ENCLOSING_KEYCAP ||
            codePoint in 0xFE00..0xFE0F ||
            codePoint in 0x1F3FB..0x1F3FF ||
            codePoint in 0xE0020..0xE007F ||
            Character.getType(codePoint) in MARK_TYPES

    private val MARK_TYPES =
        setOf(
            Character.NON_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
        )

    internal fun isRegionalIndicator(codePoint: Int): Boolean = codePoint in 0x1F1E6..0x1F1FF

    /** Extended_Pictographic, by its blocks; close enough for one badge glyph. */
    internal fun isExtendedPictographic(codePoint: Int): Boolean =
        when (codePoint) {
            0x00A9, 0x00AE, 0x203C, 0x2049, 0x2122, 0x2139, 0x2328, 0x2388, 0x23CF, 0x24C2,
            0x25B6, 0x25C0, 0x2B50, 0x2B55, 0x3030, 0x303D, 0x3297, 0x3299,
            -> true
            in 0x2194..0x2199, in 0x21A9..0x21AA, in 0x231A..0x231B, in 0x23E9..0x23F3,
            in 0x23F8..0x23FA, in 0x25AA..0x25AB, in 0x25FB..0x25FE, in 0x2600..0x27BF,
            in 0x2934..0x2935, in 0x2B05..0x2B07, in 0x2B1B..0x2B1C, in 0x1FC00..0x1FFFD,
            -> true
            in 0x1F000..0x1FAFF -> !isRegionalIndicator(codePoint) && codePoint !in 0x1F3FB..0x1F3FF
            else -> false
        }

    private const val CR = 0x0D
    private const val LF = 0x0A
    internal const val ZWJ = 0x200D
    internal const val COMBINING_ENCLOSING_KEYCAP = 0x20E3
}

object BadgeEmoji {
    /**
     * True for exactly one grapheme cluster that is an emoji: it holds an Extended_Pictographic
     * scalar, is a regional indicator pair (a flag), or is a keycap sequence.
     */
    fun isSingleEmoji(text: String): Boolean {
        val clusters = BadgeGraphemes.clusters(text)
        return clusters.size == 1 && isEmojiCluster(clusters.single())
    }

    /** The last emoji in [typed], for a field where typing replaces the current emoji. */
    fun lastEmoji(typed: String): String? = BadgeGraphemes.clusters(typed).lastOrNull(::isEmojiCluster)

    private fun isEmojiCluster(cluster: String): Boolean {
        val codePoints = cluster.codePoints().toArray()
        if (codePoints.isEmpty()) return false
        if (codePoints.any(BadgeGraphemes::isExtendedPictographic)) return true
        if (codePoints.size == 2 && codePoints.all(BadgeGraphemes::isRegionalIndicator)) return true
        return isKeycap(codePoints)
    }

    private fun isKeycap(codePoints: IntArray): Boolean {
        val base = codePoints.first()
        val isBase = base in '0'.code..'9'.code || base == '#'.code || base == '*'.code
        if (!isBase || codePoints.last() != BadgeGraphemes.COMBINING_ENCLOSING_KEYCAP) return false
        val middle = codePoints.drop(1).dropLast(1)
        return middle.isEmpty() || middle == listOf(0xFE0F)
    }
}
