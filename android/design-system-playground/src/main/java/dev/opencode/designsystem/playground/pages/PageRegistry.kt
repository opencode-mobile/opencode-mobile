package dev.opencode.designsystem.playground.pages

import androidx.compose.runtime.Composable
import dev.opencode.designsystem.spec.DSComponentSpec

/** Catalogue id to the specimens of that component. The page around them is generated. */
typealias PageMap = Map<String, @Composable () -> Unit>

private val pagesByGroup: Map<String, PageMap> =
    mapOf(
        "primitives" to PrimitivesPages,
        "actions" to ActionsPages,
        "inputs" to InputsPages,
        "lists" to ListsPages,
        "data" to DataPages,
        "feedback" to FeedbackPages,
        "navigation" to NavigationPages,
        "overlays" to OverlaysPages,
        "layout" to LayoutPages,
    )

/** Null when nobody has built the component here yet. */
fun specimensFor(spec: DSComponentSpec): (@Composable () -> Unit)? = pagesByGroup[spec.group]?.get(spec.id)
