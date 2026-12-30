package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `zalando` is modelled on. */
internal val zalandoScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refZalandoHome", "Made for Zalando, light: an offer, a maker, a fan of three things and two uneven columns") {
            RefZalandoHomeScreen()
        },
        SampleScreen("refZalandoFind", "Made for Zalando, light: a search field, three places and a long list") { RefZalandoFindScreen() },
        SampleScreen("refZalandoList", "Made for Zalando, light: rows with a tall picture, a price and buttons at the end") {
            RefZalandoListScreen(it.onBack)
        },
        SampleScreen("refZalandoBoards", "Made for Zalando, light: what was kept, a bundle, and bundles by neighbours") {
            RefZalandoBoardsScreen()
        },
        SampleScreen("refZalandoAccount", "Made for Zalando, light: a card with a level, chips beside a button, and rows") {
            RefZalandoAccountScreen()
        },
    )
