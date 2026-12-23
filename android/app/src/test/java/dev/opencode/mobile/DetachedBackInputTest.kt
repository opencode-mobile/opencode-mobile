package dev.opencode.mobile

import androidx.navigationevent.DirectNavigationEventInput
import androidx.navigationevent.NavigationEvent
import org.junit.Test

/** Guards the navigationevent version: before 1.2.0 each of these calls threw and crashed the app (#1363). */
class DetachedBackInputTest {
    private val input = DirectNavigationEventInput()

    @Test
    fun backStartedOnADetachedInputIsIgnored() = input.backStarted(NavigationEvent())

    @Test
    fun backProgressedOnADetachedInputIsIgnored() = input.backProgressed(NavigationEvent())

    @Test
    fun backCancelledOnADetachedInputIsIgnored() = input.backCancelled()

    @Test
    fun backCompletedOnADetachedInputIsIgnored() = input.backCompleted()
}
