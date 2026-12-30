package dev.opencode.designsystem.components.data

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollDispatcher
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.IntrinsicMeasurable
import androidx.compose.ui.layout.IntrinsicMeasureScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.LayoutModifier
import androidx.compose.ui.layout.Measurable
import androidx.compose.ui.layout.MeasureResult
import androidx.compose.ui.layout.MeasureScope
import androidx.compose.ui.node.GlobalPositionAwareModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.requireLayoutCoordinates
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.relocation.BringIntoViewModifierNode
import androidx.compose.ui.relocation.bringIntoView
import androidx.compose.ui.semantics.collapse
import androidx.compose.ui.semantics.expand
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import dev.opencode.designsystem.components.actions.DSButton
import dev.opencode.designsystem.components.actions.DSButtonEmphasis
import dev.opencode.designsystem.components.actions.DSButtonSize
import dev.opencode.designsystem.components.feedback.animationsAreOff
import dev.opencode.designsystem.draw.FocusShapeKey
import dev.opencode.designsystem.draw.FocusShapeNode
import dev.opencode.designsystem.draw.Lines
import dev.opencode.designsystem.draw.ReadableNode
import dev.opencode.designsystem.draw.WordsKey
import dev.opencode.designsystem.draw.claimFocus
import dev.opencode.designsystem.draw.outset
import dev.opencode.designsystem.draw.settle
import dev.opencode.designsystem.theme.DSTheme
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

enum class DSClampedContentHeight { short, regular, tall }

/** [DSClampedContent] that remembers by itself whether it is open. */
@Composable
fun DSClampedContent(
    moreLabel: String,
    modifier: Modifier = Modifier,
    height: DSClampedContentHeight = DSClampedContentHeight.regular,
    lessLabel: String? = null,
    content: @Composable () -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    DSClampedContent(moreLabel, expanded, { expanded = it }, modifier, height, lessLabel, content)
}

/**
 * [content] cut at a [height] that grows with the text size, and under it a button that shows the rest: [moreLabel], and then [lessLabel]
 * or no button. Content that is hardly taller than that shows whole. Whoever leads to a place in the hidden part, as a search does, sets
 * [expanded]. What is cut off takes no focus and no taps.
 */
@Composable
fun DSClampedContent(
    moreLabel: String,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    height: DSClampedContentHeight = DSClampedContentHeight.regular,
    lessLabel: String? = null,
    content: @Composable () -> Unit,
) {
    val style = DSTheme.component("clampedContent")
    val density = LocalDensity.current
    val touches =
        when (height) {
            DSClampedContentHeight.short -> 2
            DSClampedContentHeight.regular -> 4
            DSClampedContentHeight.tall -> 8
        }
    val limit = with(density) { (DSTheme.size.touch * touches * fontScale).roundToPx() }
    val spare = with(density) { (DSTheme.size.touch / 2).roundToPx() }
    val fades = style.option("cut") == "fade"
    val clamp = remember { Clamp(expanded) }
    val scope = rememberCoroutineScope()
    val still = animationsAreOff()
    val motion = DSTheme.motion
    val dispatcher = remember { NestedScrollDispatcher() }
    LaunchedEffect(expanded) {
        val goal = if (expanded) 1f else 0f
        if (clamp.open == goal) return@LaunchedEffect
        // The button stays where it is on the screen: the page takes back what goes above it.
        val moves = { value: Float ->
            val was = clamp.shown()
            clamp.open = value
            val gone = was - clamp.shown()
            if (gone > 0) dispatcher.dispatchPostScroll(Offset.Zero, Offset(0f, gone.toFloat()), NestedScrollSource.SideEffect)
        }
        if (still || !clamp.isMeasured) moves(goal) else Animatable(clamp.open).animateTo(goal, motion.standardSpec()) { moves(value) }
    }
    Column(modifier.fillMaxWidth()) {
        val fade = DSTheme.space.xxl
        Box(
            Modifier
                .fillMaxWidth()
                .nestedScroll(NoConnection, dispatcher)
                .then(if (clamp.isCut) Modifier.clipToBounds() else Modifier)
                .then(if (clamp.isCut && fades) Modifier.fadesOut { fade.toPx() * (1 - clamp.open) } else Modifier)
                .then(ClampRoom(clamp, limit, spare, byLines = !fades))
                .then(ClampElement(clamp)),
        ) { content() }
        if (clamp.isLong && (!expanded || lessLabel != null)) {
            val button = DSTheme.component("button")
            // A button without a shape has its words on the text edge.
            val hangs = style.option("align") == "start" && button.option("tertiaryFill") in setOf("ghost", "underline")
            val out = if (hangs) button.space("padX") else DSTheme.space.none
            val act = {
                if (!expanded && lessLabel == null) clamp.givesFocusAway { scope.launch { it() } }
                onExpandedChange(!expanded)
            }
            DSButton(
                label = if (expanded) lessLabel.orEmpty() else moreLabel,
                onClick = act,
                modifier =
                    Modifier
                        .align(if (style.option("align") == "center") Alignment.CenterHorizontally else Alignment.Start)
                        .padding(top = DSTheme.space.xs)
                        .outset(start = out)
                        .focusRequester(clamp.button)
                        .onFocusChanged { clamp.buttonFocus(it.hasFocus) { scope.launch { it() } } }
                        .semantics {
                            val does = {
                                act()
                                true
                            }
                            if (expanded) collapse(action = does) else expand(action = does)
                        },
                emphasis = DSButtonEmphasis.tertiary,
                size = DSButtonSize.compact,
            )
        }
    }
}

/** Fades the drawing itself out, whatever is behind it, over the last [reach] of what shows. */
private fun Modifier.fadesOut(reach: Density.() -> Float): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val over = reach()
        val end = size.height
        if (over > 0f) {
            val brush = Brush.verticalGradient(listOf(Color.Black, Color.Transparent), startY = end - over, endY = end)
            drawRect(brush, blendMode = BlendMode.DstIn)
        }
    }

/** Cuts the content. Only measuring notes how high it is: a parent that asks first gets an answer and changes nothing. */
private data class ClampRoom(
    val clamp: Clamp,
    val limit: Int,
    val spare: Int,
    val byLines: Boolean,
) : LayoutModifier {
    override fun MeasureScope.measure(
        measurable: Measurable,
        constraints: Constraints,
    ): MeasureResult {
        val whole = measurable.measure(constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity))
        clamp.measured(whole.height, limit, spare, byLines)
        return layout(whole.width, clamp.shown()) { whole.place(0, 0) }
    }

    override fun IntrinsicMeasureScope.minIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.minIntrinsicWidth(Constraints.Infinity)

    override fun IntrinsicMeasureScope.maxIntrinsicWidth(
        measurable: IntrinsicMeasurable,
        height: Int,
    ): Int = measurable.maxIntrinsicWidth(Constraints.Infinity)

    override fun IntrinsicMeasureScope.minIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = clamp.wouldShow(measurable.minIntrinsicHeight(width), limit, spare)

    override fun IntrinsicMeasureScope.maxIntrinsicHeight(
        measurable: IntrinsicMeasurable,
        width: Int,
    ): Int = clamp.wouldShow(measurable.maxIntrinsicHeight(width), limit, spare)
}

private object NoConnection : NestedScrollConnection

/** How much of the content shows, and where the focus goes at the cut. */
@Stable
internal class Clamp(
    startsOpen: Boolean,
) {
    /** 0 while cut and 1 while open. */
    var open by mutableFloatStateOf(if (startsOpen) 1f else 0f)
    private var whole by mutableIntStateOf(0)
    private var cut by mutableIntStateOf(0)

    /** Where the last whole line ends, once the lines have their places. */
    private var lineEnd by mutableIntStateOf(0)
    private var limit = 0
    var isMeasured = false
        private set
    var isLong by mutableStateOf(false)
        private set
    private var byLines = false
    val button = FocusRequester()
    private var node: ClampNode? = null

    val isCut: Boolean get() = isLong && open < 1f

    fun measured(
        height: Int,
        limit: Int,
        spare: Int,
        byLines: Boolean,
    ) {
        whole = height
        this.limit = limit
        this.byLines = byLines
        isLong = isTooLong(height, limit, spare)
        cut = if (byLines && lineEnd in 1..limit) lineEnd else limit
        isMeasured = true
    }

    /** How much of content [height] high would show. It does not look at the lines, so it is at most one line too high. */
    fun wouldShow(
        height: Int,
        limit: Int,
        spare: Int,
    ): Int = if (isTooLong(height, limit, spare)) (limit + (height - limit) * open).roundToInt() else height

    fun shown(): Int = if (isLong) (cut + (whole - cut) * open).roundToInt() else whole

    /** Called when the lines of the content have their places. */
    fun placed(lines: () -> List<Lines>) {
        if (byLines && isLong) lineEnd = lastWholeLine(lines(), limit)
    }

    /** The button has just had the focus, so that what comes next goes back from it. */
    private var fromButton = false

    fun buttonFocus(
        has: Boolean,
        launch: (suspend () -> Unit) -> Unit,
    ) {
        if (has) {
            fromButton = true
        } else if (fromButton) {
            launch {
                settle()
                fromButton = false
            }
        }
    }

    /** Whether something down to [bottom] is cut off. */
    fun hides(bottom: Float): Boolean = isCut && bottom > cut + 1

    /** Something that is cut off got the focus: it goes to the button, or when it came from there to the last control that shows. */
    fun passFocusOn() {
        val before = if (fromButton) node?.controls()?.lastOrNull { !hides(it.second) }?.first else null
        claimFocus()
        if (before == null || !before.focus()) button.requestFocus()
    }

    /** The button goes. The first control that was hidden has the focus after it, when there is one. */
    fun givesFocusAway(launch: (suspend () -> Unit) -> Unit) {
        if (!fromButton) return
        val next = node?.controls()?.firstOrNull { hides(it.second) }?.first ?: return
        claimFocus()
        launch {
            settle()
            next.focus()
        }
    }

    fun belongsTo(node: ClampNode?) {
        this.node = node
    }
}

/** Whether content [height] high is cut at [limit]: not when that would hide [spare] or less. */
internal fun isTooLong(
    height: Int,
    limit: Int,
    spare: Int,
): Boolean = height > limit + spare

/** The end of the last of [lines] that shows whole above [limit], or [limit] where there is none. */
internal fun lastWholeLine(
    lines: List<Lines>,
    limit: Int,
): Int {
    var end = limit.toFloat()
    // Words beside each other do not end together: none of them may be cut.
    while (true) {
        val cut = lines.filter { it.top < end && it.bottom > end + 1 }.minOfOrNull { it.top } ?: break
        end = cut
    }
    val last = lines.filter { it.bottom <= end + 1 }.maxOfOrNull { it.bottom } ?: return limit
    return last.roundToInt().coerceAtMost(limit)
}

private data class ClampElement(
    val clamp: Clamp,
) : ModifierNodeElement<ClampNode>() {
    override fun create() = ClampNode(clamp)

    override fun update(node: ClampNode) {
        node.clamp = clamp
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "clamp"
    }
}

/** Knows where the lines and the controls of the content are. */
internal class ClampNode(
    var clamp: Clamp,
) : Modifier.Node(),
    GlobalPositionAwareModifierNode,
    BringIntoViewModifierNode {
    private var passing: Job? = null

    override fun onAttach() = clamp.belongsTo(this)

    override fun onDetach() = clamp.belongsTo(null)

    override fun onGloballyPositioned(coordinates: LayoutCoordinates) {
        clamp.placed {
            buildList {
                traverseDescendants(WordsKey) {
                    (it as ReadableNode).eachLineIn(coordinates)?.let(::addAll)
                    TraverseDescendantsAction.ContinueTraversal
                }
            }
        }
    }

    /** The controls in the content with where each ends. */
    fun controls(): List<Pair<FocusShapeNode, Float>> =
        buildList {
            val own = requireLayoutCoordinates()
            traverseDescendants(FocusShapeKey) {
                it as FocusShapeNode
                val at = it.requireLayoutCoordinates()
                if (it.canTake && at.isAttached) add(it to own.localPositionOf(at, Offset.Zero).y + at.size.height)
                TraverseDescendantsAction.ContinueTraversal
            }
        }

    override suspend fun bringIntoView(
        childCoordinates: LayoutCoordinates,
        boundsProvider: () -> Rect?,
    ) {
        val shape = {
            if (isAttached && childCoordinates.isAttached) {
                boundsProvider()?.translate(requireLayoutCoordinates().localPositionOf(childCoordinates, Offset.Zero))
            } else {
                null
            }
        }
        if (clamp.hides(shape()?.bottom ?: 0f)) {
            if (passing?.isActive != true) passing = coroutineScope.launch { clamp.passFocusOn() }
            return
        }
        bringIntoView(shape)
    }
}
