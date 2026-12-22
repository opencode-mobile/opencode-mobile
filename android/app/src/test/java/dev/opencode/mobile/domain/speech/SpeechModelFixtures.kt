package dev.opencode.mobile.domain.speech

import dev.opencode.voiceengine.ModelFile
import dev.opencode.voiceengine.SpeechModel as EngineModel

/** Example engine models shaped like the bundled catalogue (sizes from models.json, fake hashes). */
object SpeechModelFixtures {
    val WHISPER_LANGUAGES = listOf("en", "de", "fr", "es", "it", "ja", "zh", "ru", "uk", "pl", "nl", "pt", "sv", "fi")

    fun engineModels(): List<EngineModel> =
        listOf(
            engineModel(SpeechModelCatalogue.PARAKEET_110M, "Parakeet 110M · Q8", 135_373_280, "parakeet", listOf("en")),
            engineModel(SpeechModelCatalogue.PARAKEET_V2, "Parakeet V2 · Q8", 729_574_912, "parakeet", listOf("en")),
            engineModel("whisper-base-q8", "Whisper Base · Q8", 84_962_880, "whisper", WHISPER_LANGUAGES),
            engineModel(SpeechModelCatalogue.WHISPER_SMALL, "Whisper Small · Q8", 269_751_136, "whisper", WHISPER_LANGUAGES),
            engineModel(
                SpeechModelCatalogue.PARAKEET_ULTRA,
                "Parakeet Ultra · Q8",
                740_363_168,
                "parakeet",
                SpeechModelCatalogue.EUROPEAN.toList(),
            ),
            engineModel(
                SpeechModelCatalogue.WHISPER_LARGE_TURBO,
                "Whisper Large v3 Turbo · Q8",
                886_381_728,
                "whisper",
                WHISPER_LANGUAGES,
            ),
        )

    fun engineEntries(): List<SpeechModelCatalogue.EngineEntry> = engineModels().map(SpeechModelsStore::entryOf)

    fun engineModel(
        id: String,
        title: String,
        bytes: Long,
        family: String,
        languages: List<String>,
        custom: Boolean = false,
        publisher: String = SpeechModelCatalogue.TRUSTED_PUBLISHER,
    ): EngineModel =
        EngineModel(
            id = id,
            title = title,
            engine = "transcribe.cpp",
            kind = "Q8_0",
            params = 0,
            license = "",
            source = "",
            note = "",
            librispeechWer = null,
            fleursWer = null,
            files =
                listOf(
                    ModelFile(
                        "$id.gguf",
                        "https://huggingface.co/$publisher/$id-gguf/resolve/${"0".repeat(40)}/$id.gguf",
                        bytes,
                        "a".repeat(64),
                    ),
                ),
            family = family,
            languages = languages,
            wifiFirst = true,
            custom = custom,
        )

    fun found(
        id: String,
        languages: Set<String> = setOf("en"),
    ): SpeechModel =
        SpeechModel(
            id = id,
            name = "parakeet-example",
            bytes = 500_000_000,
            languages = languages,
            coverage = SpeechModelCoverage.Named(languages.toList()),
            custom = true,
        )
}
