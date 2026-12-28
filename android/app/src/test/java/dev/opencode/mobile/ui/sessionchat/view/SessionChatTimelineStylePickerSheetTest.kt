package dev.opencode.mobile.ui.sessionchat.view

import dev.opencode.mobile.domain.preferences.SessionChatTimelineStyle
import dev.opencode.mobile.domain.text.UiText
import dev.opencode.mobile.ui.components.OpenCodeSkeletonIllustrationTopic
import dev.opencode.mobile.ui.components.OpenCodeTagTone
import dev.opencode.mobile.ui.sessionchat.SessionChatTimelineStyleOption
import dev.opencode.mobile.ui.text.english
import org.junit.Assert.assertEquals
import org.junit.Test

class SessionChatTimelineStylePickerSheetTest {
    @Test
    fun tagTone_recommendedIsAccentCurrentAndUntaggedAreNeutral() {
        val options =
            SessionChatTimelineStyleOption.pickerOptions(
                available = SessionChatTimelineStyle.entries,
                current = SessionChatTimelineStyle.StepRail,
            )

        assertEquals(
            listOf(
                SessionChatTimelineStyle.ActivityCard to OpenCodeTagTone.Accent,
                SessionChatTimelineStyle.Standard to OpenCodeTagTone.Neutral,
                SessionChatTimelineStyle.StepRail to OpenCodeTagTone.Neutral,
                SessionChatTimelineStyle.Minimal to OpenCodeTagTone.Neutral,
            ),
            options.map { it.style to it.tagTone },
        )
        assertEquals(SessionChatTimelineStyleOption.CURRENT_TAG, options.first { it.style == SessionChatTimelineStyle.StepRail }.tag)
    }

    @Test
    fun pickerText_namesEachStyleAndTag() {
        assertEquals(
            listOf("Standard", "Step Rail", "Activity Card", "Minimal"),
            SessionChatTimelineStyle.entries.map { UiText.resource(it.pickerTitle).english() },
        )
        assertEquals(
            "Running steps on one live card that folds into a summary",
            UiText.resource(SessionChatTimelineStyle.ActivityCard.pickerSubtitle).english(),
        )
        val options =
            SessionChatTimelineStyleOption.pickerOptions(
                available = SessionChatTimelineStyle.entries,
                current = SessionChatTimelineStyle.StepRail,
            )
        assertEquals(
            listOf("Recommended", null, "Current", null),
            options.map { option -> option.tagText?.let { UiText.resource(it).english() } },
        )
    }

    @Test
    fun illustrationTopic_matchesEachStyle() {
        assertEquals(
            listOf(
                OpenCodeSkeletonIllustrationTopic.TimelineStandard,
                OpenCodeSkeletonIllustrationTopic.TimelineStepRail,
                OpenCodeSkeletonIllustrationTopic.TimelineActivityCard,
                OpenCodeSkeletonIllustrationTopic.TimelineMinimal,
            ),
            SessionChatTimelineStyle.entries.map { it.illustrationTopic },
        )
    }
}
