package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `spotify` is modelled on. */
internal val spotifyScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refSpotifyMix", "Made for Spotify, dark: a large title on a picture that reaches the top, tools and tracks") {
            RefSpotifyMixScreen(it.onBack)
        },
        SampleScreen("refSpotifyPlaying", "Made for Spotify, dark: one large cover, how far the song is and the buttons to play it") {
            RefSpotifyPlayingScreen(it.onBack)
        },
        SampleScreen("refSpotifyLiked", "Made for Spotify, dark: a tinted top, tracks, and a row of moods that floats over them") {
            RefSpotifyLikedScreen(it.onBack)
        },
        SampleScreen(
            "refSpotifyCreate",
            "Made for Spotify, dark: five things to make, in a panel over the shelf that leaves the bar in use",
        ) {
            RefSpotifyCreateScreen()
        },
    )
