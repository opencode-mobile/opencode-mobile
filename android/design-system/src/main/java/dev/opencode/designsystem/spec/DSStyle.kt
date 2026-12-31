package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.float

/** One look: a style file, plus the catalogue and icons it draws with. Load it with [DSLibrary]. */
@Immutable
class DSStyle internal constructor(
    val id: String,
    val name: String,
    val blurb: String,
    val themes: List<DSColorTheme>,
    val type: DSTypography,
    val shape: DSShapes,
    val space: DSSpacing,
    val size: DSSizes,
    val stroke: DSStrokes,
    val iconStrokeWidth: Float,
    val elevation: DSElevations,
    val motion: DSMotion,
    val state: DSStateStyle,
    val catalog: DSCatalog,
    internal val icons: Map<String, DSIconSpec>,
    private val components: Map<String, Map<String, String>>,
    private val looks: Map<String, Map<String, Map<String, String>>>,
    private val between: Map<String, Map<String, JsonElement>>,
    private val moves: Map<String, Map<String, DSMove>>,
    private val tint: Map<String, Map<String, Float>>,
    private val glass: DSGlassFile,
) {
    /** How strong the colour of [tone] is in a `fill: tint` of [componentId], from 0 to 1. */
    internal fun tint(
        componentId: String,
        tone: String,
    ): Float = tint[componentId]?.get(tone) ?: USUAL_TINT

    /** How [what] of [componentId] moves in this style, or null when it takes the times of `motion`. */
    internal fun move(
        componentId: String,
        what: String,
    ): DSMove? = moves[componentId]?.get(what)

    /** The theme with this id, or the style's first one. */
    fun theme(id: String?): DSColorTheme = themes.firstOrNull { it.id == id } ?: themes.first()

    /**
     * Every setting [componentId] reads, its parent's included, with the value this style gives it. The order is the
     * spec's: the [look] when the style defines it, the parent's look of that name, style override, the parent's style override,
     * catalogue default, the parent's catalogue default.
     */
    fun settings(
        componentId: String,
        look: String? = null,
    ): List<DSSetting> {
        val lineage = catalog.lineage(componentId)
        val keys = lineage.flatMap { it.style.keys }.distinct()
        val changed = look?.let { looks(componentId)[it] }.orEmpty()
        return keys.map { key ->
            val declaring = lineage.first { key in it.style }
            val overriding = lineage.firstOrNull { components[it.id]?.containsKey(key) == true }
            val spec = declaring.style.getValue(key)
            DSSetting(
                key = key,
                spec = spec,
                value = changed[key] ?: overriding?.let { components.getValue(it.id).getValue(key) } ?: spec.default,
                source =
                    when {
                        key in changed -> DSSettingSource.Look
                        overriding == null && declaring.id == componentId -> DSSettingSource.CatalogDefault
                        overriding == null -> DSSettingSource.ParentDefault
                        overriding.id == componentId -> DSSettingSource.Style
                        else -> DSSettingSource.ParentStyle
                    },
            )
        }
    }

    /**
     * The looks this style defines for [componentId], its parent's included, with the settings each changes: the common names in the
     * catalogue's order, then the style's own.
     */
    fun looks(componentId: String): Map<String, Map<String, String>> {
        val lineage = catalog.lineage(componentId)
        val named = lineage.map { looks[it.id].orEmpty() }
        val common = lineage.flatMap { it.looks }.distinct()
        val names = named.flatMap { it.keys }.distinct()
        // What the component says itself comes over what its parent does.
        return (common.filter { it in names } + (names - common.toSet()))
            .associateWith { name -> named.asReversed().fold(emptyMap()) { all, looks -> all + looks[name].orEmpty() } }
    }

    /**
     * The size between two steps that this style gives the control [key] of [componentId], in units, or null when it gives none. That of
     * the [look] comes first. It is not inherited.
     */
    fun between(
        componentId: String,
        key: String,
        look: String? = null,
    ): Float? {
        val sizes = between[componentId].orEmpty()
        val own = look?.takeIf { it in looks(componentId) }?.let { sizes[it] as? JsonObject }
        return ((own?.get(key) ?: sizes[key]) as? JsonPrimitive)?.float
    }

    /** This style with some component settings changed, by component id and key. For galleries and tests, not for app code. */
    fun withSettings(changes: Map<String, Map<String, String>>): DSStyle =
        DSStyle(
            id = id,
            name = name,
            blurb = blurb,
            themes = themes,
            type = type,
            shape = shape,
            space = space,
            size = size,
            stroke = stroke,
            iconStrokeWidth = iconStrokeWidth,
            elevation = elevation,
            motion = motion,
            state = state,
            catalog = catalog,
            icons = icons,
            components = components + changes.mapValues { (component, settings) -> components[component].orEmpty() + settings },
            looks = looks,
            between = between,
            moves = moves,
            tint = tint,
            glass = glass,
        )

    /** Whether glass cannot be read here on [componentId], whatever the style asks for, so that it is drawn solid. */
    fun refusesGlass(
        componentId: String,
        themeId: String,
        dark: Boolean,
    ): Boolean = glass.refuses(id, themeId, dark, componentId)

    /** The custom drawing this style names for the component. Not inherited: a renderer draws one configuration. */
    fun renderer(componentId: String): String? = components[componentId]?.get(RENDERER)

    private companion object {
        const val RENDERER = "renderer"
    }
}

/** A colour set inside a style. */
@Immutable
class DSColorTheme internal constructor(
    val id: String,
    val name: String,
    val light: DSColors,
    val dark: DSColors,
) {
    fun colors(dark: Boolean): DSColors = if (dark) this.dark else light
}

/** Where a resolved setting's value came from, in the order they are tried. */
enum class DSSettingSource { Look, Style, ParentStyle, CatalogDefault, ParentDefault }

/** One resolved setting: [value] is a step name or one of the options. */
@Immutable
class DSSetting internal constructor(
    val key: String,
    val spec: DSSettingSpec,
    val value: String,
    val source: DSSettingSource,
)

/** A `fill: tint` where the style names no strength. */
private const val USUAL_TINT = 0.12f
