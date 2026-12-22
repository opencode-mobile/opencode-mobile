package dev.opencode.mobile.domain.speech

/**
 * The speech models the store app offers on Android, in picker order, from the engine's own list.
 * The engine knows more (the lab's models); only these and found models reach the picker.
 */
object SpeechModelCatalogue {
    const val PARAKEET_110M = "parakeet-110m-q8"
    const val PARAKEET_V2 = "parakeet-v2-q8"
    const val PARAKEET_ULTRA = "parakeet-ultra-q8"
    const val WHISPER_SMALL = "whisper-small-q8"
    const val WHISPER_LARGE_TURBO = "whisper-large-v3-turbo-q8"

    /** The phone's own recogniser: the existing system dictation, never chosen automatically. */
    const val BUILT_IN = "system"

    /** The publisher whose GGUF conversions the app trusts; the catalogue's models are all theirs. */
    const val TRUSTED_PUBLISHER = "handy-computer"

    /** Hugging Face names a publisher in any case, as in a download URL: "Handy-Computer" is the trusted one too. */
    fun isTrusted(publisher: String?): Boolean = publisher.equals(TRUSTED_PUBLISHER, ignoreCase = true)

    /** The 25 European languages of Parakeet's v3 family. */
    val EUROPEAN: Set<String> = "bg hr cs da nl en et fi fr de el hu it lv lt mt pl pt ro ru sk sl es sv uk".split(' ').toSet()

    private class Entry(
        val id: String,
        val name: String,
        val note: SpeechModelNote?,
    )

    private val entries =
        listOf(
            Entry(PARAKEET_110M, "Parakeet 110M", SpeechModelNote.Fastest),
            Entry(PARAKEET_V2, "Parakeet V2", SpeechModelNote.MoreAccurateSlower),
            Entry(PARAKEET_ULTRA, "Parakeet Ultra", null),
            Entry(WHISPER_SMALL, "Whisper Small", SpeechModelNote.WeakerOutsideMajor),
            Entry(WHISPER_LARGE_TURBO, "Whisper Large v3 Turbo", SpeechModelNote.AccurateButSlow),
        )

    /** What the app needs of an engine model, so this stays free of the engine's types. */
    data class EngineEntry(
        val id: String,
        val title: String,
        val bytes: Long,
        val family: String,
        val languages: List<String>,
        val custom: Boolean,
        /** Where it downloads from, for a found model's publisher. */
        val url: String,
    )

    /** The catalogue's models the engine lists, then the found ones, then built-in dictation when the phone has it. */
    fun models(
        engine: List<EngineEntry>,
        builtIn: Boolean,
    ): List<SpeechModel> {
        val byId = engine.associateBy { it.id }
        val listed = entries.mapNotNull { entry -> byId[entry.id]?.let { catalogueModel(entry, it) } }
        val found = engine.filter { it.custom }.map(::foundModel)
        return listed + found + listOfNotNull(builtInModel().takeIf { builtIn })
    }

    fun builtInModel(): SpeechModel =
        SpeechModel(
            id = BUILT_IN,
            name = "",
            bytes = 0,
            languages = null,
            coverage = SpeechModelCoverage.Many,
            note = SpeechModelNote.BuiltIn,
            builtIn = true,
        )

    private fun catalogueModel(
        entry: Entry,
        engine: EngineEntry,
    ): SpeechModel =
        SpeechModel(
            id = entry.id,
            name = entry.name,
            bytes = engine.bytes,
            languages = engine.languages.toSet(),
            coverage = coverageOf(engine.languages, catalogue = true),
            note = entry.note,
            takesLanguageHint = engine.family == "whisper",
        )

    /** A model the app registered from a search; its publisher comes from its download URL. */
    fun foundModel(engine: EngineEntry): SpeechModel {
        val publisher = publisherOf(engine.url)
        val untested = !isTrusted(publisher)
        return SpeechModel(
            id = engine.id,
            name = if (untested && publisher != null) "${engine.title} · $publisher" else engine.title,
            bytes = engine.bytes,
            languages = engine.languages.toSet(),
            coverage = coverageOf(engine.languages, catalogue = false),
            custom = true,
            untested = untested,
            takesLanguageHint = engine.family == "whisper",
        )
    }

    /** Named for one to three languages, European for the v3 set, Many for a catalogue Whisper, else the count. */
    fun coverageOf(
        languages: List<String>,
        catalogue: Boolean,
    ): SpeechModelCoverage =
        when {
            languages.size <= 3 -> SpeechModelCoverage.Named(languages)
            languages.toSet() == EUROPEAN -> SpeechModelCoverage.European
            catalogue -> SpeechModelCoverage.Many
            else -> SpeechModelCoverage.Count(languages.size)
        }

    /** "handy-computer/whisper-small-gguf" from its download URL. */
    fun repoOf(url: String): String? {
        val path = url.removePrefix("https://huggingface.co/").takeIf { it != url } ?: return null
        val parts = path.split('/')
        return if (parts.size >= 2 && parts[0].isNotEmpty() && parts[1].isNotEmpty()) "${parts[0]}/${parts[1]}" else null
    }

    /** The catalogue's repositories and their model ids, so a search result that is one of them picks it. */
    fun catalogueRepos(engine: List<EngineEntry>): Map<String, String> {
        val ids = entries.map { it.id }.toSet()
        return engine.filter { it.id in ids }.mapNotNull { e -> repoOf(e.url)?.let { it to e.id } }.toMap()
    }

    /** "handy-computer" from `https://huggingface.co/handy-computer/<repo>/resolve/…`. */
    fun publisherOf(url: String): String? =
        url
            .removePrefix("https://huggingface.co/")
            .takeIf { it != url }
            ?.substringBefore('/')
            ?.takeIf { it.isNotEmpty() }

    /** Every language some catalogue model hears: what "I speak" offers. */
    fun spokenLanguages(models: List<SpeechModel>): Set<String> = models.filter { !it.builtIn }.flatMap { it.languages.orEmpty() }.toSet()

    /** The device's language when a model hears it, else English. */
    fun defaultSpoken(
        deviceLanguage: String,
        offered: Set<String>,
    ): String = modernCode(deviceLanguage).takeIf { it in offered } ?: "en"

    /** Java's legacy codes for Hebrew, Indonesian and Yiddish as the models list them. */
    private fun modernCode(code: String): String =
        when (val lower = code.lowercase()) {
            "iw" -> "he"
            "in" -> "id"
            "ji" -> "yi"
            else -> lower
        }
}
