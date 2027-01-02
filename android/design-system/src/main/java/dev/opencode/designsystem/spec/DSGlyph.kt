package dev.opencode.designsystem.spec

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.vector.PathParser
import kotlinx.serialization.Serializable
import java.util.concurrent.ConcurrentHashMap

/**
 * A glyph: one of the library's, a constant for each id in `icons.json`, or one of the app's own. A unit test fails when the constants
 * and the file differ.
 *
 * An app registers a glyph once, before it draws, and names it with [own] wherever a component takes a glyph:
 *
 *     DSGlyph.register("app.scooter", paths = listOf("M4 18h16"), solid = true)
 *     DSIcon(DSGlyph.own("app.scooter"))
 */
@Immutable
class DSGlyph private constructor(
    /** The id in `icons.json`, or the app's name with `app.` in front. */
    val name: String,
) {
    override fun equals(other: Any?): Boolean = other is DSGlyph && other.name == name

    override fun hashCode(): Int = name.hashCode()

    override fun toString(): String = name

    companion object {
        private const val OWN = "app."
        private val inOrder = mutableListOf<DSGlyph>()
        private val registered = ConcurrentHashMap<String, DSIconSpec>()
        private val turned = ConcurrentHashMap<String, Pair<DSGlyph, Boolean>>()

        /** The drawings of [turned], which need the icons of a loaded style. */
        private val drawn = ConcurrentHashMap<String, DSIconSpec>()

        private fun of(id: String): DSGlyph = DSGlyph(id).also { inOrder += it }

        val chevronRight: DSGlyph = of("chevronRight")
        val chevronLeft: DSGlyph = of("chevronLeft")
        val chevronDown: DSGlyph = of("chevronDown")
        val chevronUp: DSGlyph = of("chevronUp")
        val arrowLeft: DSGlyph = of("arrowLeft")
        val arrowRight: DSGlyph = of("arrowRight")
        val check: DSGlyph = of("check")
        val close: DSGlyph = of("close")
        val plus: DSGlyph = of("plus")
        val minus: DSGlyph = of("minus")
        val search: DSGlyph = of("search")
        val settings: DSGlyph = of("settings")
        val user: DSGlyph = of("user")
        val home: DSGlyph = of("home")
        val star: DSGlyph = of("star")
        val heart: DSGlyph = of("heart")
        val bell: DSGlyph = of("bell")
        val trash: DSGlyph = of("trash")
        val edit: DSGlyph = of("edit")
        val more: DSGlyph = of("more")
        val moreVertical: DSGlyph = of("moreVertical")
        val info: DSGlyph = of("info")
        val warning: DSGlyph = of("warning")
        val error: DSGlyph = of("error")
        val success: DSGlyph = of("success")
        val failed: DSGlyph = of("failed")
        val menu: DSGlyph = of("menu")
        val calendar: DSGlyph = of("calendar")
        val clock: DSGlyph = of("clock")
        val copy: DSGlyph = of("copy")
        val eye: DSGlyph = of("eye")
        val eyeOff: DSGlyph = of("eyeOff")
        val lock: DSGlyph = of("lock")
        val mail: DSGlyph = of("mail")
        val image: DSGlyph = of("image")
        val download: DSGlyph = of("download")
        val share: DSGlyph = of("share")
        val sliders: DSGlyph = of("sliders")
        val filter: DSGlyph = of("filter")
        val grip: DSGlyph = of("grip")
        val externalLink: DSGlyph = of("externalLink")
        val folder: DSGlyph = of("folder")
        val file: DSGlyph = of("file")
        val bookmark: DSGlyph = of("bookmark")
        val send: DSGlyph = of("send")
        val refresh: DSGlyph = of("refresh")
        val grid: DSGlyph = of("grid")
        val list: DSGlyph = of("list")
        val sun: DSGlyph = of("sun")
        val moon: DSGlyph = of("moon")
        val palette: DSGlyph = of("palette")
        val card: DSGlyph = of("card")
        val pin: DSGlyph = of("pin")
        val phone: DSGlyph = of("phone")
        val camera: DSGlyph = of("camera")
        val mic: DSGlyph = of("mic")
        val play: DSGlyph = of("play")
        val pause: DSGlyph = of("pause")
        val bolt: DSGlyph = of("bolt")
        val shield: DSGlyph = of("shield")
        val chart: DSGlyph = of("chart")
        val inbox: DSGlyph = of("inbox")
        val logOut: DSGlyph = of("logOut")
        val globe: DSGlyph = of("globe")
        val target: DSGlyph = of("target")
        val paperclip: DSGlyph = of("paperclip")
        val stop: DSGlyph = of("stop")
        val library: DSGlyph = of("library")
        val devices: DSGlyph = of("devices")
        val plusCircle: DSGlyph = of("plusCircle")
        val verified: DSGlyph = of("verified")
        val music: DSGlyph = of("music")
        val pullRequest: DSGlyph = of("pullRequest")
        val pullRequestDraft: DSGlyph = of("pullRequestDraft")
        val compose: DSGlyph = of("compose")
        val focus: DSGlyph = of("focus")
        val chevronsUpDown: DSGlyph = of("chevronsUpDown")
        val note: DSGlyph = of("note")
        val priority: DSGlyph = of("priority")
        val circle: DSGlyph = of("circle")
        val circleDashed: DSGlyph = of("circleDashed")
        val gift: DSGlyph = of("gift")
        val users: DSGlyph = of("users")
        val transfer: DSGlyph = of("transfer")
        val bank: DSGlyph = of("bank")
        val zoomIn: DSGlyph = of("zoomIn")
        val zoomOut: DSGlyph = of("zoomOut")
        val map: DSGlyph = of("map")
        val sidebar: DSGlyph = of("sidebar")
        val arrowUp: DSGlyph = of("arrowUp")
        val arrowDown: DSGlyph = of("arrowDown")
        val blockUp: DSGlyph = of("blockUp")
        val blockDown: DSGlyph = of("blockDown")
        val triangleUp: DSGlyph = of("triangleUp")
        val triangleDown: DSGlyph = of("triangleDown")
        val comment: DSGlyph = of("comment")
        val reply: DSGlyph = of("reply")
        val shareArrow: DSGlyph = of("shareArrow")
        val returnArrow: DSGlyph = of("returnArrow")
        val thumbsUp: DSGlyph = of("thumbsUp")
        val thumbsDown: DSGlyph = of("thumbsDown")
        val award: DSGlyph = of("award")
        val sparkles: DSGlyph = of("sparkles")
        val translate: DSGlyph = of("translate")
        val help: DSGlyph = of("help")
        val history: DSGlyph = of("history")
        val mailOpen: DSGlyph = of("mailOpen")
        val shuffle: DSGlyph = of("shuffle")
        val loop: DSGlyph = of("loop")
        val previousTrack: DSGlyph = of("previousTrack")
        val nextTrack: DSGlyph = of("nextTrack")
        val queue: DSGlyph = of("queue")
        val downloadCircle: DSGlyph = of("downloadCircle")
        val bag: DSGlyph = of("bag")
        val tag: DSGlyph = of("tag")
        val ticket: DSGlyph = of("ticket")
        val receipt: DSGlyph = of("receipt")
        val percent: DSGlyph = of("percent")
        val parcel: DSGlyph = of("parcel")
        val ruler: DSGlyph = of("ruler")
        val shirt: DSGlyph = of("shirt")
        val banknote: DSGlyph = of("banknote")
        val coins: DSGlyph = of("coins")
        val lockOpen: DSGlyph = of("lockOpen")
        val calendarClock: DSGlyph = of("calendarClock")
        val plane: DSGlyph = of("plane")
        val bus: DSGlyph = of("bus")
        val bike: DSGlyph = of("bike")
        val glass: DSGlyph = of("glass")
        val mobile: DSGlyph = of("mobile")
        val cursor: DSGlyph = of("cursor")
        val swap: DSGlyph = of("swap")
        val seal: DSGlyph = of("seal")
        val arrowUpRight: DSGlyph = of("arrowUpRight")
        val cornerDownRight: DSGlyph = of("cornerDownRight")
        val redoArrow: DSGlyph = of("redoArrow")
        val restart: DSGlyph = of("restart")
        val expand: DSGlyph = of("expand")
        val collapse: DSGlyph = of("collapse")
        val foldVertical: DSGlyph = of("foldVertical")
        val link: DSGlyph = of("link")
        val at: DSGlyph = of("at")
        val code: DSGlyph = of("code")
        val slash: DSGlyph = of("slash")
        val terminal: DSGlyph = of("terminal")
        val keyboard: DSGlyph = of("keyboard")
        val textSelect: DSGlyph = of("textSelect")
        val paste: DSGlyph = of("paste")
        val folderPlus: DSGlyph = of("folderPlus")
        val folderCheck: DSGlyph = of("folderCheck")
        val archive: DSGlyph = of("archive")
        val unarchive: DSGlyph = of("unarchive")
        val branch: DSGlyph = of("branch")
        val fork: DSGlyph = of("fork")
        val message: DSGlyph = of("message")
        val review: DSGlyph = of("review")
        val brain: DSGlyph = of("brain")
        val component: DSGlyph = of("component")
        val cloud: DSGlyph = of("cloud")
        val plug: DSGlyph = of("plug")
        val wrench: DSGlyph = of("wrench")
        val qrCode: DSGlyph = of("qrCode")
        val stopCircle: DSGlyph = of("stopCircle")
        val circleDot: DSGlyph = of("circleDot")
        val circleOutline: DSGlyph = of("circleOutline")

        /** The library's glyphs, in the order of `icons.json`. */
        val entries: List<DSGlyph> = inOrder.toList()

        /**
         * A glyph the app has registered, such as `own("app.scooter")`. A name without a registration stops a debug build, and
         * leaves the place of the glyph empty in a release.
         */
        fun own(name: String): DSGlyph = DSGlyph(name)

        /**
         * Adds a glyph of the app's own, or replaces the one with that [name], which starts with `app.`. It is drawn as the
         * library's are: the size of its place, lines as thick as the style's, in the colour the component picks.
         *
         * [paths] is SVG path data on a grid of 24 units. A glyph with [mirror] points the other way from right to left. One that is
         * [solid] still reads when it is filled, which `glyphFill` asks for; [filled] are the places in [paths] that are filled then,
         * all of them when it is left out. A [shape] is a drawing made of filled areas: it has no lines and is always filled.
         */
        fun register(
            name: String,
            paths: List<String>,
            mirror: Boolean = false,
            solid: Boolean = false,
            filled: List<Int>? = null,
            shape: Boolean = false,
        ) {
            requireOwn(name)
            val places = filled ?: paths.indices.toList()
            require(places.all { it in paths.indices }) { "$name has ${paths.size} paths. It cannot fill $places" }
            val spec = DSIconSpec(name, mirror, solid || shape, if (solid || shape) places else emptyList(), paths, shape)
            // A path that cannot be read fails here, not while drawing.
            paths.forEach { require(PathParser().parsePathString(it).toNodes().isNotEmpty()) { "$name has an empty path" } }
            registered[name] = spec
        }

        /**
         * Adds the library's own drawing of [like] under a name of the app's, for one that turns another way from right to left in the
         * app: with [mirror] it does.
         */
        fun register(
            name: String,
            like: DSGlyph,
            mirror: Boolean,
        ) {
            requireOwn(name)
            require(like in entries) { "$like is not one of the library's glyphs" }
            turned[name] = like to mirror
            drawn.remove(name)
        }

        private fun requireOwn(name: String) =
            require(name.startsWith(OWN) && name.length > OWN.length) { "The name of an app's own glyph starts with \"$OWN\": $name" }

        /** What the app has registered as [name], where [icons] are the library's. */
        internal fun registered(
            name: String,
            icons: Map<String, DSIconSpec>,
        ): DSIconSpec? =
            registered[name] ?: turned[name]?.let { (like, mirror) ->
                drawn.getOrPut(name) { icons.getValue(like.name).let { DSIconSpec(name, mirror, it.solid, it.filled, it.paths) } }
            }
    }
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
    /** Made of filled areas, which are never stroked. Only an app's own glyph can be. */
    internal val shape: Boolean = false,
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
