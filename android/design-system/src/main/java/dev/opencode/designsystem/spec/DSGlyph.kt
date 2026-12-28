package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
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
    target,
    paperclip,
    stop,
    library,
    devices,
    plusCircle,
    verified,
    music,
    pullRequest,
    pullRequestDraft,
    compose,
    focus,
    chevronsUpDown,
    note,
    priority,
    circle,
    circleDashed,
    gift,
    users,
    transfer,
    bank,
    zoomIn,
    zoomOut,
    map,
    sidebar,
    arrowUp,
    arrowDown,
    blockUp,
    blockDown,
    triangleUp,
    triangleDown,
    comment,
    reply,
    shareArrow,
    returnArrow,
    thumbsUp,
    thumbsDown,
    award,
    sparkles,
    translate,
    help,
    history,
    mailOpen,
    shuffle,
    loop,
    previousTrack,
    nextTrack,
    queue,
    downloadCircle,
    bag,
    tag,
    ticket,
    receipt,
    percent,
    parcel,
    ruler,
    shirt,
    banknote,
    coins,
    lockOpen,
    calendarClock,
    plane,
    bus,
    bike,
    glass,
    mobile,
    cursor,
    swap,
    seal,
}

/** One glyph in `icons.json`: stroke paths on a square grid. */
@Immutable
@Serializable
class DSIconSpec(
    val id: String,
    val mirror: Boolean = false,
    /** Whether the glyph also reads filled in. */
    val solid: Boolean = false,
    /** The paths to fill then, by index. The others are only stroked. */
    val filled: List<Int> = emptyList(),
    val paths: List<String>,
) {
    /** All strokes as one path, so overlapping strokes of a translucent colour do not darken. */
    internal val path: Path by lazy {
        Path().apply { paths.forEach { addPath(PathParser().parsePathString(it).toPath()) } }
    }

    /** The [filled] paths as one shape, where a path inside another cuts a hole: a home's door, a pin's middle. */
    internal val solidPath: Path by lazy {
        Path().apply {
            filled.forEach { addPath(PathParser().parsePathString(paths[it]).toPath()) }
            fillType = PathFillType.EvenOdd
        }
    }
}

@Serializable
internal class DSIconFile(
    val glyphs: List<DSIconSpec>,
)
