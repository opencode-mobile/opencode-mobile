package dev.opencode.designsystem.playground

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.text
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSLibrary
import dev.opencode.designsystem.spec.DSSetting
import dev.opencode.designsystem.spec.DSSettingSource
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import dev.opencode.designsystem.theme.dsShape
import kotlinx.coroutines.launch

/** The built components by group, under a search field, and the planned ones in a group that starts closed. */
@Composable
fun ComponentsList(
    library: DSLibrary,
    open: (PlaygroundPage) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var plannedShown by rememberSaveable { mutableStateOf(false) }
    val index = remember(library, query) { componentIndex(library.catalog, query) { sampleFor(it) != null } }
    PageColumn {
        DSSearchField(query, { query = it }, "Clear", placeholder = "Search components")
        if (index.groups.isEmpty()) DSText("No components match", tone = DSTextTone.muted)
        index.groups.forEach { (group, components) ->
            key(group.id) {
                DSListGroup(header = group.title) {
                    components.forEach { spec -> row(spec.id) { ComponentRow(spec, open) } }
                }
            }
        }
        if (index.planned.isNotEmpty()) {
            DSListGroup {
                row {
                    DSListItem(
                        title = "Planned",
                        trailing = DSListItemTrailing.badge,
                        trailingContent = {
                            Row(Modifier, Arrangement.spacedBy(DSTheme.space.sm), Alignment.CenterVertically) {
                                DSText(index.planned.size.toString(), tone = DSTextTone.muted)
                                DSIcon(if (plannedShown) DSGlyph.chevronUp else DSGlyph.chevronDown, tone = DSIconTone.muted)
                            }
                        },
                        onClick = { plannedShown = !plannedShown },
                    )
                }
                if (plannedShown) index.planned.forEach { spec -> row(spec.id) { ComponentRow(spec, open) } }
            }
        }
    }
}

@Composable
private fun ComponentRow(
    spec: DSComponentSpec,
    open: (PlaygroundPage) -> Unit,
) = LinkRow(
    title = spec.title,
    summary = spec.summary,
    // Some summaries need a second line.
    lines = DSListItemLines.three,
) { open(PlaygroundPage.Component(spec.id)) }

/** A component's variants, states and settings, with a way to jump between them that stays in view. */
@Composable
fun ComponentPage(
    id: String,
    library: DSLibrary,
    open: (PlaygroundPage) -> Unit,
) {
    val spec = library.catalog.component(id)
    val sample = spec?.let(::sampleFor)
    // Where the row of jumps and the sections start in the page.
    val tops = remember { mutableStateMapOf<String, Int>() }
    var jumpsHeight by remember { mutableIntStateOf(0) }

    fun Modifier.start(name: String) = onPlaced { tops[name] = it.positionInParent().y.toInt() }
    PageColumn {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
            DSText(spec?.title ?: id, role = DSTextRole.title, isHeading = true)
            DSText(spec?.summary ?: "No such component in the catalogue.", tone = DSTextTone.muted)
        }
        when {
            spec == null -> Unit
            sample == null -> Planned(spec)
            else -> {
                Box(Modifier.zIndex(1f).start(JUMPS).onSizeChanged { jumpsHeight = it.height }) {
                    Jumps(tops, jumpsHeight) { open(PlaygroundPage.Compare(id)) }
                }
                VariantsSection(spec, sample, Modifier.start(SECTIONS[0]))
                StatesSection(spec, sample, Modifier.start(SECTIONS[1]))
                PageSection(SECTIONS[2], Modifier.start(SECTIONS[2])) {
                    SettingsTable(spec)
                    sample.settings?.invoke()
                }
            }
        }
    }
}

/** The jumps and Compare. The row moves down with the scroll once it has reached the top, so it stays there. */
@Composable
private fun Jumps(
    tops: Map<String, Int>,
    height: Int,
    onCompare: () -> Unit,
) {
    val scroll = LocalScrollKeeper.current?.scroll ?: return
    val scope = rememberCoroutineScope()
    val motion = DSTheme.motion
    val density = LocalDensity.current
    // The page's room above its first item, and what a section keeps between itself and the row.
    val above = with(density) { DSTheme.space.md.roundToPx() }
    val gap = with(density) { DSTheme.space.md.roundToPx() }

    fun target(name: String) = ((tops[name] ?: 0) + above - height - gap).coerceIn(0, scroll.maxValue)
    val current by remember(tops, height) {
        derivedStateOf {
            when (scroll.value) {
                0 -> 0
                // The last section can be too short to reach the row.
                scroll.maxValue -> SECTIONS.lastIndex
                else -> SECTIONS.indexOfLast { target(it) <= scroll.value }.coerceAtLeast(0)
            }
        }
    }
    val moved = Modifier.graphicsLayer { translationY = (scroll.value - above - (tops[JUMPS] ?: 0)).coerceAtLeast(0).toFloat() }
    DSEdgeToEdge(moved) {
        Row(
            modifier =
                Modifier
                    .background(DSTheme.colors.bg)
                    .padding(vertical = DSTheme.space.sm)
                    .padding(end = DSTheme.space.screen),
            horizontalArrangement = Arrangement.spacedBy(DSTheme.space.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DSChips(
                items = SECTIONS.map { DSChip(it) },
                modifier = Modifier.weight(1f),
                selected = setOf(current),
                onSelectedChange = { picked ->
                    scope.launch { scroll.animateScrollTo(target(SECTIONS[picked.first()]), motion.standardSpec()) }
                },
                accessibilityLabel = "Jump to",
                scrollInset = DSTheme.space.screen,
            )
            DSButton("Compare", onCompare, emphasis = DSButtonEmphasis.secondary, size = DSButtonSize.compact)
        }
    }
}

private val SECTIONS = listOf("Variants", "States", "Settings")
private const val JUMPS = "Jumps"

/** What the catalogue already says about a component nobody has built here yet. */
@Composable
private fun Planned(spec: DSComponentSpec) {
    Section("Planned", "Wave ${spec.wave}. The contract is in the catalogue; the drawing is not built yet.") {
        spec.variants.forEach { (name, values) -> Fact(name, values.joinToString()) }
        if (spec.states.isNotEmpty()) Fact("states", spec.states.joinToString())
        if (spec.content.isNotEmpty()) Fact("content", spec.content.joinToString())
    }
}

/** What the current style sets for the component. */
@Composable
private fun SettingsTable(spec: DSComponentSpec) {
    val style = DSTheme.style
    val settings = style.settings(spec.id)
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm)) {
        if (settings.isEmpty()) DSText("This component has no settings of its own.", role = DSTextRole.caption, tone = DSTextTone.muted)
        settings.forEach { setting -> SettingRow(setting, style) }
        style.renderer(spec.id)?.let { Fact("renderer", it) }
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
