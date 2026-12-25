package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.pages.specimensFor
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSSetting
import dev.opencode.designsystem.spec.DSSettingSource
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape

/** Every catalogue component by group; the ones without specimens say so. */
@Composable
fun ComponentsList(
    library: DSLibrary,
    open: (PlaygroundPage) -> Unit,
) {
    PageColumn {
        DSListGroup {
            row {
                LinkRow("Compare styles", "One block of components in every style, side by side") {
                    open(PlaygroundPage.Compare(null))
                }
            }
        }
        library.catalog.groups.forEach { group ->
            DSListGroup(header = group.title, footer = group.hint) {
                library.catalog.components(group.id).forEach { spec ->
                    row(spec.id) {
                        LinkRow(
                            title = spec.title,
                            summary = spec.summary,
                            trailing = "Planned".takeIf { specimensFor(spec) == null },
                            // Some summaries need a second line.
                            lines = DSListItemLines.three,
                        ) { open(PlaygroundPage.Component(spec.id)) }
                    }
                }
            }
        }
    }
}

/** A component's specimens, then what the catalogue and the current style say about it. */
@Composable
fun ComponentPage(
    id: String,
    library: DSLibrary,
    open: (PlaygroundPage) -> Unit,
) {
    val spec = library.catalog.component(id)
    PageColumn {
        if (spec == null) {
            DSText("No component \"$id\" in the catalogue.")
            return@PageColumn
        }
        DSText(spec.summary, tone = DSTextTone.muted)
        val specimens = specimensFor(spec)
        if (specimens == null) {
            Planned(spec)
        } else {
            specimens()
            DSButton(
                label = "Compare in every style",
                onClick = { open(PlaygroundPage.Compare(id)) },
                emphasis = DSButtonEmphasis.secondary,
                size = DSButtonSize.compact,
            )
        }
        SettingsTable(spec)
    }
}

/** What the catalogue already says about a component nobody has built here yet. */
@Composable
fun Planned(spec: DSComponentSpec) {
    Section("Planned", "Wave ${spec.wave}. The contract is in the catalogue; the drawing is not built yet.") {
        spec.variants.forEach { (name, values) -> Fact(name, values.joinToString()) }
        if (spec.states.isNotEmpty()) Fact("states", spec.states.joinToString())
        if (spec.content.isNotEmpty()) Fact("content", spec.content.joinToString())
    }
}

@Composable
private fun SettingsTable(spec: DSComponentSpec) {
    val style = DSTheme.style
    val settings = style.settings(spec.id)
    val renderer = style.renderer(spec.id)
    Section("Settings", "Read from the catalogue and the ${style.name} style.") {
        if (settings.isEmpty()) DSText("This component has no settings of its own.", role = DSTextRole.caption, tone = DSTextTone.muted)
        settings.forEach { setting -> SettingRow(setting, style) }
        renderer?.let { Fact("renderer", it) }
    }
}

@Composable
private fun SettingRow(
    setting: DSSetting,
    style: DSStyle,
) {
    val source =
        when (setting.source) {
            DSSettingSource.Style -> "set by the style"
            DSSettingSource.ParentStyle -> "set by the style, on the parent"
            DSSettingSource.CatalogDefault -> "default"
            DSSettingSource.ParentDefault -> "the parent's default"
        }
    val color = if (setting.spec.type == "color") DSTheme.colors[setting.value] else null
    Fact(setting.key, setting.value + style.measure(setting), source) {
        color?.let {
            Row(
                Modifier
                    .size(DSTheme.size.iconMd)
                    .background(it, dsShape(DSTheme.shape.xs))
                    .border(DSTheme.stroke.hairline, DSTheme.colors.border, dsShape(DSTheme.shape.xs)),
            ) {}
        }
    }
}

/** The number behind a token step, such as ` · 8`. */
private fun DSStyle.measure(setting: DSSetting): String {
    val number =
        when (setting.spec.type) {
            "radius" -> shape[setting.value]?.value
            "stroke" -> stroke[setting.value]?.value
            "space" -> space[setting.value]?.value
            "size" -> size[setting.value]?.value
            "text" -> type[setting.value]?.text?.fontSize?.value
            else -> null
        } ?: return ""
    return " · " + number.toString().removeSuffix(".0")
}

/** A name on the left and its value on the right. */
@Composable
fun Fact(
    name: String,
    value: String,
    note: String? = null,
    leading: @Composable () -> Unit = {},
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = DSTheme.space.xxs),
        horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        DSText(name, Modifier.weight(1f), role = DSTextRole.code, tone = DSTextTone.muted)
        leading()
        Column(Modifier.weight(1.4f)) {
            DSText(value, role = DSTextRole.code)
            note?.let { DSText(it, role = DSTextRole.caption, tone = DSTextTone.subtle) }
        }
    }
}
