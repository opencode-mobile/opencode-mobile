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

    /** One specimen block in every style; [id] is a component, or null for the overview block. */
    data class Compare(
        val id: String?,
    ) : PlaygroundPage {
        override val route = if (id == null) COMPARE else "$COMPARE:$id"
    }

    data class Screen(
        val id: String,
    ) : PlaygroundPage {
        override val route = "$SCREEN:$id"
    }

    companion object {
        private const val COMPARE = "compare"
        private const val SCREEN = "screen"

        /** `foundations`, `components`, `screens`, `compare`, `compare:<catalogue id>`, `screen:<id>` or a catalogue id. */
        fun parse(route: String): PlaygroundPage {
            val area = PlaygroundArea.entries.firstOrNull { it.route == route }
            return when {
                area != null -> Area(area)
                route.isEmpty() -> Area(PlaygroundArea.Components)
                route == COMPARE -> Compare(null)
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
)
