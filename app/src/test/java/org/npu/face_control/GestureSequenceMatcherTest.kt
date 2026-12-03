package org.npu.face_control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.config.AppConfig
import org.npu.face_control.config.GestureBehavior
import org.npu.face_control.config.GestureProfile

class GestureSequenceMatcherTest {
    private val left = FaceAction.SHAKE_LEFT
    private val down = FaceAction.HEAD_DOWN
    private val blink = FaceAction.DOUBLE_BLINK
    private val shortRule = GestureSequenceRule(listOf(left, down), GestureBehavior.BACK, 700)
    private val longRule = GestureSequenceRule(listOf(left, down, blink), GestureBehavior.CLICK, 1400)

    @Test fun mixedSequenceWaitsForTheLongestMatchAndConsumesTheSteps() {
        val matcher = GestureSequenceMatcher()
        val rules = listOf(shortRule, longRule)
        assertEquals(emptyList<GestureMatch>(), matcher.offer(left, 100, rules))
        assertEquals(emptyList<GestureMatch>(), matcher.offer(down, 450, rules))
        assertEquals(listOf(GestureMatch.Compound(GestureBehavior.CLICK)), matcher.offer(blink, 1700, rules))
        assertNull(matcher.finishExpired(4000))
    }

    @Test fun aCompletedShorterSequenceFiresWhenTheExtraStepNeverArrives() {
        val matcher = GestureSequenceMatcher()
        val rules = listOf(shortRule, longRule)
        matcher.offer(left, 100, rules)
        matcher.offer(down, 450, rules)
        assertNull(matcher.finishExpired(1849))
        assertEquals(GestureMatch.Compound(GestureBehavior.BACK), matcher.finishExpired(1850))
    }

    @Test fun aMismatchReleasesTheSingleGestureAndRechecksTheNewOne() {
        val matcher = GestureSequenceMatcher()
        val rules = listOf(shortRule)
        matcher.offer(left, 100, rules)
        assertEquals(listOf(GestureMatch.Single(left), GestureMatch.Single(blink)), matcher.offer(blink, 500, rules))
        assertNull(matcher.deadline)
    }

    @Test fun expiryAndResetNeverReplayASequence() {
        val matcher = GestureSequenceMatcher()
        matcher.offer(left, 100, listOf(shortRule))
        assertEquals(GestureMatch.Single(left), matcher.finishExpired(800))
        matcher.offer(left, 1000, listOf(shortRule))
        matcher.reset()
        assertNull(matcher.finishExpired(2000))
    }

    @Test fun builtInAlternatingMovementStillTriggersBackInEitherDirection() {
        val right = FaceAction.SHAKE_RIGHT
        val rules = AppConfig.DEFAULT.sequenceRules(GestureProfile.PORTRAIT, false, false)
        for (steps in listOf(listOf(left, right, left, right), listOf(right, left, right, left))) {
            val matcher = GestureSequenceMatcher()
            val events = steps.flatMapIndexed { index, action -> matcher.offer(action, 200L * index, rules) }
            assertEquals(listOf(GestureMatch.Compound(GestureBehavior.BACK)), events)
        }
    }
}
