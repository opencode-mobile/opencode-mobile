package dev.opencode.designsystem.playground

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

    /** A sample screen in every style. */
    data class CompareScreen(
        val id: String,
    ) : PlaygroundPage {
        override val route = "$COMPARE:$SCREEN:$id"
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

        /**
         * `foundations`, `components`, `screens`, `compare`, `compare:<catalogue id>`, `compare:screen:<id>`,
         * `screen:<id>` or a catalogue id.
         */
        fun parse(route: String): PlaygroundPage {
            val area = PlaygroundArea.entries.firstOrNull { it.route == route }
            return when {
                area != null -> Area(area)
                route.isEmpty() -> Area(PlaygroundArea.Components)
                route.startsWith("$COMPARE:$SCREEN:") -> CompareScreen(route.substringAfterLast(':'))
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
class PlaygroundStart(
    val styleId: String,
    val themeId: String?,
    val mode: PlaygroundMode,
    val page: String,
    /** Shows a sample screen without the playground's own controls, for captures. */
    val bare: Boolean = false,
)
