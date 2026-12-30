package dev.opencode.designsystem.playground

import dev.opencode.designsystem.playground.tool.BubblePlace

/** Where the playground is. [route] is the `page` launch extra that opens it. */
sealed interface PlaygroundPage {
    val route: String

    data class Area(
        val area: PlaygroundArea,
    ) : PlaygroundPage {
        override val route = area.route
    }

    data class Component(
        val id: String,
    ) : PlaygroundPage {
        override val route = id
    }

    /** Compare, opened on the component [id]. The area by itself opens on the overview. */
    data class Compare(
        val id: String,
    ) : PlaygroundPage {
        override val route = "$COMPARE:$id"
    }

    /** Screens, opened on the group of the style [id], or on `generic`. The area by itself opens on the group it showed last. */
    data class ScreensOf(
        val id: String,
    ) : PlaygroundPage {
        override val route = "$SCREENS:$id"
    }

    /** A sample screen by itself; one with overlays takes the one to open after another colon. */
    data class Screen(
        val id: String,
    ) : PlaygroundPage {
        override val route = "$SCREEN:$id"
    }

    companion object {
        private const val COMPARE = "compare"
        private const val SCREEN = "screen"
        private const val SCREENS = "screens"

        /**
         * `foundations`, `components`, `screens`, `screens:<group>`, `compare`, `compare:<catalogue id>`, `screen:<id>` or a catalogue
         * id.
         */
        fun parse(route: String): PlaygroundPage {
            val area = PlaygroundArea.entries.firstOrNull { it.route == route }
            return when {
                area != null -> Area(area)
                route.isEmpty() -> Area(PlaygroundArea.Components)
                route.startsWith("$SCREENS:") -> ScreensOf(route.substringAfter(':'))
                route.startsWith("$COMPARE:") -> Compare(route.substringAfter(':'))
                route.startsWith("$SCREEN:") -> Screen(route.substringAfter(':'))
                else -> Component(route)
            }
        }
    }
}

enum class PlaygroundArea(
    val route: String,
    val title: String,
) {
    Foundations("foundations", "Foundations"),
    Components("components", "Components"),
    Screens("screens", "Screens"),
    Compare("compare", "Compare"),
}

enum class PlaygroundMode(
    val id: String,
    val title: String,
) {
    Light("light", "Light"),
    Dark("dark", "Dark"),
    System("system", "System"),
}

/** What the launch extras asked for. */
internal class PlaygroundStart(
    val styleId: String,
    val themeId: String?,
    val mode: PlaygroundMode,
    val page: String,
    /** Shows a sample screen without the playground's own controls, for captures. */
    val bare: Boolean = false,
    /** The group of sample screens to show, and the themes the styles were last shown in. */
    val group: String = GENERIC,
    val themes: ThemeMemory = ThemeMemory(),
    /** Where the bubble with the controls of a sample screen was left. */
    val bubble: BubblePlace = BubblePlace(),
)
