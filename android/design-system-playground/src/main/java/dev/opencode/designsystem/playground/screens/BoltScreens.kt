package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `bolt` is modelled on. */
internal val boltScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refBoltHome", "Made for Bolt, light: news, four ways to travel, a place to type a pier and the last places") {
            RefBoltHomeScreen()
        },
        SampleScreen("refBoltActivity", "Made for Bolt, light: the last trip in a card with its map, and the earlier ones in rows") {
            RefBoltActivityScreen()
        },
        SampleScreen("refBoltAccount", "Made for Bolt, light: a name with a rating, and two blocks of rows with a band between them") {
            RefBoltAccountScreen()
        },
        SampleScreen("refBoltRoute", "Made for Bolt, light: two fields for the ends of a trip, and places with how far they are") {
            RefBoltRouteScreen(it.onBack)
        },
    )
