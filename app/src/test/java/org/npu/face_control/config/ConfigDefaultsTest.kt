package org.npu.face_control.config

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.npu.face_control.FaceAnalyzer.FaceAction

/**
 * 配置层默认值的纯 JVM 单测：保证「默认配置」精确复现改造前的硬编码行为。
 */
class ConfigDefaultsTest {

    @Test
    fun `Chen 版的闭眼阈值使用归一化基线`() {
        assertEquals(0.18f, RuntimeTuning.DEFAULT.eyeThresholdFor(0.30f), 0.001f)
        assertEquals(0.12f, RuntimeTuning.DEFAULT.eyeThresholdFor(0.20f), 0.001f)
        assertEquals(800L, RuntimeTuning.DEFAULT.longBlinkMinMs)
    }

    @Test
    fun `默认竖屏双眨眼开关光标`() {
        assertEquals(GestureBehavior.CLICK, AppConfig.DEFAULT_PORTRAIT[FaceAction.LONG_BLINK])
        assertEquals(GestureBehavior.SWIPE_DOWN, AppConfig.DEFAULT_PORTRAIT[FaceAction.HEAD_DOWN])
        assertEquals(GestureBehavior.SWIPE_UP, AppConfig.DEFAULT_PORTRAIT[FaceAction.LOOK_UP])
        assertEquals(GestureBehavior.SWIPE_LEFT, AppConfig.DEFAULT_PORTRAIT[FaceAction.SHAKE_LEFT])
        assertEquals(GestureBehavior.SWIPE_RIGHT, AppConfig.DEFAULT_PORTRAIT[FaceAction.SHAKE_RIGHT])
        assertEquals(GestureBehavior.PRESS_START, AppConfig.DEFAULT_PORTRAIT[FaceAction.MOUTH_OPEN])
        assertEquals(GestureBehavior.PRESS_END, AppConfig.DEFAULT_PORTRAIT[FaceAction.MOUTH_CLOSE])
        assertEquals(GestureBehavior.ENTER_POINTER,
            AppConfig.DEFAULT.behaviorFor(GestureProfile.PORTRAIT, false, FaceAction.DOUBLE_BLINK))
    }

    @Test
    fun `横屏普通模式支持中心双击和短滑`() {
        assertEquals(GestureBehavior.ENTER_POINTER,
            AppConfig.DEFAULT.behaviorFor(GestureProfile.LANDSCAPE, false, FaceAction.DOUBLE_BLINK))
        assertEquals(GestureBehavior.DOUBLE_CLICK_CENTER, AppConfig.DEFAULT_LANDSCAPE[FaceAction.LONG_BLINK])
        assertEquals(GestureBehavior.VIDEO_SWIPE_LEFT, AppConfig.DEFAULT_LANDSCAPE[FaceAction.SHAKE_LEFT])
        assertEquals(GestureBehavior.VIDEO_SWIPE_RIGHT, AppConfig.DEFAULT_LANDSCAPE[FaceAction.SHAKE_RIGHT])
    }

    @Test
    fun `光标开着时长闭眼直接点击`() {
        assertEquals(GestureBehavior.EXIT_POINTER,
            AppConfig.DEFAULT.behaviorFor(GestureProfile.PORTRAIT, true, FaceAction.DOUBLE_BLINK))
        assertEquals(GestureBehavior.CLICK, AppConfig.DEFAULT_CROSSHAIR[FaceAction.LONG_BLINK])
        assertEquals(GestureBehavior.MOVE_POINTER, AppConfig.DEFAULT_CROSSHAIR[FaceAction.HEAD_DOWN])
    }

    @Test
    fun `自定义灵敏度与手势映射独立生效`() {
        val sensitivity = RuntimeTuning(longBlinkMinMs = 1100L)
        val customPortrait = mapOf(FaceAction.DOUBLE_BLINK to GestureBehavior.CLICK)
        val tuningOnly = AppConfig(
            sensitivity = sensitivity,
            portraitMap = customPortrait,
            customSensitivityEnabled = true
        )
        assertEquals(sensitivity, tuningOnly.effective().sensitivity)
        assertEquals(AppConfig.DEFAULT_PORTRAIT, tuningOnly.effective().portraitMap)

        val mappingsOnly = tuningOnly.copy(customModeEnabled = true, customSensitivityEnabled = false)
        assertEquals(RuntimeTuning.DEFAULT, mappingsOnly.effective().sensitivity)
        assertEquals(customPortrait, mappingsOnly.effective().portraitMap)
    }

    @Test
    fun `复合手势操作独立于自定义映射开关`() {
        val config = AppConfig(horizontalCompound = GestureBehavior.CLICK, verticalCompound = GestureBehavior.BACK)
        assertEquals(GestureBehavior.CLICK, config.effective().horizontalCompound)
        assertEquals(GestureBehavior.BACK, config.effective().verticalCompound)
        assertTrue(config.effective().compoundGesturesEnabled)
    }

    @Test
    fun `three profiles resolve edits independently and respect no action`() {
        val config = AppConfig(customModeEnabled = true)
            .withMapping(GestureProfile.PORTRAIT, FaceAction.HEAD_DOWN, GestureBehavior.NONE)
            .withMapping(GestureProfile.LANDSCAPE, FaceAction.HEAD_DOWN, GestureBehavior.BACK)
            .withMapping(GestureProfile.POINTER, FaceAction.HEAD_DOWN, GestureBehavior.CLICK)
            .effective()

        assertEquals(GestureBehavior.NONE, config.mappedBehavior(GestureProfile.PORTRAIT, FaceAction.HEAD_DOWN))
        assertEquals(GestureBehavior.BACK, config.mappedBehavior(GestureProfile.LANDSCAPE, FaceAction.HEAD_DOWN))
        assertEquals(GestureBehavior.CLICK, config.mappedBehavior(GestureProfile.POINTER, FaceAction.HEAD_DOWN))
        assertEquals(GestureBehavior.SWIPE_UP, config.mappedBehavior(GestureProfile.LANDSCAPE, FaceAction.LOOK_UP))
        assertEquals(GestureBehavior.SWIPE_DOWN, config.copy(customModeEnabled = false).effective()
            .mappedBehavior(GestureProfile.PORTRAIT, FaceAction.HEAD_DOWN))
    }

    @Test
    fun `pointer only moves for directions explicitly mapped to move`() {
        val config = AppConfig(customModeEnabled = true)
            .withMapping(GestureProfile.POINTER, FaceAction.HEAD_DOWN, GestureBehavior.NONE)
            .withMapping(GestureProfile.POINTER, FaceAction.SHAKE_RIGHT, GestureBehavior.CLICK)
            .effective()

        assertEquals(0f, config.pointerMotion(FaceAction.HEAD_DOWN, 1f, GestureProfile.PORTRAIT), 0f)
        assertEquals(0f, config.pointerMotion(FaceAction.SHAKE_RIGHT, 1f, GestureProfile.PORTRAIT), 0f)
        assertEquals(-1f, config.pointerMotion(FaceAction.LOOK_UP, -1f, GestureProfile.PORTRAIT), 0f)
        assertEquals(-1f, config.pointerMotion(FaceAction.SHAKE_LEFT, -1f, GestureProfile.PORTRAIT), 0f)
    }

    @Test
    fun `legacy pointer configuration keeps movement on unset directions`() {
        val saved = mapOf(
            FaceAction.HEAD_DOWN to GestureBehavior.NONE,
            FaceAction.SHAKE_LEFT to GestureBehavior.CLICK,
            FaceAction.LONG_BLINK to GestureBehavior.CLICK
        )
        val migrated = migrateLegacyPointerMap(saved)
        assertEquals(GestureBehavior.MOVE_POINTER, migrated[FaceAction.HEAD_DOWN])
        assertEquals(GestureBehavior.CLICK, migrated[FaceAction.SHAKE_LEFT])
        assertEquals(GestureBehavior.CLICK, migrated[FaceAction.LONG_BLINK])
    }

    @Test
    fun `the current orientation owns both switches and exit takes priority over a click`() {
        val config = AppConfig(
            customModeEnabled = true,
            portraitPointer = PointerGestures(setOf(FaceAction.LONG_BLINK), setOf(FaceAction.MOUTH_OPEN)),
            landscapePointer = PointerGestures(setOf(FaceAction.MOUTH_CLOSE), setOf(FaceAction.LONG_BLINK))
        ).withMapping(GestureProfile.POINTER, FaceAction.MOUTH_OPEN, GestureBehavior.CLICK).effective()

        assertEquals(GestureBehavior.ENTER_POINTER, config.behaviorFor(GestureProfile.PORTRAIT, false, FaceAction.LONG_BLINK))
        assertEquals(GestureBehavior.EXIT_POINTER, config.behaviorFor(GestureProfile.PORTRAIT, true, FaceAction.MOUTH_OPEN))
        assertEquals(GestureBehavior.CLICK, config.behaviorFor(GestureProfile.LANDSCAPE, true, FaceAction.MOUTH_OPEN))
        assertEquals(GestureBehavior.ENTER_POINTER, config.behaviorFor(GestureProfile.LANDSCAPE, false, FaceAction.MOUTH_CLOSE))
        assertEquals(GestureBehavior.EXIT_POINTER, config.behaviorFor(GestureProfile.LANDSCAPE, true, FaceAction.LONG_BLINK))
        assertEquals(GestureBehavior.CLICK, config.behaviorFor(GestureProfile.PORTRAIT, true, FaceAction.LONG_BLINK))
        assertEquals(GestureBehavior.DOUBLE_CLICK_CENTER, config.behaviorFor(GestureProfile.LANDSCAPE, false, FaceAction.LONG_BLINK))
    }

    @Test
    fun `a directional exit does not move the pointer first`() {
        val config = AppConfig(
            customModeEnabled = true,
            portraitPointer = PointerGestures(exit = setOf(FaceAction.SHAKE_LEFT))
        ).effective()
        assertEquals(0f, config.pointerMotion(FaceAction.SHAKE_LEFT, -1f, GestureProfile.PORTRAIT), 0f)
        assertEquals(-1f, config.pointerMotion(FaceAction.SHAKE_LEFT, -1f, GestureProfile.LANDSCAPE), 0f)
    }

    @Test
    fun `a custom sequence is scoped and independent of ordinary mapping toggle`() {
        val steps = listOf(FaceAction.MOUTH_OPEN, FaceAction.HEAD_DOWN, FaceAction.LONG_BLINK)
        val config = AppConfig(customSequences = listOf(CompoundGesture(GestureProfile.LANDSCAPE, steps, GestureBehavior.BACK))).effective()
        assertTrue(config.sequenceRules(GestureProfile.LANDSCAPE, false, false).any { it.steps == steps })
        assertTrue(config.sequenceRules(GestureProfile.PORTRAIT, false, false).none { it.steps == steps })
        assertTrue(config.sequenceRules(GestureProfile.LANDSCAPE, true, false).none { it.steps == steps })
    }

    @Test
    fun `legacy explicit toggles and missing keys retain their original meaning`() {
        val legacy = mapOf(FaceAction.LONG_BLINK to "TOGGLE_CROSSHAIR", FaceAction.DOUBLE_BLINK to "CLICK")
        assertEquals(setOf(FaceAction.LONG_BLINK), legacyPointerTriggers(legacy))
        assertEquals(setOf(FaceAction.DOUBLE_BLINK), legacyPointerTriggers(emptyMap()))
        assertEquals(emptySet<FaceAction>(), legacyPointerTriggers(mapOf(FaceAction.DOUBLE_BLINK to "NONE")))
    }
}
