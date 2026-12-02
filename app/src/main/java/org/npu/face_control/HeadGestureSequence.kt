package org.npu.face_control

/** Recognizes four alternating directional segments, within a time window. */
internal class HeadGestureSequence {
    private var currentDirection = 0
    private var firstDirection = 0
    private var lastDirection = 0
    private var segments = 0
    private var lastSegmentAt = 0L

    fun update(direction: Int, now: Long, onSingle: (Int) -> Unit, onSequence: () -> Unit) {
        if (segments > 0 && now - lastSegmentAt >= SEGMENT_WINDOW_MS) {
            val single = firstDirection
            segments = 0
            onSingle(single)
        }
        if (direction == currentDirection) return
        currentDirection = direction
        if (direction == 0) return

        if (segments == 0 || direction == lastDirection) {
            if (segments > 0) onSingle(firstDirection)
            firstDirection = direction
            segments = 0
        }
        lastDirection = direction
        lastSegmentAt = now
        if (++segments == 4) {
            segments = 0
            onSequence()
        }
    }

    fun reset() {
        currentDirection = 0
        segments = 0
    }

    private companion object {
        const val SEGMENT_WINDOW_MS = 650L
    }
}

/** CameraX target rotation in quarter turns. Retain the previous value near a diagonal. */
internal fun cameraRotationFromAngle(angle: Int): Int? {
    if (angle !in 0..359 || angle % 90 in 36..54) return null
    return (4 - (angle + 45) / 90) % 4
}
