package dev.opencode.designsystem.playground

/** The words of settings that Android draws, from the list the library's tests keep. The catalogue can be ahead of it. */
internal object DrawnWords {
    private val words: Map<String, List<String>> by lazy {
        checkNotNull(javaClass.getResource("/drawn-words.txt")) { "drawn-words.txt is not in the app" }
            .readText()
            .lines()
            .filter { ": " in it && !it.startsWith("#") }
            .associate { line -> line.substringBefore(": ") to line.substringAfter(": ").split(" ") }
    }

    /** Those of the catalogue's [options] that are drawn. A setting that is not read at all shows them all, and none does anything. */
    fun of(
        component: String,
        key: String,
        options: List<String>,
    ): List<String> = words["$component.$key"]?.let { drawn -> options.filter { it in drawn } } ?: options
}
