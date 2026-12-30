package dev.opencode.designsystem.playground

import dev.opencode.designsystem.spec.DSLibrary
import java.io.File

/** The spec as the library bundles it, read from the module next door. */
internal fun bundledLibrary(): DSLibrary =
    DSLibrary.parse { path ->
        File("../design-system/src/main/assets/design-system/$path").readText()
    }
