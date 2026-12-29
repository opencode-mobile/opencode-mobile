package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.data.DSPictureOverlay
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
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

/** The look brings no colours: they come from what holds the picture, so its sample stands on a Picture Overlay as it does in an app. */
@Composable
private fun OnPicture(content: @Composable () -> Unit) =
    DSPictureOverlay(
        picture = { DSImage(DSSamplePicture.all[1], null, Modifier.fillMaxWidth(), ratio = DSImageRatio.wide) },
        topStart = content,
    )
