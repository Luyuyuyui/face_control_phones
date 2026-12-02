package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HeadGestureSequenceTest {
    @Test fun fourAlternatingSegmentsEmitOnlyTheCompoundGesture() {
        val sequence = HeadGestureSequence()
        val singles = mutableListOf<Int>()
        var compounds = 0
        listOf(-1, 0, 1, 0, -1, 0, 1, 0).forEachIndexed { index, direction ->
            sequence.update(direction, index * 100L, 650L, { singles.add(it) }, { compounds++ })
        }
        sequence.update(0, 1500L, 650L, { singles.add(it) }, { compounds++ })
        assertEquals(1, compounds)
        assertEquals(emptyList<Int>(), singles)
    }

    @Test fun holdingOneDirectionTriggersOneSingleGesture() {
        val sequence = HeadGestureSequence()
        val singles = mutableListOf<Int>()
        repeat(25) { index ->
            sequence.update(1, index * 100L, 650L, { singles.add(it) }, { error("Unexpected compound gesture") })
        }
        assertEquals(listOf(1), singles)
    }

    @Test fun resetDropsIncompleteGestures() {
        val sequence = HeadGestureSequence()
        val singles = mutableListOf<Int>()
        sequence.update(-1, 0L, 650L, { singles.add(it) }, {})
        sequence.reset()
        sequence.update(0, 1000L, 650L, { singles.add(it) }, {})
        assertEquals(emptyList<Int>(), singles)
    }

    @Test fun rotationsDistinguishBothLandscapeDirectionsAndKeepStableBetweenThem() {
        assertEquals(0, cameraRotationFromAngle(0))
        assertEquals(3, cameraRotationFromAngle(90))
        assertEquals(2, cameraRotationFromAngle(180))
        assertEquals(1, cameraRotationFromAngle(270))
        assertEquals(0, cameraRotationFromAngle(359))
        assertNull(cameraRotationFromAngle(45))
        assertNull(cameraRotationFromAngle(-1))
    }
}
