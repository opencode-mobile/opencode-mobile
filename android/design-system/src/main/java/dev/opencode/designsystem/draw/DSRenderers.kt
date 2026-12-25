package dev.opencode.designsystem.draw

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.registerActionsRenderers
import dev.opencode.designsystem.components.data.registerDataRenderers
import dev.opencode.designsystem.components.feedback.registerFeedbackRenderers
import dev.opencode.designsystem.components.inputs.registerInputsRenderers
import dev.opencode.designsystem.components.layout.registerLayoutRenderers
import dev.opencode.designsystem.components.lists.registerListsRenderers
import dev.opencode.designsystem.components.navigation.registerNavigationRenderers
import dev.opencode.designsystem.components.overlays.registerOverlaysRenderers
import dev.opencode.designsystem.components.primitives.registerPrimitivesRenderers
import dev.opencode.designsystem.theme.DSComponentStyle
import java.util.concurrent.ConcurrentHashMap
import kotlin.reflect.KClass

/** Draws one component from its configuration [C]. It must use the modifier it is given. */
internal typealias DSRenderer<C> = @Composable (config: C, modifier: Modifier) -> Unit

/**
 * Custom drawing by renderer key, for looks no setting describes. The library's own renderers are registered in each
 * group's `<Group>Renderers.kt`.
 */
internal object DSRenderers {
    // Typed, because casting a composable lambda itself fails at run time.
    class Entry<C : Any>(
        val config: KClass<C>,
        val draw: DSRenderer<C>,
    )

    val entries = ConcurrentHashMap<String, Entry<*>>()

    init {
        registerPrimitivesRenderers()
        registerActionsRenderers()
        registerInputsRenderers()
        registerListsRenderers()
        registerDataRenderers()
        registerFeedbackRenderers()
        registerNavigationRenderers()
        registerOverlaysRenderers()
        registerLayoutRenderers()
    }

    /** Draws every component whose style says `"renderer": key` and that passes a [C]. */
    inline fun <reified C : Any> register(
        key: String,
        noinline draw: DSRenderer<C>,
    ) {
        entries[key] = Entry(C::class, draw)
    }

    /** The drawing for [key], or null when this build has none for that configuration. */
    fun <C : Any> find(
        key: String?,
        config: C,
    ): DSRenderer<C>? {
        val entry = key?.let(entries::get)?.takeIf { it.config == config::class } ?: return null
        @Suppress("UNCHECKED_CAST")
        return (entry as Entry<C>).draw
    }
}

/** Draws [config] with the renderer the style names, or with [default] when there is none. */
@Composable
internal fun <C : Any> DSRendered(
    style: DSComponentStyle,
    config: C,
    modifier: Modifier = Modifier,
    default: DSRenderer<C>,
) {
    val draw = DSRenderers.find(style.renderer, config) ?: default
    draw(config, modifier)
}
