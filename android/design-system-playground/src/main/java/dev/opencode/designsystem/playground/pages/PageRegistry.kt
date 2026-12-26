package dev.opencode.designsystem.playground.pages

import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.spec.DSComponentSpec

/** Catalogue id to how that component is drawn. The page around it is generated. */
typealias PageMap = Map<String, ComponentSample>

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
fun sampleFor(spec: DSComponentSpec): ComponentSample? = pagesByGroup[spec.group]?.get(spec.id)
