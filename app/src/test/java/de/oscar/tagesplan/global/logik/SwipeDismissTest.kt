/* Unit-Tests zu SwipeDismiss. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.SwipeDismiss.swipeTarget
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu SwipeDismiss; die Testnamen beschreiben den jeweiligen Fall. */
class SwipeDismissTest {
    private val width = 1000f
    private val fling = 1000f

    @Test fun smallSlowDragSpringsBack() = assertEquals(0, swipeTarget(100f, 200f, width, fling))

    @Test fun farSlowDragDismissesInDragDirection() {
        assertEquals(1, swipeTarget(250f, 0f, width, fling))
        assertEquals(-1, swipeTarget(-250f, 0f, width, fling))
    }

    @Test fun shortFastSwipeDismisses() {
        assertEquals(1, swipeTarget(30f, 1500f, width, fling))
        assertEquals(-1, swipeTarget(-30f, -1500f, width, fling))
    }

    @Test fun fastFlickBackToCenterCancels() = assertEquals(0, swipeTarget(400f, -2000f, width, fling))

    @Test fun noMovementStays() = assertEquals(0, swipeTarget(0f, 0f, width, fling))
}
