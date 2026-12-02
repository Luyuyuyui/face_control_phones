package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CursorMotionTest {
    @Test fun neutralHeadPositionIsPersonalized() {
        assertEquals(0f, pointerDirection(.63f, .63f, .45f, .55f), .01f)
        assertEquals(-1f, pointerDirection(.51f, .63f, .45f, .55f), .01f)
        assertEquals(1f, pointerDirection(.72f, .63f, .45f, .55f), .01f)
    }

    @Test fun pointerLongBlinkWaitsForReopenAndIgnoresShortBlinks() {
        assertFalse(longBlinkIsReady(1200L, 800L, confirmOnReopen = true, eyesClosed = true))
        assertFalse(longBlinkIsReady(150L, 800L, confirmOnReopen = true, eyesClosed = false))
        assertTrue(longBlinkIsReady(800L, 800L, confirmOnReopen = true, eyesClosed = false))
        assertTrue(longBlinkIsReady(800L, 800L, confirmOnReopen = false, eyesClosed = true))
    }

    @Test fun movementUsesElapsedTime() {
        assertEquals(360f, 25 * cursorDistance(12f, 40L), 0.01f)
        assertEquals(360f, 20 * cursorDistance(12f, 50L), 0.01f)
    }

    @Test fun aStalledFrameDoesNotJumpAcrossTheScreen() {
        assertEquals(36f, cursorDistance(12f, 2000L), 0.01f)
        assertEquals(0f, cursorDistance(12f, -1L), 0.01f)
    }
}
