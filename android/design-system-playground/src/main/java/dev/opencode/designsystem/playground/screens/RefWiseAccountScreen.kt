package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.data.DSCard
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarAction
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSFloatingDock
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.components.primitives.DSIcon
import dev.opencode.designsystem.components.primitives.DSIconSize
import dev.opencode.designsystem.components.primitives.DSSurface
import dev.opencode.designsystem.components.primitives.DSSurfaceLevel
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextAlign
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSButtonLook
import dev.opencode.designsystem.spec.DSCardLook
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSListItemLook
import dev.opencode.designsystem.theme.DSTheme

/** One pot of money, made for Wise in dark. */
@Composable
internal fun RefWiseAccountScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = null,
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                leadingEmphasis = DSIconButtonEmphasis.secondary,
                leadingLook = DSIconButtonLook.accent,
                actions =
                    listOf(
                        DSBarButton("Pocket", DSButtonEmphasis.primary, trailingIcon = DSGlyph.plus, onClick = tapNotice("Pocket")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        floatingCenter = {
            val actions =
                listOf(DSGlyph.plus to "Put in", DSGlyph.lock to "Lock up", DSGlyph.users to "Split it", DSGlyph.chart to "Look back")
            DSFloatingDock(
                actions.map { (glyph, label) ->
                    DSBarAction(glyph, label, onClick = tapNotice(label))
                },
                accessibilityLabel = "Boat fund",
            )
        },
        wash = DSTheme.colors.surfaceRaised,
        scroll = scroll,
    ) {
        DSEdgeToEdge {
            Column {
                Behind()
                Rising {
                    Total()
                    Together {
                        Tip()
                        DSText(
                            "Nothing is rounded up on Sundays, or while the boat is out. Stop whenever you like.",
                            role = DSTextRole.micro,
                            tone = DSTextTone.muted,
                        )
                    }
                    Titled("This month", gap = DSTheme.space.xl, look = DSCardLook.quiet) {
                        Line(gap = DSTheme.space.lg) {
                            Disc(DSGlyph.clock)
                            DSText("The boat is still ashore", role = DSTextRole.bodyStrong)
                        }
                    }
                    Titled("Habits", gap = DSTheme.space.lg) {
                        Column {
                            Habit(DSGlyph.calendarClock, "Friday five", "Five euros come here at the end of every week.")
                            Habit(DSGlyph.moon, "Winter rest", "No saving while the boat is out of the water.")
                            Habit(DSGlyph.target, "New mast", "Tells you when half of it is paid.")
                        }
                    }
                }
            }
        }
    }
}

/** A card of which the page covers the foot. */
@Composable
private fun Behind() {
    val space = DSTheme.space
    val own = DSTheme.component("surface").space("pad")
    DSSurface(
        modifier = Modifier.fillMaxWidth().padding(horizontal = pagePadding() + space.xs).padding(top = space.xs),
        // In light mode a raised one is as white as the page.
        level = if (DSTheme.isDark) DSSurfaceLevel.raised else DSSurfaceLevel.sunken,
        onClick = tapNotice("Share the key"),
    ) {
        Box(Modifier.fillMaxWidth().padding(top = space.xl - own, bottom = space.xl + space.xl - own), Alignment.Center) {
            Line {
                DSText("Share the key", role = DSTextRole.overline)
                DSIcon(DSGlyph.plusCircle, size = DSIconSize.small)
            }
        }
    }
}

/** The page itself as a panel with round corners, over the end of what is before it. */
@Composable
private fun Rising(content: @Composable ColumnScope.() -> Unit) {
    val space = DSTheme.space
    val round = DSTheme.shape.xl
    Column(
        modifier =
            Modifier
                .higher(space.xl)
                .fillMaxWidth()
                .background(DSTheme.colors.bg, RoundedCornerShape(topStart = round, topEnd = round))
                .padding(horizontal = pagePadding())
                .padding(top = space.xl),
        verticalArrangement = Arrangement.spacedBy(space.lg),
        content = content,
    )
}

@Composable
private fun Total() =
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(DSTheme.space.lg),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(DSTheme.space.sm), horizontalAlignment = Alignment.CenterHorizontally) {
            Line(gap = DSTheme.space.xs) {
                FaceAvatar(Face(initials = "B"), DSAvatarSize.tiny)
                DSText("Boat fund", role = DSTextRole.overline)
            }
            DSText("312.50 EUR", role = DSTextRole.displayLarge, align = DSTextAlign.center)
        }
        DSButton(
            label = "Three savers",
            onClick = tapNotice("Three savers"),
            emphasis = DSButtonEmphasis.secondary,
            size = DSButtonSize.compact,
            leadingIcon = DSGlyph.users,
            look = DSButtonLook.own("wise.fine"),
        )
    }

@Composable
private fun Tip() =
    DSCard(look = DSCardLook.own("wise.tip")) {
        DSListItem(
            title = "A sail from small change",
            subtitle = "Round up every coffee and keep the rest here.",
            lines = DSListItemLines.three,
            leading = DSListItemLeading.control,
            leadingContent = { Drawn(SAIL, null, Modifier.size(DSTheme.size.controlLg)) },
            look = DSListItemLook.own("wise.offer"),
        )
    }

@Composable
private fun Titled(
    title: String,
    gap: Dp,
    look: DSCardLook? = null,
    content: @Composable () -> Unit,
) = DSCard(look = look) {
    Apart(gap) {
        DSText(title, role = DSTextRole.overline, tone = DSTextTone.muted)
        content()
    }
}

@Composable
private fun Disc(glyph: DSGlyph) = FaceAvatar(Face(glyph = glyph), DSAvatarSize.small)

@Composable
private fun Habit(
    glyph: DSGlyph,
    title: String,
    words: String,
) = DSListItem(
    title = title,
    subtitle = words,
    lines = DSListItemLines.three,
    leading = DSListItemLeading.avatar,
    leadingContent = { Disc(glyph) },
    trailing = DSListItemTrailing.chevron,
    look = DSListItemLook.own("wise.habit"),
    onClick = tapNotice(title),
)

/** A small sail, for the coins that go towards it. */
private val SAIL =
    drawing(
        60,
        60,
        """
        <path d="M29 8v36H10z" fill="#f2a65a"/><path d="M33 14v30h16z" fill="#ec6a52"/><path d="M8 47h44q-4 8-12 8H20q-8 0-12-8z" fill="#b56ac4"/>
        """,
    )
