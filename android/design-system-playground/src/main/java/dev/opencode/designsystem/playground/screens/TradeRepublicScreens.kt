package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `traderepublic` is modelled on. */
internal val tradeRepublicScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refTradeRepublicHome", "Made for Trade Republic, dark: a total, a line over a time range, news and things owned") {
            RefTradeRepublicHomeScreen()
        },
        SampleScreen(
            "refTradeRepublicBrowse",
            "Made for Trade Republic, dark: indexes, small cards, a map of blocks and a search field over the end",
        ) {
            RefTradeRepublicBrowseScreen()
        },
        SampleScreen("refTradeRepublicProfile", "Made for Trade Republic, dark: a name, three small cards in a row and a short list") {
            RefTradeRepublicProfileScreen()
        },
        SampleScreen("refTradeRepublicPin", "Made for Trade Republic, dark: four hidden digits and a number pad") {
            RefTradeRepublicPinScreen(it.onBack)
        },
    )
