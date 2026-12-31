package com.example.virtualcompanion.service

/** The part of the character's window that is really needed, as shares of it. The bottom always is. */
data class WindowCut(val left: Float, val right: Float, val top: Float) {
    companion object {
        val WHOLE = WindowCut(0f, 1f, 0f)
    }

    /** Large enough for both. */
    operator fun plus(other: WindowCut) = WindowCut(minOf(left, other.left), maxOf(right, other.right), minOf(top, other.top))
}

/**
 * Brings the real window to the part that is needed. When its left or upper edge moves, the picture inside must move the
 * other way, but Android shows the two up to one picture apart. In one step that would be a flicker, so these edges slide a
 * few pixels with every picture. Meanwhile the size stays as it is, and the window stands out at the right and the bottom.
 */
class SlidingCut {
    private companion object {
        /** Shares of the window per second. Room for a big move is needed soon, but giving it back has time. */
        const val WIDER_SPEED = 0.6f
        const val NARROWER_SPEED = 0.12f

        /** So much more than needed is left as it is, so that the edges move less often. */
        const val KEEP = 0.04f
    }

    var left = 0f
        private set
    var top = 0f
        private set
    var width = 1f
        private set
    var height = 1f
        private set
    private var isSliding = false

    /** The part up to here stays inside the window during the whole slide. */
    private var rightEdge = 1f

    fun step(needed: WindowCut, dt: Float) {
        val toLeft = if (!isSliding && needed.left - left in 0f..KEEP) left else needed.left
        val toTop = if (!isSliding && needed.top - top in 0f..KEEP) top else needed.top
        val right = left + width
        if (toLeft == left && toTop == top) {
            if (isSliding || right - needed.right !in -0.001f..KEEP) width = needed.right - left
            height = 1f - top
            isSliding = false
            return
        }
        if (!isSliding) rightEdge = right
        rightEdge = maxOf(rightEdge, needed.right)
        isSliding = true
        width = grow(width, rightEdge - minOf(left, toLeft))
        height = grow(height, 1f - minOf(top, toTop))
        left = slide(left, toLeft, dt)
        top = slide(top, toTop, dt)
    }

    /** Not for a tiny difference that only comes from rounding. */
    private fun grow(from: Float, to: Float) = if (to > from + 0.001f) to else from

    private fun slide(from: Float, to: Float, dt: Float) =
        if (to < from) maxOf(to, from - WIDER_SPEED * dt) else minOf(to, from + NARROWER_SPEED * dt)
}
