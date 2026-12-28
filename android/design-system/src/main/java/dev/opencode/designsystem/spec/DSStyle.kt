package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable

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
    private val glass: DSGlassFile,
) {
    /** The theme with this id, or the style's first one. */
    fun theme(id: String?): DSColorTheme = themes.firstOrNull { it.id == id } ?: themes.first()

    /**
     * Every setting [componentId] reads, its parent's included, with the value this style gives it. The order is the
     * spec's: style override, the parent's style override, catalogue default, the parent's catalogue default.
     */
    fun settings(componentId: String): List<DSSetting> {
        val lineage = catalog.lineage(componentId)
        val keys = lineage.flatMap { it.style.keys }.distinct()
        return keys.map { key ->
            val declaring = lineage.first { key in it.style }
            val overriding = lineage.firstOrNull { components[it.id]?.containsKey(key) == true }
            val spec = declaring.style.getValue(key)
            DSSetting(
                key = key,
                spec = spec,
                value = overriding?.let { components.getValue(it.id).getValue(key) } ?: spec.default,
                source =
                    when {
                        overriding == null && declaring.id == componentId -> DSSettingSource.CatalogDefault
                        overriding == null -> DSSettingSource.ParentDefault
                        overriding.id == componentId -> DSSettingSource.Style
                        else -> DSSettingSource.ParentStyle
                    },
            )
        }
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
enum class DSSettingSource { Style, ParentStyle, CatalogDefault, ParentDefault }

/** One resolved setting: [value] is a step name or one of the options. */
@Immutable
class DSSetting internal constructor(
    val key: String,
    val spec: DSSettingSpec,
    val value: String,
    val source: DSSettingSource,
)
