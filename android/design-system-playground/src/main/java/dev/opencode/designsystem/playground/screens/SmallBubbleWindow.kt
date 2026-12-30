package dev.opencode.designsystem.playground.screens

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCompositionContext
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.findViewTreeLifecycleOwner
import androidx.lifecycle.findViewTreeViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.findViewTreeSavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.opencode.designsystem.playground.tool.BUBBLE
import dev.opencode.designsystem.playground.tool.BubbleRoom
import dev.opencode.designsystem.playground.tool.BubbleState
import dev.opencode.designsystem.playground.tool.LoneBubble

/**
 * [BubbleWindow] for the versions before Android 13, where a window takes every touch inside it. So it is only a little larger than the
 * closed bubble and moves with it, and it fills the screen while the panel in [content] is open. [room] is the screen's.
 */
@Composable
internal fun SmallBubbleWindow(
    bubble: BubbleState,
    room: BubbleRoom,
    content: @Composable () -> Unit,
) {
    val page = LocalView.current
    val context = LocalContext.current
    val density = LocalDensity.current
    val parent = rememberCompositionContext()
    val drawn by rememberUpdatedState(content)
    val holder = remember { BubbleHolder(context, bubble, density) }
    bubble.room = room
    bubble.isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    DisposableEffect(holder) {
        val manager = context.getSystemService(WindowManager::class.java)
        holder.setViewTreeLifecycleOwner(page.findViewTreeLifecycleOwner())
        holder.setViewTreeViewModelStoreOwner(page.findViewTreeViewModelStoreOwner())
        holder.setViewTreeSavedStateRegistryOwner(page.findViewTreeSavedStateRegistryOwner())
        val inside = ComposeView(context)
        inside.setParentCompositionContext(parent)
        inside.setContent {
            KeysFrom(bubble, holder) {
                // The window gets its new size a little later than the bubble opens or closes.
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val fills = maxWidth > (BUBBLE + SHADOW * 2 + 1).dp
                    if (fills && bubble.isOpen) {
                        drawn()
                    } else {
                        val centre = if (fills) bubble.centre else Offset(maxWidth.value / 2, maxHeight.value / 2)
                        val half = BUBBLE / 2
                        Box(Modifier.absoluteOffset((centre.x - half).dp, (centre.y - half).dp)) { LoneBubble(bubble) }
                    }
                }
            }
        }
        holder.addView(inside)
        manager.addView(holder, holder.place(bubble.drawnAt(room.rest(bubble.place, bubble.isRtl))))
        onDispose { manager.removeViewImmediate(holder) }
    }
    LaunchedEffect(holder, room) {
        val manager = context.getSystemService(WindowManager::class.java)
        snapshotFlow { bubble.drawnAt(room.rest(bubble.place, bubble.isRtl)) to (bubble.isOpen to bubble.hasKeys) }.collect { (centre, _) ->
            if (!bubble.isOpen) bubble.centre = centre
            if (holder.isAttachedToWindow) manager.updateViewLayout(holder, holder.place(centre))
        }
    }
}

/** Hears the finger on the closed bubble in places on the screen, since the window under it moves along. */
@SuppressLint("ViewConstructor")
private class BubbleHolder(
    context: Context,
    private val bubble: BubbleState,
    private val density: Density,
) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var last = Offset.Zero

    fun place(centre: Offset): WindowManager.LayoutParams {
        val opens = bubble.isOpen
        val side = with(density) { (BUBBLE + SHADOW * 2).dp.roundToPx() }
        val size = if (opens) WindowManager.LayoutParams.MATCH_PARENT else side
        val keys = if (opens || bubble.hasKeys) 0 else WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE
        val flags =
            WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED
        return WindowManager
            .LayoutParams(size, size, WindowManager.LayoutParams.TYPE_APPLICATION, flags or keys, PixelFormat.TRANSLUCENT)
            .apply {
                @SuppressLint("RtlHardcoded")
                gravity = Gravity.TOP or Gravity.LEFT
                if (!opens) {
                    with(density) {
                        x = centre.x.dp.roundToPx() - side / 2
                        y = centre.y.dp.roundToPx() - side / 2
                    }
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) fitInsetsTypes = 0
            }
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean = !bubble.isOpen

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        val at = Offset(event.rawX, event.rawY)
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                bubble.touched()
                last = at
            }
            MotionEvent.ACTION_MOVE -> {
                if (!bubble.isHeld && (at - last).getDistance() > slop) bubble.lift()
                if (bubble.isHeld) {
                    bubble.drag((at - last) / density.density)
                    last = at
                }
            }
            MotionEvent.ACTION_UP ->
                if (bubble.isHeld) {
                    // The moves before were partly foretold by the system.
                    bubble.drag((at - last) / density.density)
                    bubble.drop()
                } else {
                    bubble.open(true)
                }
            MotionEvent.ACTION_CANCEL -> bubble.drop()
        }
        return true
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode != KeyEvent.KEYCODE_BACK) return super.dispatchKeyEvent(event)
        if (event.action == KeyEvent.ACTION_UP) {
            if (bubble.isOpen) {
                bubble.open(false)
            } else {
                bubble.hasKeys = false
            }
        }
        return true
    }
}

/** Room for the shadow round the bubble. */
private const val SHADOW = 10
