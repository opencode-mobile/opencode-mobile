package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import dev.opencode.designsystem.components.actions.DSIconButton
import dev.opencode.designsystem.components.actions.DSIconButtonEmphasis
import dev.opencode.designsystem.components.actions.DSIconButtonSize
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.inputs.DSChip
import dev.opencode.designsystem.components.inputs.DSChips
import dev.opencode.designsystem.components.inputs.DSChipsLayout
import dev.opencode.designsystem.components.layout.DSEdgeToEdge
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListGroupScope
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarLeading
import dev.opencode.designsystem.components.primitives.DSDivider
import dev.opencode.designsystem.components.primitives.DSText
import dev.opencode.designsystem.components.primitives.DSTextRole
import dev.opencode.designsystem.components.primitives.DSTextTone
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.spec.DSIconButtonLook
import dev.opencode.designsystem.spec.DSScreenScaffoldLook
import dev.opencode.designsystem.spec.DSTagLook
import dev.opencode.designsystem.spec.DSTopBarLook
import dev.opencode.designsystem.theme.DSTheme

/** What was kept in a shop, made for Zalando in light. */
@Composable
internal fun RefZalandoListScreen(onBack: () -> Unit) {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Kept",
                leading = DSTopBarLeading.back,
                onLeading = onBack,
                leadingLabel = "Back",
                look = DSTopBarLook.ruled,
                scrolled = scroll.isScrolled(),
            )
        },
        scroll = scroll,
        look = DSScreenScaffoldLook.own("zalando.white"),
    ) {
        ScreenColumn {
            var season by sample("season") { 0 }
            DSChips(
                items = listOf("This winter", "For spring", "Someday").map { DSChip(it) },
                selected = setOf(season),
                onSelectedChange = { season = it.first() },
                layout = DSChipsLayout.wrap,
                accessibilityLabel = "When",
            )
            KeptThings {
                row { KeptThing(longCoat) }
                row { KeptThing(wideTrousers, size = "Kept in size 40") }
            }
            BundleTip()
            KeptThings {
                row { KeptThing(halfMoon, size = "Fits every shoulder", gone = true) }
                row { KeptThing(boatJumper, size = "Kept in size M") }
            }
        }
    }
}

@Composable
private fun KeptThings(things: DSListGroupScope.() -> Unit) =
    DSEdgeToEdge {
        Column {
            DSListGroup(rows = things)
            DSDivider()
        }
    }

@Composable
private fun BundleTip() {
    var shown by sample("tip") { true }
    if (!shown) return
    DSInlineNotice(
        title = null,
        body = "A coat, its boots and a bag make a good bundle.",
        tone = DSInlineNoticeTone.neutral,
        media = picture(5),
        action = DSInlineNoticeAction.link,
        actionLabel = "Tie a bundle",
        onAction = tapNotice("Tie a bundle"),
        dismissible = true,
        dismissLabel = "Dismiss",
        onDismiss = { shown = false },
    )
}

/** One kept thing: a picture as high as the row, words, and buttons at the end. Of one that is [gone] there is nothing to buy. */
@Composable
private fun KeptThing(
    ware: Ware,
    size: String? = null,
    gone: Boolean = false,
) {
    val space = DSTheme.space
    val target = DSTheme.size.touch
    val picture = @Composable { Garment(ware, corner = DSTheme.shape.xs) }
    val words = @Composable { Box(Modifier.padding(top = space.sm)) { AboutKept(ware, size, gone) } }
    val buttons = @Composable { KeptButtons(ware, gone) }
    Layout(listOf(picture, words, buttons), Modifier.fillMaxWidth()) { (picture, words, buttons), constraints ->
        val gap = space.lg.roundToPx()
        val wide = (target * 2 + space.xs).roundToPx()
        val ends = buttons.single().maxIntrinsicWidth(Constraints.Infinity)
        val room = (constraints.maxWidth - wide - ends - gap * 2).coerceAtLeast(0)
        val said = words.single().measure(Constraints(minWidth = room, maxWidth = room))
        // The words say how high the row is; the picture and the buttons fill it.
        val least = maxOf((target * 3 - space.xxs).roundToPx(), buttons.single().minIntrinsicHeight(ends))
        val height = maxOf(said.height, least)
        val drawn = picture.single().measure(Constraints.fixed(wide, height))
        val pressed = buttons.single().measure(Constraints.fixed(ends, height))
        layout(constraints.maxWidth, height) {
            drawn.placeRelative(0, 0)
            said.placeRelative(wide + gap, 0)
            pressed.placeRelative(constraints.maxWidth - ends, 0)
        }
    }
}

@Composable
private fun KeptButtons(
    ware: Ware,
    gone: Boolean,
) = Column(Modifier.padding(top = DSTheme.space.sm), Arrangement.SpaceBetween, Alignment.CenterHorizontally) {
    BareButton(DSGlyph.more, "More about ${ware.name}")
    Column {
        val watch = "Tell me when ${ware.name} gets cheaper"
        DSIconButton(DSGlyph.bell, watch, tapNotice(watch), size = DSIconButtonSize.match, look = DSIconButtonLook.quiet)
        val buy = "Put ${ware.name} in the bag"
        if (!gone) {
            DSIconButton(DSGlyph.bag, buy, tapNotice(buy), emphasis = DSIconButtonEmphasis.primary, size = DSIconButtonSize.match)
        }
    }
}

@Composable
private fun AboutKept(
    ware: Ware,
    size: String?,
    gone: Boolean,
) = Apart(DSTheme.space.xs) {
    Close {
        DSText(ware.maker, role = DSTextRole.label)
        DSText(ware.name, role = DSTextRole.caption)
    }
    if (size == null) Lowered(ware) else NowAndBefore(ware)
    size?.let { DSText(it, role = DSTextRole.caption, tone = DSTextTone.muted) }
    if (gone) {
        DSTag("All gone", tone = DSTagTone.danger, look = DSTagLook.quiet)
    } else {
        Flowing {
            DSTag("Regular", look = DSTagLook.plain)
            DSText("With you by Friday", role = DSTextRole.caption)
        }
    }
}

@Composable
private fun NowAndBefore(ware: Ware) =
    Flowing(gap = DSTheme.space.sm) {
        val lower = ware.was != null
        DSText(ware.now, role = DSTextRole.bodyStrong, tone = if (lower) DSTextTone.danger else DSTextTone.default)
        ware.was?.let { Was(it, DSTextRole.body) }
    }

/** The price with what it was before, and the lowest of the month. */
@Composable
private fun Lowered(ware: Ware) =
    Close {
        DSText(ware.now, tone = DSTextTone.danger)
        Earlier("Before:", ware.was.orEmpty(), ware.off.orEmpty())
        ware.lowest?.let { (price, off) -> Earlier("Lowest this month:", price, off) }
    }

@Composable
private fun Earlier(
    words: String,
    price: String,
    off: String,
) = Flowing {
    DSText(words, role = DSTextRole.overline, tone = DSTextTone.muted)
    Was(price)
    DSText(off, role = DSTextRole.overline, tone = DSTextTone.danger)
}
