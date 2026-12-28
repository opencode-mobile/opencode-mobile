package dev.opencode.designsystem.theme

import android.util.Log
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.BuildConfig
import dev.opencode.designsystem.spec.DSColors
import dev.opencode.designsystem.spec.DSElevation
import dev.opencode.designsystem.spec.DSLook
import dev.opencode.designsystem.spec.DSScale
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.spec.DSTypeRole

/**
 * One component's settings in the current style, from `DSTheme.component(id)`. Each getter takes the setting's key in
 * `catalog.json`. A key the catalogue does not list, or one read as the wrong type, throws in debug builds; release
 * builds log it and use the scale's first step.
 */
@Immutable
class DSComponentStyle internal constructor(
    val id: String,
    private val style: DSStyle,
    private val colors: DSColors,
    internal val refusesGlass: Boolean = false,
    look: DSLook? = null,
) {
    private val settings = style.settings(id, look?.name).associateBy { it.key }

    /** Key of the custom drawing this style names, for `DSRendered`. */
    val renderer: String? = style.renderer(id)

    init {
        if (style.catalog.component(id) == null) fail("\"$id\" is not in catalog.json")
    }

    fun radius(key: String): Dp = token(key, "radius", style.shape) ?: style.shape.none

    /** [radius] as a Shape. */
    fun shape(key: String): RoundedCornerShape = dsShape(radius(key))

    fun stroke(key: String): Dp = token(key, "stroke", style.stroke) ?: style.stroke.none

    fun elevation(key: String): DSElevation = token(key, "elevation", style.elevation) ?: style.elevation.none

    fun space(key: String): Dp = token(key, "space", style.space) ?: style.space.none

    fun size(key: String): Dp = token(key, "size", style.size) ?: style.size.controlSm

    fun text(key: String): DSTypeRole = token(key, "text", style.type) ?: style.type.body

    /** A colour setting, or an option that is a colour role's name, such as the button's `primaryColor`. */
    fun color(key: String): Color {
        val value = value(key) ?: return colors.text
        return colors[value] ?: fail("$id.$key is \"$value\", which is not a colour role") ?: colors.text
    }

    /** The word an options setting has, for example `outline`. */
    fun option(key: String): String {
        val value = value(key) ?: return ""
        if (settings.getValue(key).spec.type != null) fail("$id.$key is a token, not an option. Read it with its type's getter")
        return value
    }

    /** An options setting whose words are `true` and `false`. */
    fun flag(key: String): Boolean = option(key) == "true"

    /**
     * Whether the `material` setting [key] is `glass` and the settings that it needs have values it works with. One that stands
     * [inPage], as an `inline` Toolbar does, floats over nothing and is solid.
     */
    fun asksForGlass(
        key: String,
        inPage: Boolean = false,
    ): Boolean {
        val asked = value(key) ?: return false
        val spec = settings.getValue(key).spec
        if (spec.type != "material") return fail("$id.$key is ${spec.type ?: "an option"}, not material") ?: false
        return !inPage && asked == "glass" && spec.needs.all { (needed, values) -> value(needed) in values }
    }

    private fun <T : Any> token(
        key: String,
        type: String,
        scale: DSScale<T>,
    ): T? {
        val value = value(key) ?: return null
        val declared = settings.getValue(key).spec.type
        if (declared != type) return fail("$id.$key is ${declared ?: "an option"}, not $type")
        return scale[value] ?: fail("$id.$key is \"$value\", which is not a $type step")
    }

    private fun value(key: String): String? =
        settings[key]?.value ?: fail("$id has no setting \"$key\". It has: ${settings.keys.joinToString()}")

    private fun fail(message: String): Nothing? {
        if (BuildConfig.DEBUG) error("Design system: $message")
        Log.e("DesignSystem", message)
        return null
    }
}

/** Every rounded corner in the library. A radius larger than half the height is a pill. */
fun dsShape(radius: Dp): RoundedCornerShape = RoundedCornerShape(radius)
