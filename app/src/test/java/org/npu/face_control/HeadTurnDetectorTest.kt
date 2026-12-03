package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.npu.face_control.FaceAnalyzer.FaceAction

class HeadTurnDetectorTest {
    private val detector = HeadTurnDetector()

    private fun read(ratio: Float, time: Long): FaceAction? =
        detector.update(ratio, rightThreshold = .30f, leftThreshold = .70f, now = time)

    @Test
    fun jitterAroundTheRightThresholdDoesNotSwipe() {
        val samples = listOf(.50f, .29f, .31f, .28f, .31f, .29f, .31f, .28f, .50f)
        assertEquals(emptyList<FaceAction>(), samples.mapIndexedNotNull { index, ratio -> read(ratio, index * 33L) })
    }

    @Test
    fun aHeldTurnTriggersOnceEvenWhenItFluctuatesAcrossTheTriggerLine() {
        val samples = listOf(.50f, .26f, .26f, .26f, .31f, .27f, .27f, .27f, .27f, .31f, .27f)
        val actions = samples.mapIndexedNotNull { index, ratio -> read(ratio, index * 40L) }
        assertEquals(listOf(FaceAction.SHAKE_RIGHT), actions)
    }

    @Test
    fun returningToNeutralForLongEnoughAllowsTheNextTurn() {
        val samples = listOf(.50f, .26f, .26f, .26f, .50f, .50f, .50f, .50f, .26f, .26f, .26f)
        val actions = samples.mapIndexedNotNull { index, ratio -> read(ratio, index * 35L) }
        assertEquals(listOf(FaceAction.SHAKE_RIGHT, FaceAction.SHAKE_RIGHT), actions)
    }

    @Test
    fun alternatingDirectionsStillWorkForCompoundGestures() {
        val samples = listOf(.50f) + listOf(.75f, .25f, .75f, .25f).flatMap { turn -> List(3) { turn } }
        assertEquals(
            listOf(FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT, FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT),
            samples.mapIndexedNotNull { index, ratio -> read(ratio, index * 40L) }
        )
    }

    @Test
    fun lostSamplesCannotCompleteAConfirmation() {
        assertNull(read(.26f, 100L))
        detector.interruptSample()
        assertNull(read(.26f, 260L))
        assertEquals(FaceAction.SHAKE_RIGHT, read(.26f, 340L))
    }
}
