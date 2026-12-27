package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.draw.DSForcedState
import dev.opencode.designsystem.draw.DSInteractionState
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.theme.DSTheme

/** The variants and the state one specimen is drawn with, in the catalogue's words. */
class SpecimenProps internal constructor(
    val variants: Map<String, String>,
    val state: String,
) {
    /** The value of the variant [axis] as the component's own enum, whose entries have the catalogue's names. */
    inline fun <reified E : Enum<E>> variant(axis: String): E = enumValueOf(variants.getValue(axis))

    operator fun get(axis: String): String = variants.getValue(axis)

    val enabled: Boolean get() = state != "disabled"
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
    )
}

/** One block per variant, in the catalogue's order, then the component's further examples. */
@Composable
internal fun VariantsSection(
    spec: DSComponentSpec,
    sample: ComponentSample,
    modifier: Modifier = Modifier,
) = PageSection("Variants", modifier) {
    if (spec.variants.isEmpty()) Specimens(listOf("default" to spec.specimenProps(sample)), sample)
    spec.variants.forEach { (axis, values) ->
        Block(axis) { Specimens(values.map { it to spec.specimenProps(sample, axis to it) }, sample) }
    }
    sample.extra?.invoke()
}

/** One specimen per state, in the catalogue's order. */
@Composable
internal fun StatesSection(
    spec: DSComponentSpec,
    sample: ComponentSample,
    modifier: Modifier = Modifier,
) = PageSection("States", modifier) {
    if (spec.states.isEmpty()) DSText("This component has one look.", role = DSTextRole.caption, tone = DSTextTone.muted)
    Specimens(spec.states.map { it to spec.specimenProps(sample, state = it) }, sample)
}

/** Specimens that hug their content flow in rows; a wide one takes a line. */
@Composable
private fun Specimens(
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
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.md)) {
        lines.forEach { line ->
            if (sample.wide(line.first().second)) {
                line.forEach { (name, props) -> WideSpecimen(name) { Drawn(props, sample) } }
            } else {
                SpecimenRow { line.forEach { (name, props) -> Specimen(name) { Drawn(props, sample) } } }
            }
        }
    }
}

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
        DSSurface(level = DSSurfaceLevel.inverse) { Box(Modifier.padding(DSTheme.space.sm)) { drawn() } }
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
    Column(modifier.fillMaxWidth().keptInView(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) {
        DSText(title, role = DSTextRole.heading, isHeading = true)
        content()
    }
}

/** Specimens under a small heading, such as a variant's name. */
@Composable
fun Block(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxWidth().keptInView(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        DSText(title, role = DSTextRole.label, tone = DSTextTone.muted, isHeading = true)
        content()
    }
}
