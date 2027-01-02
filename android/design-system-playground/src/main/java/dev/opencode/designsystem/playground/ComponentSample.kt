package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.playground.screens.Picture
import dev.opencode.designsystem.playground.tool.LocalOnStage
import dev.opencode.designsystem.playground.tool.Stage
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSComponentSpec
import kotlinx.coroutines.flow.first

/** The variants and the state one specimen is drawn with, in the catalogue's words. */
class SpecimenProps internal constructor(
    val variants: Map<String, String>,
    val state: String,
    /** The variant that this specimen is an example of, when it is one. */
    private val axis: String? = null,
) {
    /**
     * The value of the variant [axis] as the component's own enum, whose entries have the catalogue's names. The catalogue can be ahead of
     * Android, and what has no entry yet is drawn as the first one.
     */
    inline fun <reified E : Enum<E>> variant(axis: String): E {
        val value = variants.getValue(axis)
        val entries = enumValues<E>()
        return entries.firstOrNull { it.name == value } ?: entries.first()
    }

    operator fun get(axis: String): String = variants.getValue(axis)

    val enabled: Boolean get() = state != "disabled"

    /** Whether these specimens show how far a wash goes, which needs one. */
    val washed: Boolean get() = axis == "washReach"

    /** A dot for the specimens that show where a badge goes, and none for the others. */
    val badge: (@Composable () -> Unit)?
        get() = if (axis == "badgePlace") ({ DSBadge(accessibilityLabel = "New") }) else null
}

/**
 * How the playground draws one component. The page around it comes from the catalogue: a specimen per value of each variant,
 * then one per state.
 *
 * [wide] specimens fill the page and take a line of their own. [state] is the state everything else is drawn in, when it is
 * not the catalogue's first. The framework holds the `pressed` and `focused` states; with [holdsStates] the component's
 * specimen does that itself, for one item of a group. [extra] is a component's further examples, in [Block]s, and
 * [settings] its specimens of single settings.
 */
class ComponentSample(
    val wide: (SpecimenProps) -> Boolean = { false },
    val state: String? = null,
    val holdsStates: Boolean = false,
    val extra: (@Composable () -> Unit)? = null,
    val settings: (@Composable () -> Unit)? = null,
    val draw: @Composable (SpecimenProps) -> Unit,
)

/** What everything a caption does not name is: the first value of each variant, and the first state or the sample's own. */
internal fun DSComponentSpec.specimenProps(
    sample: ComponentSample,
    change: Pair<String, String>? = null,
    state: String? = null,
): SpecimenProps {
    val variants = variants.mapValues { it.value.first() }
    return SpecimenProps(
        variants = if (change == null) variants else variants + change,
        state = state ?: sample.state ?: states.firstOrNull() ?: "enabled",
        axis = change?.first,
    )
}

/** One block per variant, in the catalogue's order, then the component's further examples. */
@Composable
internal fun VariantsSection(
    spec: DSComponentSpec,
    sample: ComponentSample,
    modifier: Modifier = Modifier,
) = PageSection("Variants", modifier) {
    if (spec.variants.isEmpty()) Stage { Specimens(spec, listOf("default" to spec.specimenProps(sample)), sample) }
    spec.variants.forEach { (axis, values) ->
        Block(axis) { Specimens(spec, values.map { it to spec.specimenProps(sample, axis to it) }, sample) }
    }
    Shows(spec.id) { sample.extra?.invoke() }
}

/** One specimen per state, in the catalogue's order. */
@Composable
internal fun StatesSection(
    spec: DSComponentSpec,
    sample: ComponentSample,
    modifier: Modifier = Modifier,
) = PageSection("States", modifier) {
    if (spec.states.isEmpty()) {
        ToolText("This component has one look.", Modifier.toolSides(), ToolType.caption, Tool.colors.muted)
    } else {
        Stage { Specimens(spec, spec.states.map { it to spec.specimenProps(sample, state = it) }, sample) }
    }
}

/** Specimens that hug their content flow in rows; a wide one takes a line. */
@Composable
private fun Specimens(
    spec: DSComponentSpec,
    specimens: List<Pair<String, SpecimenProps>>,
    sample: ComponentSample,
) {
    val lines = mutableListOf<MutableList<Pair<String, SpecimenProps>>>()
    var hugged = false
    specimens.forEach { specimen ->
        val wide = sample.wide(specimen.second)
        if (hugged && !wide) lines.last() += specimen else lines += mutableListOf(specimen)
        hugged = !wide
    }
    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
        lines.forEach { line ->
            if (sample.wide(line.first().second)) {
                line.forEach { (name, props) -> Shows(spec.floating(props)) { WideSpecimen(name) { Drawn(props, sample) } } }
            } else {
                SpecimenRow { line.forEach { (name, props) -> Shows(spec.floating(props)) { Specimen(name) { Drawn(props, sample) } } } }
            }
        }
    }
}

/** The component's id, unless it stands in the page here and does not float over it. */
private fun DSComponentSpec.floating(props: SpecimenProps): String? = id.takeIf { props.variants["placement"] != "inline" }

@Composable
private fun Drawn(
    props: SpecimenProps,
    sample: ComponentSample,
) {
    val held = DSInteractionState.entries.firstOrNull { it.name == props.state } ?: DSInteractionState.enabled
    val drawn: @Composable () -> Unit = {
        Picture(props.state) {
            if (held == DSInteractionState.enabled || sample.holdsStates) {
                sample.draw(props)
            } else {
                DSForcedState(held) { sample.draw(props) }
            }
        }
    }
    if (props.variants["tone"] == "inverse") {
        DSSurface(level = DSSurfaceLevel.inverse) { drawn() }
    } else {
        drawn()
    }
}

/** One of the page's sections. */
@Composable
internal fun PageSection(
    title: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(
        modifier.fillMaxWidth().keptInView().padding(top = if (LocalOnStage.current) 0.dp else 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ToolText(title, Modifier.toolSides(), ToolType.heading, isHeading = true)
        content()
    }
}

/** Specimens on a stage of their own under a small heading, such as a variant's name. */
@Composable
internal fun Block(
    title: String,
    hint: String? = null,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().keptInView().padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Column(Modifier.toolSides()) {
            ToolText(title, style = ToolType.code, color = Tool.colors.faint, isHeading = true)
            hint?.let { ToolText(it, style = ToolType.caption, color = Tool.colors.muted) }
        }
        Stage { content() }
    }
}
