package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Test

class CursorMotionTest {
    @Test fun movementUsesElapsedTime() {
        assertEquals(360f, 25 * cursorDistance(12f, 40L), 0.01f)
        assertEquals(360f, 20 * cursorDistance(12f, 50L), 0.01f)
    }

    @Test fun aStalledFrameDoesNotJumpAcrossTheScreen() {
        assertEquals(36f, cursorDistance(12f, 2000L), 0.01f)
        assertEquals(0f, cursorDistance(12f, -1L), 0.01f)
    }
}
