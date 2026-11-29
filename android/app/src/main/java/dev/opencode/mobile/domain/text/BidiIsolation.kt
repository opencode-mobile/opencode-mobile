package dev.opencode.mobile.domain.text

/**
 * Wraps a value inserted into translated text in Unicode first-strong isolates (U+2068 … U+2069),
 * so its own direction can't reorder the text around it.
 *
 * Without them, two Latin names around an arrow in right-to-left text ("build ← plan") are laid
 * out as one left-to-right run and the arrow points the wrong way. Isolated, each name keeps its
 * own direction and the arrow follows the sentence. The marks are invisible and screen readers
 * skip them.
 */
fun String.bidiIsolated(): String = "⁨$this⁩"

/**
 * Marks a value that always reads left to right, such as a path, with left-to-right marks
 * (U+200E) at both ends. In a right-to-left screen "~/projects/app" would otherwise lay out as
 * "projects/app/~"; marked, it reads as written while the label keeps its alignment. Marks, not
 * an isolate: a single-line label cut with an ellipsis drops the closing isolate and Compose then
 * lays the path out right to left again.
 */
fun String.leftToRightIsolated(): String = "\u200E$this\u200E"
