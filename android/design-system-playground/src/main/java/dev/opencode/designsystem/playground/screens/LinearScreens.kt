package dev.opencode.designsystem.playground.screens

/** The screens after pictures of the app that `linear` is modelled on. */
internal val linearScreens: List<SampleScreen> =
    listOf(
        SampleScreen("refLinearIssue", "Made for Linear, dark: a title, facts as pills, text, and a glass bar over the end") { place ->
            RefLinearIssueScreen(place, over = place.overlay?.let { TaskOver.AtAGlance })
        },
        SampleScreen("refLinearProperties", "Made for Linear, dark: a sheet that floats over a task, with a close button") {
            RefLinearIssueScreen(it, over = TaskOver.AtAGlance)
        },
        SampleScreen("refLinearChat", "Made for Linear, dark: a question, a plain answer and a field at the foot, over the task") {
            RefLinearIssueScreen(it, over = TaskOver.Talk)
        },
    )
