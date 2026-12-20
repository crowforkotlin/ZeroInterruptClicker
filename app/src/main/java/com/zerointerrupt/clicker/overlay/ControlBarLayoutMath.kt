package com.zerointerrupt.clicker.overlay

import kotlin.math.max

/**
 * Pure geometry helpers for keeping the floating control capsule away from click target
 * coordinates so injected touches are never swallowed by the capsule window.
 */
internal object ControlBarLayoutMath {
    data class Rect(val left: Int, val top: Int, val right: Int, val bottom: Int)

    fun countOverlaps(rect: Rect, points: List<Pair<Float, Float>>, marginPx: Float): Int {
        if (points.isEmpty()) return 0
        val left = rect.left - marginPx
        val top = rect.top - marginPx
        val right = rect.right + marginPx
        val bottom = rect.bottom + marginPx
        var count = 0
        for ((px, py) in points) {
            if (px >= left && px <= right && py >= top && py <= bottom) count++
        }
        return count
    }

    fun overlaps(rect: Rect, points: List<Pair<Float, Float>>, marginPx: Float): Boolean =
        countOverlaps(rect, points, marginPx) > 0

    private fun clamp(v: Int, lo: Int, hi: Int): Int = if (lo > hi) lo else v.coerceIn(lo, hi)

    /**
     * Returns a new top-left position for the control bar that covers fewer target points than
     * [currentX]/[currentY], preferring the smallest displacement. Returns null when the current
     * position is already clear or no better position exists.
     */
    fun findAvoidingPosition(
        screenW: Int,
        screenH: Int,
        barW: Int,
        barH: Int,
        currentX: Int,
        currentY: Int,
        points: List<Pair<Float, Float>>,
        marginPx: Float,
        edgeMarginPx: Int,
        stepPx: Int,
        topInsetPx: Int = 0,
        bottomInsetPx: Int = 0
    ): Pair<Int, Int>? {
        if (points.isEmpty()) return null
        val safeBarW = max(1, barW)
        val safeBarH = max(1, barH)
        val maxX = (screenW - safeBarW).coerceAtLeast(0)
        val maxYRaw = (screenH - safeBarH).coerceAtLeast(0)
        val minY = topInsetPx.coerceIn(0, maxYRaw)
        val maxY = (screenH - bottomInsetPx - safeBarH).coerceIn(minY, maxYRaw)
        val curX = currentX.coerceIn(0, maxX)
        val curY = currentY.coerceIn(minY, maxY)
        val currentRect = Rect(curX, curY, curX + safeBarW, curY + safeBarH)
        val currentOverlaps = countOverlaps(currentRect, points, marginPx)
        if (currentOverlaps == 0) return null

        val step = max(1, stepPx)
        val xCandidates = LinkedHashSet<Int>()
        xCandidates += curX
        xCandidates += edgeMarginPx.coerceIn(0, maxX)
        xCandidates += (maxX - edgeMarginPx).coerceIn(0, maxX)
        var gx = edgeMarginPx.coerceIn(0, maxX)
        while (gx <= maxX) {
            xCandidates += gx
            gx += step
        }
        xCandidates += maxX

        val yCandidates = ArrayList<Int>()
        var gy = minY
        while (gy <= maxY) {
            yCandidates += gy
            gy += step
        }
        if (yCandidates.isEmpty() || yCandidates.last() != maxY) yCandidates += maxY
        yCandidates += curY

        var bestCount = currentOverlaps
        var bestX = curX
        var bestY = curY
        var bestDist = Long.MAX_VALUE
        for (cx in xCandidates) {
            for (cy in yCandidates) {
                if (cx == curX && cy == curY) continue
                val rect = Rect(cx, cy, cx + safeBarW, cy + safeBarH)
                val cnt = countOverlaps(rect, points, marginPx)
                if (cnt > bestCount) continue
                val dx = (cx - curX).toLong()
                val dy = (cy - curY).toLong()
                val dist = dx * dx + dy * dy
                if (cnt < bestCount || dist < bestDist) {
                    bestCount = cnt
                    bestX = cx
                    bestY = cy
                    bestDist = dist
                }
            }
        }
        if (bestCount >= currentOverlaps) return null
        return bestX to bestY
    }
}
