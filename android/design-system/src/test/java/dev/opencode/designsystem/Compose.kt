package dev.opencode.designsystem

import androidx.compose.runtime.AbstractApplier
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Composition
import androidx.compose.runtime.Recomposer
import kotlin.coroutines.EmptyCoroutineContext

/** Runs [content] once, for composables that emit no UI. */
internal fun compose(content: @Composable () -> Unit) {
    val composition = Composition(NoNodes, Recomposer(EmptyCoroutineContext))
    composition.setContent(content)
    composition.dispose()
}

private object NoNodes : AbstractApplier<Unit>(Unit) {
    override fun insertTopDown(
        index: Int,
        instance: Unit,
    ) = Unit

    override fun insertBottomUp(
        index: Int,
        instance: Unit,
    ) = Unit

    override fun remove(
        index: Int,
        count: Int,
    ) = Unit

    override fun move(
        from: Int,
        to: Int,
        count: Int,
    ) = Unit

    override fun onClear() = Unit
}
