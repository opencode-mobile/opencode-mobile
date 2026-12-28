package dev.opencode.designsystem.playground

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.primitives.DSSamplePicture
import dev.opencode.designsystem.playground.pages.lookSpecimens
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.theme.DSTheme

/** The named looks of a component: what the current style defines and what it does not, then the default and each look drawn. */
@Composable
internal fun LooksRow(spec: DSComponentSpec) {
    val style = DSTheme.style
    val common = spec.looks.ifEmpty { spec.extends?.let { style.catalog.component(it)?.looks }.orEmpty() }
    if (common.isEmpty()) return
    val looks = style.looks(spec.id)
    Fact(
        name = "look",
        value =
            if (looks.isEmpty()) {
                "No looks in this style"
            } else {
                looks.map { (name, sets) -> "$name: " + sets.map { (key, value) -> "$key $value" }.joinToString() }.joinToString("\n")
            },
        below =
            (common - looks.keys)
                .takeIf { it.isNotEmpty() && looks.isNotEmpty() }
                ?.joinToString(prefix = "Not in this style: "),
    )
    val draw = lookSpecimens[spec.id]
    if (looks.isEmpty() || draw == null) return
    val all = looks.values.flatMap { it.keys }.toSet()
    Block("look") {
        WideSpecimen("default") { draw(null, all) }
        looks.forEach { (name, sets) ->
            WideSpecimen(name) { if (name == "onPicture") OnPicture { draw(name, sets.keys) } else draw(name, sets.keys) }
        }
    }
}

@Composable
private fun OnPicture(content: @Composable () -> Unit) =
    Box(Modifier.fillMaxWidth()) {
        Image(DSSamplePicture.all[1], contentDescription = null, Modifier.matchParentSize(), contentScale = ContentScale.Crop)
        Box(Modifier.padding(24.dp)) { content() }
    }
