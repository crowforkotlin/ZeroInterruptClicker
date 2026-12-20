package com.zerointerrupt.clicker.overlay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControlBarLayoutMathTest {

    private fun rect(x: Int, y: Int, w: Int, h: Int) = ControlBarLayoutMath.Rect(x, y, x + w, y + h)

    @Test
    fun overlaps_isTrueOnlyWithinExpandedMargin() {
        val points = listOf(200f to 200f)
        // margin 10 expands [left,right] by 10 on both sides
        assertTrue(ControlBarLayoutMath.overlaps(rect(150, 150, 50, 50), points, 10f))
        assertTrue(ControlBarLayoutMath.overlaps(rect(205, 150, 50, 50), points, 10f))
        assertFalse(ControlBarLayoutMath.overlaps(rect(211, 150, 50, 50), points, 10f))
        assertFalse(ControlBarLayoutMath.overlaps(rect(0, 0, 50, 50), points, 10f))
        assertFalse(ControlBarLayoutMath.overlaps(rect(150, 150, 50, 50), emptyList(), 10f))
    }

    @Test
    fun countOverlaps_countsEachPointOnce() {
        val points = listOf(10f to 10f, 20f to 20f, 300f to 300f)
        assertEquals(2, ControlBarLayoutMath.countOverlaps(rect(0, 0, 50, 50), points, 0f))
        assertEquals(0, ControlBarLayoutMath.countOverlaps(rect(100, 100, 50, 50), points, 0f))
    }

    @Test
    fun findAvoidingPosition_returnsNullWhenAlreadyClear() {
        val result = ControlBarLayoutMath.findAvoidingPosition(
            screenW = 1000, screenH = 2000, barW = 120, barH = 400,
            currentX = 20, currentY = 20,
            points = listOf(800f to 1500f),
            marginPx = 20f, edgeMarginPx = 16, stepPx = 100
        )
        assertNull(result)
        assertNull(
            ControlBarLayoutMath.findAvoidingPosition(
                screenW = 1000, screenH = 2000, barW = 120, barH = 400,
                currentX = 20, currentY = 20, points = emptyList(),
                marginPx = 20f, edgeMarginPx = 16, stepPx = 100
            )
        )
    }

    @Test
    fun findAvoidingPosition_prefersSmallestVerticalShiftOnSameSide() {
        val result = ControlBarLayoutMath.findAvoidingPosition(
            screenW = 1000, screenH = 2000, barW = 120, barH = 400,
            currentX = 20, currentY = 600,
            points = listOf(80f to 800f),
            marginPx = 20f, edgeMarginPx = 16, stepPx = 100
        )
        assertNotNull(result)
        val (x, y) = result!!
        assertFalse(ControlBarLayoutMath.overlaps(rect(x, y, 120, 400), listOf(80f to 800f), 20f))
        // A small local nudge (vertical or horizontal) is preferred over jumping to the other side.
        assertTrue("unexpected jump to $x,$y", kotlin.math.abs(x - 20) <= 120 && kotlin.math.abs(y - 600) <= 400)
    }

    @Test
    fun findAvoidingPosition_switchesToOtherEdgeWhenCurrentSideIsBlocked() {
        // Points cover the whole left half of the screen, forcing the bar to the right side.
        val points = (0..10).flatMap { gx -> (0..20).map { gy -> (gx * 50).toFloat() to (gy * 100).toFloat() } }
        val result = ControlBarLayoutMath.findAvoidingPosition(
            screenW = 1000, screenH = 2000, barW = 120, barH = 300,
            currentX = 16, currentY = 500,
            points = points,
            marginPx = 40f, edgeMarginPx = 16, stepPx = 100
        )
        assertNotNull(result)
        val (x, y) = result!!
        assertTrue("expected right side, got $x", x > 500)
        assertFalse(ControlBarLayoutMath.overlaps(rect(x, y, 120, 300), points, 40f))
    }

    @Test
    fun findAvoidingPosition_respectsInsetsAndScreenBounds() {
        val result = ControlBarLayoutMath.findAvoidingPosition(
            screenW = 600, screenH = 800, barW = 100, barH = 200,
            currentX = 0, currentY = 0,
            points = listOf(50f to 50f),
            marginPx = 10f, edgeMarginPx = 10, stepPx = 50,
            topInsetPx = 40, bottomInsetPx = 30
        )
        assertNotNull(result)
        val (x, y) = result!!
        assertTrue(x in 0..500)
        assertTrue(y in 40..(800 - 30 - 200))
        assertFalse(ControlBarLayoutMath.overlaps(rect(x, y, 100, 200), listOf(50f to 50f), 10f))
    }

    @Test
    fun findAvoidingPosition_givesUpWhenEveryPositionStillOverlaps() {
        // Dense grid of points covering every possible bar position in a small screen.
        val points = (0..40).flatMap { gx -> (0..40).map { gy -> (gx * 10).toFloat() to (gy * 10).toFloat() } }
        val result = ControlBarLayoutMath.findAvoidingPosition(
            screenW = 200, screenH = 200, barW = 100, barH = 100,
            currentX = 0, currentY = 0, points = points,
            marginPx = 20f, edgeMarginPx = 0, stepPx = 25
        )
        assertNull(result)
    }
}
