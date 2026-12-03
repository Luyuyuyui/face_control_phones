package org.npu.face_control

import org.npu.face_control.FaceAnalyzer.FaceAction

/** Confirms head turns once and rearms the same direction only after a stable return to center. */
internal class HeadTurnDetector {
    private var latched: FaceAction? = null
    private var candidate: FaceAction? = null
    private var candidateSince = 0L
    private var neutralSince: Long? = null

    fun update(ratio: Float, rightThreshold: Float, leftThreshold: Float, now: Long): FaceAction? {
        if (!ratio.isFinite()) {
            interruptSample()
            return null
        }

        val releaseLow = CENTER + (rightThreshold - CENTER) * RELEASE_FRACTION
        val releaseHigh = CENTER + (leftThreshold - CENTER) * RELEASE_FRACTION
        if (ratio in releaseLow..releaseHigh) {
            val start = neutralSince ?: now.also { neutralSince = it }
            if (now - start >= NEUTRAL_HOLD_MS) latched = null
        } else {
            neutralSince = null
        }

        val direction = when {
            ratio > leftThreshold -> FaceAction.SHAKE_LEFT
            ratio < rightThreshold -> FaceAction.SHAKE_RIGHT
            else -> null
        }
        if (direction == null || direction == latched) {
            candidate = null
            return null
        }
        if (candidate != direction) {
            candidate = direction
            candidateSince = now
            return null
        }
        if (now - candidateSince < CONFIRM_MS) return null

        latched = direction
        candidate = null
        return direction
    }

    fun interruptSample() {
        candidate = null
        neutralSince = null
    }

    fun reset() {
        interruptSample()
        latched = null
    }

    private companion object {
        const val CENTER = .5f
        const val RELEASE_FRACTION = .45f
        const val CONFIRM_MS = 65L
        const val NEUTRAL_HOLD_MS = 90L
    }
}
