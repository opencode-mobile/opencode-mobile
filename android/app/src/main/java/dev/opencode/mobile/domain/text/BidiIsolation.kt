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
fun String.bidiIsolated(): String = "\u2068$this\u2069"
