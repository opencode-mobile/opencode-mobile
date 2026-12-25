package dev.opencode.designsystem.playground

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.theme.DSTheme

/** Specimens side by side, wrapping when the page is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SpecimenRow(specimens: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.md),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { specimens() }
}

/**
 * A [Block] with [content] once for each value of one setting, whatever the current style picks. The values are the setting's options, or
 * [values] for a token. [with] sets other settings of the component that the one shown needs, such as `thumb`.
 */
@Composable
fun SettingSection(
    component: String,
    key: String,
    hint: String? = null,
    values: List<String>? = null,
    with: Map<String, String> = emptyMap(),
    content: @Composable () -> Unit,
) {
    val style = DSTheme.style
    val shown =
        values ?: style
            .settings(component)
            .first { it.key == key }
            .spec.options
    Block("setting: $key") {
        hint?.let { DSText(it, role = DSTextRole.caption, tone = DSTextTone.muted) }
        shown.forEach { value ->
            Specimen(value, Modifier.fillMaxWidth()) {
                val changed = remember(style, value) { style.withSettings(mapOf(component to with + (key to value))) }
                DSTheme(changed, DSTheme.colorTheme.id, DSTheme.isDark, content)
            }
        }
    }
}

/** One specimen with the variant or state name under it. */
@Composable
fun Specimen(
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.keptInView(), verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        content()
        DSText(name, role = DSTextRole.caption, tone = DSTextTone.subtle)
    }
}

/** A [Specimen] as wide as the page. */
@Composable
fun WideSpecimen(
    name: String,
    content: @Composable () -> Unit,
) = Specimen(name, Modifier.fillMaxWidth(), content)
