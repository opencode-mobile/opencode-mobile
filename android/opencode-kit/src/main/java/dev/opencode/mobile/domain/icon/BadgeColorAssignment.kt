package dev.opencode.mobile.domain.icon

import dev.opencode.mobile.theme.LetterAccent

/** One item of a badge scope, in display order; [picked] is the user's color, if any. */
data class BadgeColorItem(
    val key: String,
    val picked: LetterAccent? = null,
)

/** Every item's color, and the automatic colors to store for next time. */
data class BadgeColorResolution(
    val colors: Map<String, LetterAccent>,
    val nextStored: Map<String, String>,
) {
    /** How many items resolve to each accent. */
    fun usage(): Map<LetterAccent, Int> = colors.values.groupingBy { it }.eachCount()

    companion object {
        val Empty = BadgeColorResolution(emptyMap(), emptyMap())
    }
}

/**
 * Automatic badge colors for one scope (the saved servers, or one server's projects), shared
 * with iOS. Picked colors count as used, stored colors stay put, and a new item starts at its
 * hash slot and moves forward to the least-used accent.
 */
object BadgeColorAssignment {
    private val palette = LetterAccent.entries

    /** djb2 over the UTF-8 bytes as unsigned values, in wrapping 32-bit arithmetic. */
    fun hash(key: String): UInt {
        var h = 5381u
        for (byte in key.encodeToByteArray()) {
            h = h * 33u + byte.toUByte().toUInt()
        }
        return h
    }

    /** The key's starting accent index. */
    fun slot(key: String): Int = (hash(key) % palette.size.toUInt()).toInt()

    fun resolve(
        items: List<BadgeColorItem>,
        stored: Map<String, String>,
    ): BadgeColorResolution {
        val use = IntArray(palette.size)
        val colors = LinkedHashMap<String, LetterAccent>()
        items.forEach { item ->
            val picked = item.picked ?: return@forEach
            if (colors.containsKey(item.key)) return@forEach
            colors[item.key] = picked
            use[picked.ordinal]++
        }
        items.forEach { item ->
            if (colors.containsKey(item.key)) return@forEach
            val kept = LetterAccent.fromId(stored[item.key]) ?: return@forEach
            colors[item.key] = kept
            use[kept.ordinal]++
        }
        items.forEach { item ->
            if (colors.containsKey(item.key)) return@forEach
            val accent = leastUsedFrom(slot(item.key), use)
            colors[item.key] = accent
            use[accent.ordinal]++
        }
        val nextStored = LinkedHashMap<String, String>()
        items.forEach { item ->
            if (item.picked == null) {
                colors[item.key]?.let { nextStored[item.key] = it.id }
            } else {
                stored[item.key]?.let { nextStored[item.key] = it }
            }
        }
        return BadgeColorResolution(colors = colors, nextStored = nextStored)
    }

    /**
     * The accent a key outside the scope would get next to the scope's [usage], without storing
     * it: a badge for a path that is not an added project, or a scope that has not loaded.
     */
    fun provisional(
        key: String,
        usage: Map<LetterAccent, Int>,
    ): LetterAccent {
        val use = IntArray(palette.size) { usage[palette[it]] ?: 0 }
        return leastUsedFrom(slot(key), use)
    }

    private fun leastUsedFrom(
        start: Int,
        use: IntArray,
    ): LetterAccent {
        val min = use.min()
        for (step in palette.indices) {
            val index = (start + step) % palette.size
            if (use[index] == min) return palette[index]
        }
        return palette[start]
    }
}
