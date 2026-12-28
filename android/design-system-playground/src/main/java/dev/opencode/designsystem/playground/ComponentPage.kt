package dev.opencode.designsystem.playground

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import dev.opencode.designsystem.playground.pages.sampleFor
import dev.opencode.designsystem.playground.tool.TOOL_BUTTON_PAD
import dev.opencode.designsystem.playground.tool.Tool
import dev.opencode.designsystem.playground.tool.ToolButton
import dev.opencode.designsystem.playground.tool.ToolLine
import dev.opencode.designsystem.playground.tool.ToolRow
import dev.opencode.designsystem.playground.tool.ToolScroll
import dev.opencode.designsystem.playground.tool.ToolText
import dev.opencode.designsystem.playground.tool.ToolType
import dev.opencode.designsystem.playground.tool.toolControl
import dev.opencode.designsystem.playground.tool.toolEdge
import dev.opencode.designsystem.playground.tool.toolSides
import dev.opencode.designsystem.spec.DSComponentSpec
import dev.opencode.designsystem.spec.DSSetting
import dev.opencode.designsystem.spec.DSSettingSource
import dev.opencode.designsystem.spec.DSStyle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.launch

/** A component's variants, states and settings, with a way to jump between them that stays in view. */
@Composable
internal fun ComponentPage(
    id: String,
    look: PlaygroundLook,
    scroll: ScrollState,
    open: (PlaygroundPage) -> Unit,
) {
    val catalog = look.library.catalog
    val spec = catalog.component(id)
    val sample = spec?.let(::sampleFor)
    val tabs = remember { SectionPlaces(scroll) }

    CompositionLocalProvider(LocalScrollKeeper provides rememberScrollKeeper(scroll, look.key)) {
        ToolScroll(scroll, hasBar = false, above = { tabs.over }) {
            Column(Modifier.toolSides().padding(top = 16.dp), Arrangement.spacedBy(2.dp)) {
                catalog.groups.firstOrNull { it.id == spec?.group }?.let {
                    ToolText(it.title, style = ToolType.caption, color = Tool.colors.muted)
                }
                ToolText(spec?.title ?: id, style = Tool.pageTitle, isHeading = true)
                ToolText(spec?.summary ?: "No such component in the catalogue.", style = ToolType.body, color = Tool.colors.muted)
            }
            when {
                spec == null -> Unit
                sample == null -> Planned(spec)
                else -> {
                    SectionTabs(tabs) { open(PlaygroundPage.Compare(id)) }
                    VariantsSection(spec, sample, Modifier.starts(tabs, 0))
                    StatesSection(spec, sample, Modifier.starts(tabs, 1))
                    PageSection(SECTIONS[2], Modifier.starts(tabs, 2)) {
                        LooksRow(spec)
                        SettingsTable(spec)
                        sample.settings?.invoke()
                    }
                }
            }
        }
    }
}

/** Where the row of tabs and the sections start in a page. */
@Stable
private class SectionPlaces(
    val scroll: ScrollState,
) {
    private val tops = mutableStateListOf(0, 0, 0)
    var top by mutableIntStateOf(0)
    var height by mutableIntStateOf(0)
    var hasFocus by mutableStateOf(false)

    fun sectionIsAt(
        section: Int,
        top: Int,
    ) {
        tops[section] = top
    }

    /** How far the row has moved down with the scroll once it reached the top, so that it stays there. */
    val moved: Int get() = (scroll.value - top).coerceAtLeast(0)

    /** How much of the page the row lies over. It does not lie over itself. */
    val over: Int get() = if (moved > 0 && !hasFocus) height else 0

    fun target(section: Int): Int = (tops[section] - height).coerceIn(0, scroll.maxValue)

    val current: Int
        get() =
            when (scroll.value) {
                0 -> 0
                // The last section can be too short to reach the row.
                scroll.maxValue -> SECTIONS.lastIndex
                else -> SECTIONS.indices.last { it == 0 || target(it) <= scroll.value }
            }
}

/** Tells [places] where this section starts. */
private fun Modifier.starts(
    places: SectionPlaces,
    section: Int,
): Modifier = onPlaced { places.sectionIsAt(section, it.positionInParent().y.toInt()) }

/** The sections as underlined tabs, and Compare. */
@Composable
private fun SectionTabs(
    places: SectionPlaces,
    onCompare: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val colors = Tool.colors
    val current by remember(places) { derivedStateOf { places.current } }
    Column(
        Modifier
            .zIndex(1f)
            .onPlaced {
                places.top = it.positionInParent().y.toInt()
                places.height = it.size.height
            }.graphicsLayer { translationY = places.moved.toFloat() }
            .onFocusChanged { places.hasFocus = it.hasFocus }
            .background(colors.page)
            .padding(top = 8.dp),
    ) {
        ToolRow(Modifier.fillMaxWidth().padding(horizontal = Tool.margin - TOOL_BUTTON_PAD), gap = 8.dp) {
            Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()).selectableGroup()) {
                SECTIONS.forEachIndexed { index, title ->
                    val isCurrent = index == current
                    val mark = if (isCurrent) colors.text else Color.Transparent
                    Box(
                        Modifier
                            .toolControl(
                                { scope.launch { places.scroll.animateScrollTo(places.target(index)) } },
                                role = Role.Tab,
                                inside = true,
                                semantics = Modifier.semantics { selected = isCurrent },
                            ).padding(horizontal = TOOL_BUTTON_PAD)
                            .drawBehind {
                                val line = 2.dp.toPx()
                                drawRect(mark, Offset(0f, size.height - line), Size(size.width, line))
                            }.heightIn(min = 40.dp)
                            .padding(vertical = 8.dp),
                        Alignment.Center,
                    ) {
                        ToolText(
                            title,
                            style = if (isCurrent) ToolType.strong else ToolType.ui,
                            color = if (isCurrent) colors.text else colors.muted,
                        )
                    }
                }
            }
            ToolButton("Compare", onCompare, color = colors.muted)
        }
        ToolLine()
    }
}

private val SECTIONS = listOf("Variants", "States", "Settings")

/** What the catalogue already says about a component nobody has built here yet. */
@Composable
private fun Planned(spec: DSComponentSpec) =
    PageSection("Planned") {
        val note = "Wave ${spec.wave}. The contract is in the catalogue; the drawing is not built yet."
        ToolText(note, Modifier.toolSides(), ToolType.caption, Tool.colors.muted)
        Column {
            spec.variants.forEach { (name, values) -> Fact(name, values.joinToString()) }
            if (spec.states.isNotEmpty()) Fact("states", spec.states.joinToString())
            if (spec.content.isNotEmpty()) Fact("content", spec.content.joinToString())
        }
    }

private const val REFUSED = "Glass is not readable enough in this theme, so it is drawn solid."

/** What the current style sets for the component. */
@Composable
private fun SettingsTable(spec: DSComponentSpec) {
    val style = DSTheme.style
    val settings = style.settings(spec.id)
    Column {
        if (settings.isEmpty()) {
            ToolText("This component has no settings of its own.", Modifier.toolSides(), ToolType.caption, Tool.colors.muted)
        }
        val refused = style.refusesGlass(spec.id, DSTheme.colorTheme.id, DSTheme.isDark)
        settings.forEach { setting -> SettingRow(setting, style, REFUSED.takeIf { refused && setting.spec.type == "material" }) }
        style.renderer(spec.id)?.let { Fact("renderer", it) }
    }
}

@Composable
private fun SettingRow(
    setting: DSSetting,
    style: DSStyle,
    below: String?,
) {
    val source =
        when (setting.source) {
            DSSettingSource.Look -> "set by the look"
            DSSettingSource.Style -> "set by the style"
            DSSettingSource.ParentStyle -> "set by the style, on the parent"
            DSSettingSource.CatalogDefault -> "default"
            DSSettingSource.ParentDefault -> "the parent's default"
        }
    val color = if (setting.spec.type == "color") DSTheme.colors[setting.value] else null
    Fact(setting.key, setting.value + style.measure(setting), source, below) {
        color?.let {
            val shape = RoundedCornerShape(4.dp)
            Spacer(Modifier.size(16.dp).background(it, shape).toolEdge(shape))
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
