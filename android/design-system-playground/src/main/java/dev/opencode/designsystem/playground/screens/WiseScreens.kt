package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `wise` is modelled on. */
internal val wiseScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refWisePayments", "Made for Wise, dark: a large title, three chips and a card for each thing to set up") {
            RefWisePaymentsScreen()
        },
        SampleScreen(
            "refWiseConsent",
            "Made for Wise, dark: a question, what each answer means, and two answers",
        ) { RefWiseConsentScreen() },
        SampleScreen(
            "refWiseIntro",
            "Made for Wise, dark: a drawing, a loud title, four steps and one button",
        ) { RefWiseIntroScreen(it.onBack) },
        SampleScreen("refWiseGuide", "Made for Wise, dark: a picture with a title on it, and the page over its foot") {
            RefWiseGuideScreen(it.onBack)
        },
        SampleScreen(
            "refWiseAccount",
            "Made for Wise, dark: one large amount, cards under it and a dock",
        ) { RefWiseAccountScreen(it.onBack) },
    )
