package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonPrimitive

/** `catalog.json`: every component with its variants, states and style settings. */
@Immutable
@Serializable
class DSCatalog(
    val settingTypes: Map<String, List<String>> = emptyMap(),
    /** The role that takes the place of one a theme leaves out. */
    val colorFallback: Map<String, String> = emptyMap(),
    /** The typography role that stands in for one a style leaves out. */
    val textFallback: Map<String, String> = emptyMap(),
    val groups: List<DSCatalogGroup>,
    val components: List<DSComponentSpec>,
) {
    fun component(id: String): DSComponentSpec? = components.firstOrNull { it.id == id }

    fun components(groupId: String): List<DSComponentSpec> = components.filter { it.group == groupId }

    /** The component, then its parent, then its parent's parent. */
    internal fun lineage(id: String): List<DSComponentSpec> =
        generateSequence(component(id)) { spec -> spec.extends?.let(::component) }.toList()
}

@Immutable
@Serializable
class DSCatalogGroup(
    val id: String,
    val title: String,
    val hint: String = "",
)

@Immutable
@Serializable
class DSComponentSpec(
    val id: String,
    val title: String,
    val group: String,
    val wave: Int = 1,
    val extends: String? = null,
    val summary: String = "",
    val variants: Map<String, List<String>> = emptyMap(),
    val states: List<String> = emptyList(),
    val content: List<String> = emptyList(),
    /** The common names of its looks. A style may define any of them, and names of its own. */
    val looks: List<String> = emptyList(),
    val style: Map<String, DSSettingSpec> = emptyMap(),
    /** The controls a style may give a size between two steps, each with its two ends: a step, or a number of units. */
    internal val between: Map<String, List<JsonPrimitive>> = emptyMap(),
)

/** One style setting: a step of the token scale [type], or one of [options]. [needs] are the values of other settings it works with. */
@Immutable
@Serializable
class DSSettingSpec(
    val type: String? = null,
    val options: List<String> = emptyList(),
    val default: String,
    val needs: Map<String, List<String>> = emptyMap(),
    val note: String? = null,
)
