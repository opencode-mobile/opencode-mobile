package dev.opencode.mobile.theme

/**
 * Semantic accent for server and project badges. The order is part of the badge color contract
 * shared with iOS: a key's hash slot indexes this list. [id] is the persisted name.
 */
enum class LetterAccent(
    val id: String,
) {
    Red("red"),
    Amber("amber"),
    Lime("lime"),
    Green("green"),
    Cyan("cyan"),
    Blue("blue"),
    Violet("violet"),
    Rose("rose"),
    ;

    companion object {
        /** The accent stored as [id]; null for an unknown or retired id. */
        fun fromId(id: String?): LetterAccent? = entries.firstOrNull { it.id == id }
    }
}
