package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `reddit` is modelled on. */
internal val redditScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refRedditFeed", "Made for Reddit, dark: posts with pictures, words, a link and a poll") { RefRedditFeedScreen() },
        SampleScreen(
            "refRedditThread",
            "Made for Reddit, dark: a paid post over replies four levels deep",
        ) { RefRedditThreadScreen(it.onBack) },
        SampleScreen("refRedditProfile", "Made for Reddit, dark: a person, four numbers, four tabs and what they wrote") {
            RefRedditProfileScreen()
        },
        SampleScreen("refRedditActivity", "Made for Reddit, dark: a question on a band, news and a section that folds") {
            RefRedditActivityScreen()
        },
    )
