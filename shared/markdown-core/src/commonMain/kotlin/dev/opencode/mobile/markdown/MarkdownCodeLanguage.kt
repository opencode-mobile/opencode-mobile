package dev.opencode.mobile.markdown

/** The name a code block shows for its fence's language: `ts` reads "TypeScript". */
object MarkdownCodeLanguage {
    /** A language with no entry shows as the fence wrote it; null when the fence names none. */
    fun displayName(language: String?): String? {
        val written = language?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val key = written.lowercase()
        return if (key in plainText) null else names[key] ?: written
    }

    private val plainText = setOf("text", "txt", "plain", "plaintext")

    private val names =
        buildMap {
            fun name(
                name: String,
                vararg aliases: String,
            ) = aliases.forEach { put(it, name) }

            name("C", "c", "h")
            name("C#", "csharp", "cs", "c#")
            name("C++", "cpp", "c++", "cc", "cxx", "hpp")
            name("CSS", "css")
            name("Dart", "dart")
            name("Diff", "diff", "patch")
            name("Dockerfile", "dockerfile", "docker")
            name("Elixir", "elixir", "ex", "exs")
            name("Go", "go", "golang")
            name("GraphQL", "graphql", "gql")
            name("Haskell", "haskell", "hs")
            name("HTML", "html", "htm")
            name("INI", "ini")
            name("Java", "java")
            name("JavaScript", "javascript", "js", "mjs", "cjs")
            name("JSON", "json", "jsonc", "json5")
            name("JSX", "jsx")
            name("Kotlin", "kotlin", "kt", "kts")
            name("Lua", "lua")
            name("Makefile", "makefile", "make")
            name("Markdown", "markdown", "md")
            name("Objective-C", "objectivec", "objc", "objective-c")
            name("PHP", "php")
            name("PowerShell", "powershell", "ps1", "pwsh")
            name("Python", "python", "py", "python3")
            name("Ruby", "ruby", "rb")
            name("Rust", "rust", "rs")
            name("Scala", "scala")
            name("SCSS", "scss")
            name("Shell", "shell", "sh", "bash", "zsh", "console", "shellscript", "shellsession")
            name("SQL", "sql")
            name("Svelte", "svelte")
            name("Swift", "swift")
            name("TOML", "toml")
            name("TSX", "tsx")
            name("TypeScript", "typescript", "ts", "mts", "cts")
            name("Vue", "vue")
            name("XML", "xml")
            name("YAML", "yaml", "yml")
            name("Zig", "zig")
        }
}
