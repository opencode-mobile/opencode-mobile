package dev.opencode.mobile.domain.speech

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/** One row of Hugging Face's model search. */
@Serializable
data class HfModelSummary(
    val id: String,
    val tags: List<String> = emptyList(),
)

/** A repository's details with its files' sizes and hashes (`?blobs=true`). */
@Serializable
data class HfModelDetails(
    val id: String,
    /** The revision to pin downloads to. */
    val sha: String? = null,
    /** false, or "auto"/"manual" when the files need a sign-in. */
    val gated: JsonElement? = null,
    val private: Boolean = false,
    val disabled: Boolean = false,
    val tags: List<String> = emptyList(),
    @SerialName("library_name") val libraryName: String? = null,
    val cardData: HfCardData? = null,
    val siblings: List<HfSibling> = emptyList(),
)

@Serializable
data class HfCardData(
    /** A code or a list of codes. */
    val language: JsonElement? = null,
)

@Serializable
data class HfSibling(
    val rfilename: String,
    val size: Long? = null,
    val lfs: HfLfs? = null,
)

@Serializable
data class HfLfs(
    val sha256: String,
    val size: Long,
)

/**
 * Searches Hugging Face for speech models. Sends only the typed query and repository ids: no
 * sign-in, nothing about the person or the phone.
 */
interface SpeechModelSearchClient {
    /** GGUF repositories matching [query], most downloaded first; [author] narrows them to one publisher. */
    suspend fun search(
        query: String,
        author: String? = null,
    ): List<HfModelSummary>

    suspend fun details(repo: String): HfModelDetails
}

/** A Hugging Face model this phone can run, pinned to a revision, file, size and SHA-256. */
data class FoundSpeechModel(
    /** "publisher/name". */
    val repo: String,
    val revision: String,
    val file: String,
    val bytes: Long,
    val sha256: String,
    /** "parakeet" or "whisper". */
    val family: String,
    val languages: List<String>,
) {
    val publisher: String get() = repo.substringBefore('/')

    /** The repository's name made readable: "parakeet-tdt-0.6b-v3-gguf" reads "Parakeet TDT 0.6B v3". */
    val name: String get() = SpeechModelSearchFilter.displayName(repo)

    val trusted: Boolean get() = publisher == SpeechModelCatalogue.TRUSTED_PUBLISHER

    val url: String get() = "https://huggingface.co/$repo/resolve/$revision/${file.split(
        '/',
    ).joinToString("/", transform = ::encodePathSegment)}"

    fun knows(code: String): Boolean = code in languages
}

private fun encodePathSegment(segment: String): String =
    buildString {
        for (byte in segment.encodeToByteArray()) {
            val c = byte.toInt().toChar()
            if (c.isLetterOrDigit() && c.code < 128 || c in "-._~") append(c) else append("%%%02X".format(byte.toInt() and 0xff))
        }
    }

/**
 * Which Hugging Face models run on this phone: a GGUF for transcribe.cpp of the Parakeet or
 * Whisper family, public, with a file of at most 1 GB.
 */
object SpeechModelSearchFilter {
    const val MAX_BYTES = 1_000_000_000L
    private val FAMILIES = listOf("parakeet", "whisper")

    /** Speaker separation and streaming variants share the family tags but not the runtime. */
    private val UNSUPPORTED_TAGS = setOf("diarization", "sortformer", "multitalker", "streaming")
    private val QUANT = Regex("""[-_.](Q[5-8])(_[0-9A-Z_]+)?\.gguf$""", RegexOption.IGNORE_CASE)
    private val REPO = Regex("""[A-Za-z0-9][A-Za-z0-9._-]*/[A-Za-z0-9][A-Za-z0-9._-]*""")

    fun isRepoId(id: String): Boolean = REPO.matches(id)

    private val FORMAT_SUFFIX = Regex("[-_.]gguf$", RegexOption.IGNORE_CASE)

    /** Model-name words written in capitals, as on iOS. */
    private val UPPER_CASE_WORDS = setOf("tdt", "ctc", "eou", "en", "ja", "int8", "ane")

    /**
     * "handy-computer/parakeet-tdt_ctc-110m-gguf" reads "Parakeet TDT CTC 110M": the format suffix goes, words split on
     * "-" and "_", known words in capitals, sizes with a capital unit, versions as "v3", the rest capitalised.
     */
    fun displayName(repo: String): String =
        repo
            .substringAfterLast('/')
            .replace(FORMAT_SUFFIX, "")
            .split('-', '_')
            .filter { it.isNotEmpty() }
            .joinToString(" ") { word ->
                val lower = word.lowercase(Locale.ROOT)
                val head = lower.dropLast(1)
                when {
                    lower in UPPER_CASE_WORDS -> lower.uppercase(Locale.ROOT)
                    lower.length > 1 && lower.last() in "bmk" && head.all { it.isDigit() || it == '.' } ->
                        head + lower.last().uppercaseChar()
                    lower.first() == 'v' && lower.drop(1).all { it.isDigit() } -> lower
                    else -> lower.replaceFirstChar { it.titlecase(Locale.ROOT) }
                }
            }

    /** From the search row alone: worth fetching the details of. */
    fun isCandidate(summary: HfModelSummary): Boolean = isRepoId(summary.id) && runsHere(summary.tags, libraryName = null)

    /** The model this phone can run from [details], or null when it can't. */
    fun compatible(details: HfModelDetails): FoundSpeechModel? {
        if (!isRepoId(details.id) || details.private || details.disabled || isGated(details.gated)) return null
        if (!runsHere(details.tags, details.libraryName)) return null
        val family = FAMILIES.firstOrNull { it in details.tags.map(String::lowercase) } ?: return null
        val revision = details.sha?.takeIf { Regex("[0-9a-f]{40}").matches(it) } ?: return null
        val file = pickFile(details.siblings) ?: return null
        val lfs = file.lfs ?: return null
        return FoundSpeechModel(
            repo = details.id,
            revision = revision,
            file = file.rfilename,
            bytes = lfs.size,
            sha256 = lfs.sha256.lowercase(),
            family = family,
            languages = languagesOf(details, family),
        )
    }

    /** The Q8_0 GGUF, else the smallest from Q5 to Q8, at most [MAX_BYTES] and with a known hash. */
    fun pickFile(siblings: List<HfSibling>): HfSibling? {
        val ggufs =
            siblings.filter { s ->
                val lfs = s.lfs
                s.rfilename.endsWith(".gguf", ignoreCase = true) &&
                    lfs != null &&
                    lfs.size in 1..MAX_BYTES &&
                    Regex("[0-9a-fA-F]{64}").matches(lfs.sha256)
            }
        ggufs.firstOrNull { it.rfilename.endsWith("Q8_0.gguf", ignoreCase = true) }?.let { return it }
        return ggufs.filter { QUANT.containsMatchIn(it.rfilename) }.minByOrNull { it.lfs!!.size }
    }

    /** The card's languages, else the language tags; a Parakeet that lists none is English. */
    fun languagesOf(
        details: HfModelDetails,
        family: String,
    ): List<String> {
        val card =
            when (val language = details.cardData?.language) {
                is JsonArray -> language.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
                is JsonPrimitive -> listOfNotNull(language.contentOrNull)
                else -> emptyList()
            }
        val codes =
            card
                .ifEmpty { details.tags }
                .map(String::lowercase)
                .filter(::isLanguageCode)
                .distinct()
        return codes.ifEmpty { if (family == "parakeet") listOf("en") else emptyList() }
    }

    private fun runsHere(
        tags: List<String>,
        libraryName: String?,
    ): Boolean {
        val lower = tags.map(String::lowercase).toSet()
        val transcribeCpp = "transcribe.cpp" in lower || libraryName == "transcribe.cpp"
        return transcribeCpp && "gguf" in lower && FAMILIES.any { it in lower } && lower.none { it in UNSUPPORTED_TAGS }
    }

    private fun isGated(gated: JsonElement?): Boolean =
        when (gated) {
            null -> false
            is JsonPrimitive -> gated.booleanOrNull ?: (gated.contentOrNull?.let { it != "false" } ?: false)
            else -> true
        }

    private val ISO_LANGUAGES: Set<String> by lazy {
        java.util.Locale
            .getISOLanguages()
            .toSet() + "haw"
    }

    private fun isLanguageCode(code: String): Boolean = code in ISO_LANGUAGES
}

/** A search row: a found model and how it stands against the picker and the spoken language. */
data class SpeechModelSearchRow(
    val model: FoundSpeechModel,
    /** The catalogue model it is, or the found model already registered. */
    val listedId: String?,
    val onPhone: Boolean,
    val knowsSpoken: Boolean,
    /** A catalogue model's name ("Parakeet Ultra"), else the repository's readable name. */
    val title: String = model.name,
) {
    val untested: Boolean get() = !model.trusted
}

/** A header and its rows. */
data class SpeechModelSearchGroup(
    val header: Header,
    val rows: List<SpeechModelSearchRow>,
) {
    sealed interface Header {
        /** "For <language>", before typing. */
        data class ForLanguage(
            val code: String,
        ) : Header

        /** The trusted publisher's own name. */
        data class Publisher(
            val name: String,
        ) : Header

        data object OtherPublishers : Header
    }
}

/** Groups found models as the search sheet shows them. */
object SpeechModelSearchGroups {
    /**
     * Before typing ([query] blank): trusted models that know [spoken] and aren't listed, under
     * "For <language>", else all the trusted ones under the publisher. After typing: the trusted
     * publisher's, then "Other publishers".
     */
    fun of(
        query: String,
        found: List<FoundSpeechModel>,
        choice: SpeechModelChoice,
        listedRepos: Map<String, String>,
    ): List<SpeechModelSearchGroup> {
        val rows =
            found.map { m ->
                val catalogued = listedRepos[m.repo]
                val listedId = catalogued ?: choice.models.firstOrNull { it.custom && it.id == customIdOf(m) }?.id
                SpeechModelSearchRow(
                    m,
                    listedId,
                    onPhone = choice.installed(listedId),
                    knowsSpoken = m.knows(choice.spoken),
                    title = catalogued?.let { choice.model(it)?.name } ?: m.name,
                )
            }
        val trusted = rows.filter { it.model.trusted }
        if (query.isBlank()) {
            val local = trusted.filter { it.listedId == null && it.knowsSpoken }
            if (local.isNotEmpty()) return listOf(SpeechModelSearchGroup(SpeechModelSearchGroup.Header.ForLanguage(choice.spoken), local))
            return listOf(SpeechModelSearchGroup(SpeechModelSearchGroup.Header.Publisher(SpeechModelCatalogue.TRUSTED_PUBLISHER), trusted))
                .filter { it.rows.isNotEmpty() }
        }
        return listOf(
            SpeechModelSearchGroup(SpeechModelSearchGroup.Header.Publisher(SpeechModelCatalogue.TRUSTED_PUBLISHER), trusted),
            SpeechModelSearchGroup(SpeechModelSearchGroup.Header.OtherPublishers, rows.filter { !it.model.trusted }),
        ).filter { it.rows.isNotEmpty() }
    }

    /** The engine's id for a found model: it comes from the file's SHA-256. */
    fun customIdOf(model: FoundSpeechModel): String = "custom-${model.sha256.take(12)}"
}
