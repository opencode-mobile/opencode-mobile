package dev.opencode.designsystem.playground.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.feedback.DSInlineNotice
import dev.opencode.designsystem.components.feedback.DSInlineNoticeAction
import dev.opencode.designsystem.components.feedback.DSInlineNoticeTone
import dev.opencode.designsystem.components.lists.DSListGroup
import dev.opencode.designsystem.components.lists.DSListItem
import dev.opencode.designsystem.components.lists.DSListItemLeading
import dev.opencode.designsystem.components.lists.DSListItemLines
import dev.opencode.designsystem.components.lists.DSListItemTrailing
import dev.opencode.designsystem.components.navigation.DSBarButton
import dev.opencode.designsystem.components.navigation.DSTopBar
import dev.opencode.designsystem.components.navigation.DSTopBarSize
import dev.opencode.designsystem.components.primitives.DSAvatar
import dev.opencode.designsystem.components.primitives.DSAvatarSize
import dev.opencode.designsystem.spec.DSGlyph
import dev.opencode.designsystem.theme.DSTheme

private class Person(
    val name: String,
    val account: String,
    val initials: String,
)

private val people =
    listOf(
        Person("Mara Pryce", "Card ending in 4410", "MP"),
        Person("Robin Oakes", "robin@example.com", "RO"),
        Person("Tomas Faris", "Card ending in 2087", "TF"),
        Person("Olive Marsh", "Harbour Bank · 5521", "OM"),
        Person("Hugo Varga", "Northern Savings · 3306", "HV"),
    )

/** People to send money to, made for Wise in dark. */
@Composable
internal fun RefWiseRecipientsScreen() {
    val scroll = rememberScrollState()
    SampleScaffold(
        topBar = {
            DSTopBar(
                title = "Recipients",
                size = DSTopBarSize.large,
                leadingContent = { SmallButton("Invite", leadingIcon = DSGlyph.gift) },
                actions =
                    listOf(
                        DSBarButton("Add", DSButtonEmphasis.primary, DSGlyph.plus, onClick = tapNotice("Add")),
                        DSBarButton("Upload", leadingIcon = DSGlyph.focus, onClick = tapNotice("Upload")),
                    ),
                scrolled = scroll.isScrolled(),
            )
        },
        bottomBar = { MoneyPlaces(selected = 2) },
        scroll = scroll,
    ) {
        ScreenColumn {
            Box(Modifier.fillMaxWidth(), Alignment.TopEnd) { SmallButton("Search", leadingIcon = DSGlyph.search) }
            Part("All accounts") { DSListGroup { people.forEach { row(it.name) { PersonRow(it) } } } }
        }
        var offered by sample("offered") { true }
        if (offered) {
            // The page is at least as high as the screen, so the notice stands at its foot.
            Spacer(Modifier.height(DSTheme.space.lg))
            Spacer(Modifier.weight(1f))
            DSInlineNotice(
                title = null,
                body = "Find the friends who already walk with Trail.",
                tone = DSInlineNoticeTone.neutral,
                action = DSInlineNoticeAction.link,
                actionLabel = "Open your contacts",
                onAction = tapNotice("Open your contacts"),
                dismissible = true,
                dismissLabel = "Dismiss",
                onDismiss = { offered = false },
                media = picture(5),
            )
        }
    }
}

@Composable
private fun PersonRow(person: Person) =
    DSListItem(
        title = person.name,
        subtitle = person.account,
        lines = DSListItemLines.two,
        leading = DSListItemLeading.avatar,
        leadingContent = { DSAvatar(person.initials, size = DSAvatarSize.large) },
        trailing = DSListItemTrailing.chevron,
        onClick = tapNotice(person.name),
    )
