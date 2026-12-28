package dev.opencode.designsystem.playground.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.layout.DSPageSection
import dev.opencode.designsystem.components.layout.DSPageSectionGround
import dev.opencode.designsystem.components.layout.DSScreenScaffold
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSSectionHeader
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.playground.ComponentSample
import dev.opencode.designsystem.playground.SettingSection
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSPageSectionLook
import dev.opencode.designsystem.theme.DSTheme

/** Parts of a page with a ground of their own. */
val SectionPages: PageMap =
    mapOf(
        "pageSection" to
            ComponentSample({ true }, extra = { BandedSection() }, settings = { SectionSettings() }) {
                SectionedPage(it.variant("ground"))
            },
    )

/** A section with rows between two parts of a page. */
@Composable
internal fun SectionedPage(
    ground: DSPageSectionGround = DSPageSectionGround.sunken,
    look: DSPageSectionLook? = null,
) = ChromeFrame(height = 380.dp, page = {}) {
    DSScreenScaffold {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg)) {
            DSText("The harbour path is open again after last week.")
            DSPageSection(ground = ground, header = { DSSectionHeader("Before you go") }, look = look) {
                Column {
                    DSListItem("Fill two bottles", leading = DSListItemLeading.icon, leadingIcon = DSGlyph.glass)
                    DSListItem("Check the last ferry", leading = DSListItemLeading.icon, leadingIcon = DSGlyph.clock)
                }
            }
            DSText("Dogs are welcome all year.")
        }
    }
}

@Composable
private fun BandedSection() =
    SettingSection("sectionHeader", "band", hint = "The header of the section.", values = listOf("sunken")) {
        SectionedPage(DSPageSectionGround.surface)
    }

@Composable
private fun SectionSettings() {
    SettingSection("pageSection", "padY", values = listOf("none", "xl")) { SectionedPage() }
    SettingSection("pageSection", "radius", values = listOf("none", "xl")) { SectionedPage() }
    SettingSection("pageSection", "stroke", values = listOf("none", "hairline", "thick")) { SectionedPage() }
}
