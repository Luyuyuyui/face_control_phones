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
        assertEquals(GestureBehavior.TOGGLE_CROSSHAIR, AppConfig.DEFAULT_PORTRAIT[FaceAction.DOUBLE_BLINK])
    }

    @Test
    fun `横屏普通模式支持中心双击和短滑`() {
        assertEquals(GestureBehavior.TOGGLE_CROSSHAIR, AppConfig.DEFAULT_LANDSCAPE[FaceAction.DOUBLE_BLINK])
        assertEquals(GestureBehavior.DOUBLE_CLICK_CENTER, AppConfig.DEFAULT_LANDSCAPE[FaceAction.LONG_BLINK])
        assertEquals(GestureBehavior.VIDEO_SWIPE_LEFT, AppConfig.DEFAULT_LANDSCAPE[FaceAction.SHAKE_LEFT])
        assertEquals(GestureBehavior.VIDEO_SWIPE_RIGHT, AppConfig.DEFAULT_LANDSCAPE[FaceAction.SHAKE_RIGHT])
    }

    @Test
    fun `光标开着时长闭眼直接点击`() {
        assertEquals(GestureBehavior.TOGGLE_CROSSHAIR, AppConfig.DEFAULT_CROSSHAIR[FaceAction.DOUBLE_BLINK])
        assertEquals(GestureBehavior.CLICK, AppConfig.DEFAULT_CROSSHAIR[FaceAction.LONG_BLINK])
        assertEquals(GestureBehavior.NONE, AppConfig.DEFAULT_CROSSHAIR[FaceAction.HEAD_DOWN])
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
}
