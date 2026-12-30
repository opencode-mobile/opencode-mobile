package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselHeights
import dev.opencode.designsystem.components.data.DSCarouselKind
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTone
import dev.opencode.designsystem.components.lists.DSListItemToneOf
import dev.opencode.designsystem.components.navigation.DSPageHeader
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarContent
import dev.opencode.designsystem.components.primitives.DSAvatarGroup
import dev.opencode.designsystem.components.primitives.DSAvatarGroupItem
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSAvatarLook
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.theme.DSTheme

/** The page about the person, made for Trade Republic in dark. */
@Composable
internal fun RefTradeRepublicProfileScreen() =
    SampleScaffold(floatingBar = { ShareActions() }) {
        Groups {
            ShareNews()
            SharePages(selected = null)
            DSPageHeader("Odile Marsh", eyebrow = "Just you")
            DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                DSCarousel(
                    pages =
                        listOf<@Composable () -> Unit>(
                            { SmallCard("Rowing with") { RowingWith() } },
                            { SmallCard("Next supper") { DSText("Pea soup", role = DSTextRole.bodyStrong) } },
                            { SmallCard("Postcards") { Mark(DSGlyph.mail, DSAvatarLook.quiet) } },
                        ),
                    kind = DSCarouselKind.peek,
                    itemWidth = grown(128),
                    accessibilityLabel = "Yours",
                    heights = DSCarouselHeights.equal,
                    itemHeight = 103.dp,
                )
            }
            Part("In the back room") {
                DSListGroup {
                    row { Service(DSGlyph.phone, "Harbour desk", "Odd questions welcome", leads = true) }
                    row { Service(DSGlyph.file, "Recipes", "Soup, bread and one cake") }
                    row { Service(DSGlyph.folder, "Old maps", "Drawn before the bridge") }
                    row { Service(DSGlyph.settings, "Workshop", "Clamps, glue and string") }
                }
            }
        }
    }

@Composable
private fun SmallCard(
    label: String,
    content: @Composable () -> Unit,
) = DSCard(look = DSCardLook.quiet) {
    Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.xs)) {
        DSText(label, role = DSTextRole.bodyStrong, tone = DSTextTone.muted)
        content()
    }
}

@Composable
private fun RowingWith() =
    DSAvatarGroup(
        listOf(
            DSAvatarGroupItem("Odile", "O"),
            DSAvatarGroupItem(
                "Add someone",
                "",
                content = DSAvatarContent.icon,
                glyph = DSGlyph.plus,
                look = DSAvatarLook.own("traderepublic.more"),
            ),
        ),
        size = DSAvatarSize.tiny,
    )

@Composable
private fun Mark(
    glyph: DSGlyph,
    look: DSAvatarLook? = null,
) = DSAvatar("", size = DSAvatarSize.tiny, content = DSAvatarContent.icon, glyph = glyph, accessibilityLabel = "", look = look)

@Composable
private fun Service(
    glyph: DSGlyph,
    title: String,
    about: String,
    leads: Boolean = false,
) = DSListItem(
    title = title,
    subtitle = about,
    lines = DSListItemLines.two,
    leading = DSListItemLeading.avatar,
    leadingContent = { Mark(glyph, if (leads) DSAvatarLook.own("traderepublic.help") else null) },
    tone = if (leads) DSListItemTone.link else DSListItemTone.default,
    toneOf = DSListItemToneOf.whole,
    look = DSListItemLook.own("traderepublic.entry"),
)
