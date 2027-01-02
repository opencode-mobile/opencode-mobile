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
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.flow.first

/** Specimens side by side on a stage, wrapping when it is narrow. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun SpecimenRow(specimens: @Composable () -> Unit) {
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(32.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        itemVerticalAlignment = Alignment.CenterVertically,
    ) { specimens() }
}

/**
 * A [Block] with [content] once for each value of one setting, whatever the current style picks. The values are the setting's options, or
 * [values] for a token. [with] sets other settings of the component that the one shown needs, such as `thumb`; what the catalogue says
 * that it needs is set already. [overAPage], the [content] brings what is behind the component.
 */
@Composable
internal fun SettingSection(
    component: String,
    key: String,
    hint: String? = null,
    values: List<String>? = null,
    with: Map<String, String> = emptyMap(),
    overAPage: Boolean = false,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.style
    val settings = style.settings(component)
    val spec = settings.first { it.key == key }.spec
    val shown = values ?: DrawnWords.of(component, key, spec.options).ifEmpty { style.catalog.settingTypes[spec.type].orEmpty() }
    val needed = spec.needs.filter { (name, fits) -> settings.first { it.key == name }.value !in fits }.mapValues { it.value.first() }
    Block("setting: $key", hint) {
        shown.forEach { value ->
            // The backdrop follows the setting shown here, not the style around.
            Shows(null) {
                Specimen(value, Modifier.fillMaxWidth()) {
                    val changed = remember(style, value) { style.withSettings(mapOf(component to needed + with + (key to value))) }
                    DSTheme(changed, DSTheme.colorTheme.id, DSTheme.isDark) { OnBackdrop(component.takeUnless { overAPage }, content) }
                }
            }
        }
    }
}

/** One specimen with the variant or state name under it. */
@Composable
internal fun Specimen(
    name: String,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    Column(modifier.keptInView(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        OnBackdrop(content = content)
        ToolText(name, style = ToolType.caption, color = Tool.colors.muted)
    }
}

/** A [Specimen] as wide as the page. */
@Composable
internal fun WideSpecimen(
    name: String,
    content: @Composable () -> Unit,
) = Specimen(name, Modifier.fillMaxWidth(), content)
