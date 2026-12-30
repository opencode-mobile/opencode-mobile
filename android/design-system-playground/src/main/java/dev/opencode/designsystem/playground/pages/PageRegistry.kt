package dev.opencode.designsystem.playground.pages

import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.spec.DSComponentSpec

/** Catalogue id to how that component is drawn. The page around it is generated. */
typealias PageMap = Map<String, ComponentSample>

private val pagesByGroup: Map<String, PageMap> =
    mapOf(
        "primitives" to PrimitivesPages,
        "actions" to ActionsPages + SwipePages,
        "inputs" to InputsPages + EntryPages + RecordPages,
        "lists" to ListsPages + RecordPages,
        "data" to DataPages + RecordPages + ChatPages + PicturePages,
        "feedback" to FeedbackPages + RefreshPages,
        "navigation" to NavigationPages + PathPages + SidePages,
        "overlays" to OverlaysPages + PanelPages,
        "layout" to LayoutPages + SectionPages,
    )

/** Null when nobody has built the component here yet. */
fun sampleFor(spec: DSComponentSpec): ComponentSample? = pagesByGroup[spec.group]?.get(spec.id)
