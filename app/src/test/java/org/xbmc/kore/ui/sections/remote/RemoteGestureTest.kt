package org.xbmc.kore.ui.sections.remote

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.xbmc.kore.ui.sections.remote.RemoteAction.*

class RemoteGestureTest {
    private fun touch() = RemoteGesture(300f, 400f, 150f, 200f, 500, 8f)

    @Test fun tapToleratesJitterAndSelectsOnce() {
        val pad = touch()
        assertNull(pad.move(155f, 194f, 100))
        assertEquals(SELECT, pad.release())
        assertNull(pad.release())
        assertNull(pad.timeout(500))
    }

    @Test fun holdOpensContextMenuWithoutAlsoSelecting() {
        val pad = touch()
        assertNull(pad.timeout(499))
        assertEquals(CONTEXT, pad.timeout(500))
        assertNull(pad.move(230f, 200f, 600))
        assertNull(pad.release())
    }

    @Test fun ambiguousDragDoesNotClickOrLongPress() {
        val pad = touch()
        assertNull(pad.move(160f, 200f, 200))
        assertNull(pad.timeout(500))
        assertNull(pad.release())
    }

    @Test fun dominantAxisCanTurnAndReverseWithoutLifting() {
        val pad = touch()
        assertEquals(RIGHT, pad.move(168f, 207f, 50))
        assertEquals(LEFT, pad.move(152f, 205f, 120))
        assertEquals(UP, pad.move(152f, 180f, 220))
        assertEquals(DOWN, pad.move(155f, 200f, 300))
        assertNull(pad.release())
    }

    @Test fun fasterMotionTakesMoreStepsForTheSameDistance() {
        fun steps(interval: Long): Int {
            val pad = touch()
            return (1..12).count { pad.move(150f + 10f * it, 200f, it * interval) == RIGHT }
        }
        assertEquals(3, steps(100))
        assertEquals(4, steps(20))
    }

    @Test fun fastSamplesAreRateLimitedWithoutACatchUpBurst() {
        val pad = touch()
        assertEquals(UP, pad.move(150f, 180f, 20))
        assertNull(pad.move(150f, 120f, 26))
        assertNull(pad.move(150f, 80f, 40))
        assertEquals(UP, pad.move(150f, 40f, 70))
        assertNull(pad.release())
        assertNull(pad.timeout(1000))
    }

    @Test fun edgeHoldRepeatsOnlyWhileStillAtTheEdge() {
        val pad = touch()
        assertEquals(RIGHT, pad.move(278f, 190f, 200))
        assertNull(pad.timeout(579))
        assertEquals(RIGHT, pad.timeout(580))
        assertNull(pad.timeout(650))
        assertEquals(RIGHT, pad.timeout(680))
        assertNull(pad.move(274f, 191f, 700))
        assertNull(pad.timeout(780))
        assertNull(pad.release())
    }

    @Test fun twoFingerSwipesSeekOnceAndNeverSelect() {
        for (sign in listOf(1, -1)) {
            val pad = touch()
            assertNull(pad.move(150f, 190f, 60, 2))
            val expected = if (sign > 0) SEEK_FORWARD else SEEK_BACK
            assertEquals(expected, pad.move(150f + 40f * sign, 195f, 150, 2))
            assertNull(pad.move(150f, 190f, 180))
            assertNull(pad.release())
        }
    }

    @Test fun strayFingersCancelNavigationAndEdgeRepeat() {
        val pad = touch()
        assertEquals(LEFT, pad.move(12f, 200f, 100))
        assertNull(pad.move(60f, 200f, 110, 2))
        assertNull(pad.timeout(600))
        assertNull(pad.release())
    }

    @Test fun verticalTwoFingerMotionAndPartialReleaseDoNotNavigate() {
        val pad = touch()
        assertNull(pad.move(150f, 200f, 30, 2))
        assertNull(pad.move(150f, 245f, 160, 2))
        assertNull(pad.move(150f, 300f, 200))
        assertNull(pad.release())
    }
}
