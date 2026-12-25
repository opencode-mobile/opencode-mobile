package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.serialization.Serializable

/** The icon set, named as in `icons.json`. A unit test fails when the two differ. */
enum class DSGlyph {
    chevronRight,
    chevronLeft,
    chevronDown,
    chevronUp,
    arrowLeft,
    arrowRight,
    check,
    close,
    plus,
    minus,
    search,
    settings,
    user,
    home,
    star,
    heart,
    bell,
    trash,
    edit,
    more,
    moreVertical,
    info,
    warning,
    error,
    success,
    failed,
    menu,
    calendar,
    clock,
    copy,
    eye,
    eyeOff,
    lock,
    mail,
    image,
    download,
    share,
    sliders,
    filter,
    grip,
    externalLink,
    folder,
    file,
    bookmark,
    send,
    refresh,
    grid,
    list,
    sun,
    moon,
    palette,
    card,
    pin,
    phone,
    camera,
    mic,
    play,
    pause,
    bolt,
    shield,
    chart,
    inbox,
    logOut,
    globe,
}

/** One glyph in `icons.json`: stroke paths on a square grid. */
@Immutable
@Serializable
class DSIconSpec(
    val id: String,
    val mirror: Boolean = false,
    val paths: List<String>,
) {
    /** All strokes as one path, so overlapping strokes of a translucent colour do not darken. */
    internal val path: Path by lazy {
        Path().apply { paths.forEach { addPath(PathParser().parsePathString(it).toPath()) } }
    }
}

@Serializable
internal class DSIconFile(
    val glyphs: List<DSIconSpec>,
)
