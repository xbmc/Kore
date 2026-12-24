package org.xbmc.kore.ui.sections.remote

import kotlin.math.abs
import kotlin.math.max

internal enum class RemoteAction {
    LEFT, RIGHT, UP, DOWN, SELECT, CONTEXT, SEEK_BACK, SEEK_FORWARD
}

/**
 * One contact sequence, in dp and milliseconds since the first down. Never queue up motion for
 * after release: a delayed frame can produce at most one additional Kodi step.
 */
internal class RemoteGesture(
    private val width: Float,
    private val height: Float,
    x: Float,
    y: Float,
    longPressMs: Long,
    private val slop: Float,
) {
    private var anchorX = x
    private var anchorY = y
    private var lastStepTime = 0L
    private var direction: RemoteAction? = null
    private var edge: RemoteAction? = null
    private var seeking = false
    private var moved = false

    var done = false
        private set
    var deadline: Long? = longPressMs
        private set

    fun move(x: Float, y: Float, time: Long, fingers: Int = 1): RemoteAction? {
        if (done) return null
        if (fingers != 1 || seeking) {
            deadline = null
            if (fingers != 2 || direction != null) return finish(null)
            if (!seeking) {
                seeking = true
                anchorX = x
                anchorY = y
                return null
            }
            val dx = x - anchorX
            if (abs(y - anchorY) > 24f) return finish(null)
            if (abs(dx) < 36f) return null
            return finish(if (dx > 0) RemoteAction.SEEK_FORWARD else RemoteAction.SEEK_BACK)
        }

        val dx = x - anchorX
        val dy = y - anchorY
        val distance = max(abs(dx), abs(dy))
        if (!moved && distance <= slop) return null
        if (!moved) {
            moved = true
            deadline = null
        }
        val next = when {
            abs(dx) >= abs(dy) -> if (dx > 0) RemoteAction.RIGHT else RemoteAction.LEFT
            else -> if (dy > 0) RemoteAction.DOWN else RemoteAction.UP
        }
        val elapsed = (time - lastStepTime).coerceAtLeast(1)
        // A short initial stroke or reversal moves one item. Fast motion reduces
        // the distance between subsequent steps, up to the dispatch rate limit.
        val threshold = if (next != direction) {
            max(slop, 14f)
        } else {
            val dpPerMs = distance / elapsed
            (48f - 40f * dpPerMs).coerceIn(24f, 48f)
        }
        val step = distance >= threshold && (direction == null || elapsed >= MIN_INTERVAL_MS)
        if (step) {
            direction = next
            anchorX = x
            anchorY = y
            lastStepTime = time
        }

        val atEdge = when (direction) {
            RemoteAction.LEFT -> x <= EDGE
            RemoteAction.RIGHT -> x >= width - EDGE
            RemoteAction.UP -> y <= EDGE
            RemoteAction.DOWN -> y >= height - EDGE
            else -> false
        }
        val newEdge = if (atEdge) direction else null
        if (newEdge != edge) {
            edge = newEdge
            deadline = newEdge?.let { time + EDGE_DELAY_MS }
        }
        return if (step) next else null
    }

    fun timeout(now: Long): RemoteAction? {
        if (now < (deadline ?: return null)) return null
        if (!moved) return finish(RemoteAction.CONTEXT)
        deadline = now + EDGE_REPEAT_MS
        return edge
    }

    fun release(): RemoteAction? =
        finish(if (!done && !moved && !seeking) RemoteAction.SELECT else null)

    private fun finish(action: RemoteAction?): RemoteAction? {
        done = true
        deadline = null
        return action
    }

    private companion object {
        const val EDGE = 24f
        const val MIN_INTERVAL_MS = 32L
        const val EDGE_DELAY_MS = 380L
        const val EDGE_REPEAT_MS = 100L
    }
}
