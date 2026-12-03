package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CameraRotationTest {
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
