package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.data.DSBadge
import dev.opencode.designsystem.components.data.DSBadgeTone
import dev.opencode.designsystem.components.data.DSCarousel
import dev.opencode.designsystem.components.data.DSCarouselIndicator
import dev.opencode.designsystem.components.data.DSMeter
import dev.opencode.designsystem.components.data.DSPictureOverlay
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.inputs.DSSearchField
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.layout.DSEdgeToEdgeKind
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSTabs
import dev.opencode.designsystem.components.navigation.DSTabsItem
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSIconTone
import dev.opencode.designsystem.components.primitives.DSImage
import dev.opencode.designsystem.components.primitives.DSImageRatio
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSTabsLook
import dev.opencode.designsystem.spec.DSTopBarLook

/** The home feed of a discussion app, made for Reddit in dark. */
@Composable
internal fun RefRedditFeedScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            var topic by sample("topic") { "" }
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.menu,
                onLeading = tapNotice("Menu"),
                leadingLabel = "Menu",
                leadingBadge = { DSBadge(tone = DSBadgeTone.accent, accessibilityLabel = "Something new") },
                look = DSTopBarLook.own("reddit.feed"),
                scrolled = scroll.isScrolled(),
                search = { DSSearchField(topic, { topic = it }, clearLabel = "Clear", placeholder = "Find a topic") },
                below = {
                    val feeds = listOf("This morning", "Nearby")
                    DSEdgeToEdge(kind = DSEdgeToEdgeKind.scroll) {
                        DSTabs(
                            items = feeds.map { DSTabsItem(it) },
                            selected = 0,
                            onSelect = tabNotices(feeds, 0),
                            accessibilityLabel = "Feeds",
                            look = DSTabsLook.own("reddit.feed"),
                        )
                    }
                },
            )
        },
        bottomBar = { RedditTabBar(selected = 0) },
        scroll = scroll,
    ) { Feed(posts) }
}

private val posts =
    listOf(
        Post(
            name = "g/hillwalking",
            age = "4h",
            face = Face(picture = 1),
            title = "First clear morning in three weeks",
            votes = "214",
            replies = "81",
            end = { DSButton("Add", tapNotice("Add"), size = DSButtonSize.mini) },
        ) { Gallery("The morning", DSImageRatio.tall, listOf(1 to "Hills under a low sun", 3 to "The bay behind them")) },
        Post("g/slowbread", "2h", Face(initials = "SB"), "Is it normal for a starter to smell of apples?", votes = "78", replies = "42") {
            DSText(
                "Day nine. It doubles by lunch and then sinks again. My neighbour says to throw it out, my grandmother says to bake.",
                tone = DSTextTone.muted,
            )
        },
        Post("g/nighttrains", "6h", Face(picture = 2), "Four windows, one trip north", votes = "1.2k", replies = "96") {
            Gallery("Four windows", DSImageRatio.wide, listOf(2, 4, 3, 6).mapIndexed { index, source -> source to "Window ${index + 1}" })
        },
        Post("g/smallharbours", "9h", Face(picture = 3), "The old ferry runs again from May", votes = "163", replies = "17") {
            DSListGroup {
                row {
                    DSListItem(
                        title = "Timetable and fares for the summer",
                        subtitle = "harbour.example.com",
                        lines = DSListItemLines.two,
                        leading = DSListItemLeading.avatar,
                        leadingContent = { DSImage(picture(3), null) },
                        trailing = DSListItemTrailing.control,
                        trailingContent = { DSIcon(DSGlyph.externalLink, size = DSIconSize.small, tone = DSIconTone.muted) },
                        onClick = tapNotice("Timetable and fares for the summer"),
                    )
                }
            }
        },
        Post("g/cyclecommute", "11h", Face(initials = "CC"), "Where does your bike sleep?", votes = "55", replies = "130") {
            Together {
                DSMeter(0.46f, "Under the stairs")
                DSMeter(0.31f, "On the balcony")
                DSMeter(0.23f, "In the hall, sorry")
            }
            DSText("1,204 votes · 2 days left", role = DSTextRole.caption, tone = DSTextTone.muted)
        },
    )

/** Pictures to turn, with the page's number and the dots on them. */
@Composable
private fun Gallery(
    label: String,
    ratio: DSImageRatio,
    pictures: List<Pair<Int, String>>,
) {
    var page by sample("page of $label") { 0 }
    DSPictureOverlay(
        picture = {
            DSCarousel(
                pages = pictures.map { (source, words) -> { DSImage(picture(source), words, ratio = ratio) } },
                indicator = DSCarouselIndicator.over,
                onFirstChange = { page = it },
                accessibilityLabel = label,
            )
        },
        topEnd = { DSTag("${page + 1} / ${pictures.size}") },
    )
}
