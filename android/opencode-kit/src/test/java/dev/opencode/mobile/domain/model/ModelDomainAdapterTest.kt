package dev.opencode.mobile.domain.model

import dev.opencode.mobile.data.remote.dto.ConfigProvidersResponseDto
import dev.opencode.mobile.data.remote.dto.V2ModelInfoDto
import dev.opencode.mobile.data.remote.dto.V2ModelVariantDto
import dev.opencode.mobile.data.remote.dto.V2ProviderInfoDto
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

class ModelDomainAdapterTest {
    private val adapter = ModelDomainAdapter()
    private val json = Json { ignoreUnknownKeys = true }

    @Test
    fun toCatalog_mapsProvidersModelsVariantsAndDefault() {
        val raw =
            """
            {
              "providers": [
                {
                  "id": "anthropic",
                  "name": "Anthropic",
                  "models": {
                    "claude-sonnet": {
                      "id": "claude-sonnet",
                      "name": "Claude Sonnet",
                      "status": "active",
                      "variants": {
                        "low": {},
                        "high": {}
                      }
                    },
                    "old": {
                      "id": "old",
                      "name": "Old",
                      "status": "deprecated"
                    }
                  }
                }
              ],
              "default": {
                "anthropic": "claude-sonnet"
              }
            }
            """.trimIndent()

        val catalog = adapter.toCatalog(json.decodeFromString<ConfigProvidersResponseDto>(raw))

        assertEquals(1, catalog.options.size)
        assertEquals("anthropic", catalog.options.single().providerId)
        assertEquals("claude-sonnet", catalog.options.single().modelId)
        assertEquals(listOf("low", "high"), catalog.options.single().variants)
        assertEquals(catalog.options.single(), catalog.serverDefault)
        assertEquals(true, catalog.options.single().supportsImageInput)
        assertEquals(true, catalog.options.single().supportsPdfInput)
    }

    @Test
    fun toCatalog_v2KeepsServerVariantOrder() {
        val catalog =
            adapter.toCatalog(
                providers = listOf(V2ProviderInfoDto(id = "sim")),
                models =
                    listOf(
                        V2ModelInfoDto(
                            id = "scripted",
                            providerId = "sim",
                            variants = listOf("low", "medium", "high").map { V2ModelVariantDto(id = it) },
                        ),
                    ),
            )

        assertEquals(listOf("low", "medium", "high"), catalog.options.single().variants)
    }

    @Test
    fun sortedByEffort_ordersKnownEffortsThenByName() {
        assertEquals(
            listOf("minimal", "low", "medium", "high", "xhigh", "fast", "thinking"),
            ModelVariants.sortedByEffort(listOf("thinking", "high", "low", "fast", "xhigh", "medium", "minimal")),
        )
    }

    @Test
    fun isDefault_treatsServerDefaultAsNoVariantUnlessTheModelNamesIt() {
        assertEquals(true, ModelVariants.isDefault("default", listOf("low", "high")))
        assertEquals(true, ModelVariants.isDefault(null, listOf("low")))
        assertEquals(true, ModelVariants.isDefault("", listOf("low")))
        assertEquals(false, ModelVariants.isDefault("default", listOf("default", "fast")))
        assertEquals(false, ModelVariants.isDefault("max", listOf("low")))
    }

    @Test
    fun toCatalog_mapsInputCapabilities() {
        val raw =
            """
            {
              "providers": [
                {
                  "id": "openai",
                  "name": "OpenAI",
                  "models": {
                    "text-only": {
                      "id": "text-only",
                      "name": "Text Only",
                      "capabilities": {
                        "attachment": false,
                        "input": { "text": true, "image": false, "pdf": false }
                      }
                    },
                    "vision": {
                      "id": "vision",
                      "name": "Vision",
                      "capabilities": {
                        "attachment": true,
                        "input": { "text": true, "image": true, "pdf": false }
                      }
                    }
                  }
                }
              ],
              "default": {}
            }
            """.trimIndent()

        val catalog = adapter.toCatalog(json.decodeFromString<ConfigProvidersResponseDto>(raw))
        val textOnly = catalog.options.first { it.modelId == "text-only" }
        val vision = catalog.options.first { it.modelId == "vision" }

        assertEquals(false, textOnly.canAttach)
        assertEquals(false, textOnly.canAttachPhotos)
        assertEquals(true, vision.canAttach)
        assertEquals(true, vision.canAttachPhotos)
        assertEquals(false, vision.supportsPdfInput)
        assertEquals(true, vision.canAttachFiles)
    }

    @Test
    fun toCatalog_v2DecodesDetailsAndFoldsSpeedVariants() {
        val raw =
            """
            [
              {"id":"gpt-5.5","modelID":"gpt-5.5","providerID":"openai","name":"GPT-5.5","family":"gpt",
               "time":{"released":1700000000000},"cost":[{"input":2.5,"output":10,"cache":{"read":0,"write":0}},
               {"tier":{"type":"context","size":272000},"input":5,"output":20,"cache":{"read":0,"write":0}}],
               "variants":[],"capabilities":{"tools":true,"input":["text","image"],"output":["text"]},
               "status":"active","enabled":true,"limit":{"context":400000,"output":128000}},
              {"id":"gpt-5.5-fast","modelID":"gpt-5.5-fast","providerID":"openai","name":"GPT-5.5 Fast","family":"gpt",
               "time":{"released":1700000000000},"cost":[{"input":5,"output":20,"cache":{"read":0,"write":0}}],
               "experimental":{"speed":{"base":"gpt-5.5","id":"fast","faster":true}},
               "variants":[],"capabilities":{"tools":true,"input":["text"],"output":["text"]},
               "status":"active","enabled":true,"limit":{"context":400000,"output":128000}},
              {"id":"big-pickle","modelID":"big-pickle","providerID":"opencode","name":"Big Pickle (latest)",
               "time":{"released":0},"cost":[{"input":0,"output":0,"cache":{"read":0,"write":0}}],
               "variants":[],"capabilities":{"tools":true,"input":["text"],"output":["text"]},
               "status":"active","enabled":true,"limit":{"context":200000,"output":32000}}
            ]
            """.trimIndent()
        val models = json.decodeFromString<List<V2ModelInfoDto>>(raw)

        val catalog =
            ModelDomainAdapter(nowMs = { 1_700_000_000_000L + 1_000 }).toCatalog(
                providers = listOf(V2ProviderInfoDto(id = "openai", name = "OpenAI"), V2ProviderInfoDto(id = "opencode", name = "OpenCode")),
                models = models,
                defaultModel = models[1],
            )

        assertEquals(listOf("big-pickle", "gpt-5.5"), catalog.options.map { it.modelId })
        val gpt = catalog.options.single { it.modelId == "gpt-5.5" }
        assertEquals("gpt", gpt.family)
        assertEquals(1_700_000_000_000L, gpt.releasedAtEpochMs)
        // The untiered price, not the long-context tier.
        assertEquals(2.5, gpt.inputCostPerMillion)
        assertEquals(10.0, gpt.outputCostPerMillion)
        assertEquals(listOf(ModelSpeed("fast", "gpt-5.5-fast", true, 5.0, 20.0)), gpt.speeds)
        // A fast default points at its standard model.
        assertEquals(gpt, catalog.serverDefault)
        val pickle = catalog.options.single { it.modelId == "big-pickle" }
        assertEquals(true, pickle.isFree)
        assertEquals(true, pickle.isLatest)
        assertEquals("Big Pickle", pickle.modelLabel)
        assertEquals(null, pickle.releasedAtEpochMs)
    }

    @Test
    fun toCatalog_v1DecodesReleaseDateCostAndConfigModel() {
        val raw =
            """
            {"providers":[{"id":"anthropic","name":"Anthropic","models":{
              "sonnet":{"id":"sonnet","name":"Sonnet","family":"claude-sonnet","release_date":"2025-09-29",
                        "cost":{"input":3,"output":15,"cache":{"read":0.3,"write":3.75}}},
              "haiku":{"id":"haiku","name":"Haiku","release_date":""}}}],
             "default":{"anthropic":"sonnet"}}
            """.trimIndent()

        val catalog = adapter.toCatalog(json.decodeFromString<ConfigProvidersResponseDto>(raw), configModel = "anthropic/haiku")

        val sonnet = catalog.options.single { it.modelId == "sonnet" }
        assertEquals("claude-sonnet", sonnet.family)
        assertEquals(1_759_104_000_000L, sonnet.releasedAtEpochMs)
        assertEquals(3.0, sonnet.inputCostPerMillion)
        assertEquals(15.0, sonnet.outputCostPerMillion)
        assertEquals(null, catalog.options.single { it.modelId == "haiku" }.releasedAtEpochMs)
        // The config's model comes before the provider default.
        assertEquals("haiku", catalog.serverDefault?.modelId)
    }
}
