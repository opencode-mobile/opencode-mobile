package dev.opencode.mobile.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import dev.opencode.designsystem.components.data.DSTag
import dev.opencode.designsystem.components.data.DSTagSize
import dev.opencode.designsystem.components.data.DSTagTone
import dev.opencode.mobile.theme.OpenCodeRaisedSurface

enum class OpenCodeTagSize {
    /** Standalone label, such as the onboarding "Unofficial" tag. */
    Regular,

    /** Inline marker on a title line, such as a list row's "git". */
    Small,
}

/** Color treatment of an [OpenCodeTag]. */
enum class OpenCodeTagTone {
    /** Quiet gray label; the default. */
    Neutral,

    /** Interactive-tinted label that draws the eye, such as a "Recommended" choice. */
    Accent,
}

/** Static capsule label. The Design System library draws it. */
@Composable
fun OpenCodeTag(
    title: String,
    modifier: Modifier = Modifier,
    size: OpenCodeTagSize = OpenCodeTagSize.Regular,
    tone: OpenCodeTagTone = OpenCodeTagTone.Neutral,
) {
    require(title.isNotBlank()) { "Tag requires a non-blank title" }
    val small = size == OpenCodeTagSize.Small
    OpenCodeRaisedSurface {
        DSTag(
            label = title,
            modifier = modifier,
            tone =
                when (tone) {
                    OpenCodeTagTone.Neutral -> DSTagTone.neutral
                    OpenCodeTagTone.Accent -> DSTagTone.accent
                },
            size = if (small) DSTagSize.small else DSTagSize.medium,
            maxLines = if (small) 1 else Int.MAX_VALUE,
        )
    }
}
