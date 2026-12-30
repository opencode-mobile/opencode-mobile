package dev.opencode.designsystem.draw

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.node.CompositionLocalConsumerModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.TraversableNode
import androidx.compose.ui.node.TraversableNode.Companion.TraverseDescendantsAction
import androidx.compose.ui.node.currentValueOf
import androidx.compose.ui.node.traverseAncestors
import androidx.compose.ui.node.traverseDescendants
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.platform.LocalInputModeManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Goes round a screen or an overlay. When what has the focus is taken away, the focus goes to the next control in reading order, to
 * the one before it when there is none after, and without any to the part that scrolls: rule 8 of "Keyboard focus" in the spec's
 * README. A component that has a better place says so with [claimFocus]. Inside another one it leaves that to the outer one.
 */
internal fun Modifier.passesFocusOn(): Modifier = this then PassesFocusOnElement

private data object PassesFocusOnElement : ModifierNodeElement<PassesFocusOnNode>() {
    override fun create() = PassesFocusOnNode()

    override fun update(node: PassesFocusOnNode) = Unit

    override fun InspectorInfo.inspectableProperties() {
        name = "passesFocusOn"
    }
}

private data object PassesFocusOnKey

/** How often a component has said itself where the focus goes. Only the main thread counts. */
private var claims = 0

/** To be called by what moves the focus from something that goes to a place of its own choice. */
internal fun claimFocus() {
    claims++
}

internal class PassesFocusOnNode :
    Modifier.Node(),
    TraversableNode,
    CompositionLocalConsumerModifierNode {
    override val traverseKey: Any = PassesFocusOnKey

    private var focused: FocusShapeNode? = null
    private var controls = emptyList<FocusShapeNode>()
    private var claimed = 0
    private var passing: Job? = null

    /** Notes that [shape] has the focus, and what is round it. */
    fun lands(shape: FocusShapeNode) {
        focused = shape
        controls = controls()
        claimed = claims
    }

    /** Called when [shape] loses the focus or goes. */
    fun leaves(shape: FocusShapeNode) {
        if (passing?.isActive == true || shape !in controls || !isAttached) return
        val before = controls.takeWhile { it !== shape }
        val since = claimed
        passing =
            coroutineScope.launch {
                // By then it is known whether it has only passed the focus on, and Android has given the focus to the first control.
                settle()
                if (shape.canTake || claims != since) return@launch
                if (currentValueOf(LocalInputModeManager).inputMode == InputMode.Keyboard) pass(before, since)
            }
    }

    private suspend fun pass(
        before: List<FocusShapeNode>,
        since: Int,
    ) {
        val now = controls()
        val last = before.lastOrNull { it in now }
        val from = now.indexOf(last) + 1
        // Someone has put it elsewhere meanwhile.
        if (focused?.canTake == true && focused?.hasFocus == true && focused !== now.firstOrNull()) return
        val next = nextInOrder(now, from).firstOrNull { it.focus() }
        if (next == null) {
            stop()?.let {
                it.isAsked = true
                holdFocus({ it.isFocused }) { it.focus.requestFocus() }
            }
            return
        }
        repeat(FRAMES_TO_STAY) {
            withFrameNanos {}
            if (claims != since || next.hasFocus) return@repeat
            if (focused !== now.first()) return
            next.focus()
        }
    }

    private fun controls(): List<FocusShapeNode> =
        buildList {
            traverseDescendants(FocusShapeKey) { node ->
                if (node is FocusShapeNode && node.canTake) add(node)
                TraverseDescendantsAction.ContinueTraversal
            }
        }

    private fun stop(): ScrollStop? {
        var found: ScrollStop? = null
        traverseDescendants(ShowsFocusKey) { node ->
            found = (node as? ShowsFocusNode)?.stop
            if (found == null) TraverseDescendantsAction.ContinueTraversal else TraverseDescendantsAction.CancelTraversal
        }
        return found
    }
}

/** [all] in the order in which they are asked to take a focus that was just before the one at [from]: those after it, then back. */
internal fun <T> nextInOrder(
    all: List<T>,
    from: Int,
): List<T> = all.drop(from) + all.take(from).asReversed()

/** The outermost [passesFocusOn] round this. */
internal fun FocusShapeNode.passer(): PassesFocusOnNode? {
    var found: PassesFocusOnNode? = null
    traverseAncestors(PassesFocusOnKey) {
        found = it as PassesFocusOnNode
        true
    }
    return found
}

private const val FRAMES_TO_STAY = 10

/** Finds the selected row inside [modifier]. */
internal class ChosenRow {
    internal var node: ChosenRowNode? = null
    val modifier: Modifier = ChosenRowElement(this)

    fun find(): FocusShapeNode? {
        val node = node?.takeIf { it.isAttached } ?: return null
        var found: FocusShapeNode? = null
        node.traverseDescendants(FocusShapeKey) {
            if ((it as FocusShapeNode).isChosen) found = it
            if (found == null) TraverseDescendantsAction.ContinueTraversal else TraverseDescendantsAction.CancelTraversal
        }
        return found
    }
}

private data class ChosenRowElement(
    val row: ChosenRow,
) : ModifierNodeElement<ChosenRowNode>() {
    override fun create() = ChosenRowNode().also { row.node = it }

    override fun update(node: ChosenRowNode) {
        row.node = node
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "chosenRow"
    }
}

internal class ChosenRowNode : Modifier.Node()
