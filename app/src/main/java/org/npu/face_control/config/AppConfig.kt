package org.npu.face_control.config

import org.npu.face_control.FaceAnalyzer.FaceAction

/**
 * 完整应用配置：自定义模式开关 + 灵敏度 + 三张手势映射表（竖屏 / 横屏 / 准心）。
 * 未开启自定义映射时，使用内置光标手势。
 */
data class AppConfig(
    val customModeEnabled: Boolean = false,
    val sensitivity: RuntimeTuning = RuntimeTuning.DEFAULT,
    val portraitMap: Map<FaceAction, GestureBehavior> = DEFAULT_PORTRAIT,
    val landscapeMap: Map<FaceAction, GestureBehavior> = DEFAULT_LANDSCAPE,
    val crosshairMap: Map<FaceAction, GestureBehavior> = DEFAULT_CROSSHAIR,
    val customSensitivityEnabled: Boolean = customModeEnabled,
    val compoundGesturesEnabled: Boolean = true,
    val horizontalCompound: GestureBehavior = GestureBehavior.BACK,
    val verticalCompound: GestureBehavior = GestureBehavior.TOGGLE_PAUSE
) {
    fun effective(): AppConfig {
        val mappings = if (customModeEnabled) this else DEFAULT
        return mappings.copy(
            sensitivity = if (customSensitivityEnabled) sensitivity else RuntimeTuning.DEFAULT,
            customSensitivityEnabled = customSensitivityEnabled,
            compoundGesturesEnabled = compoundGesturesEnabled,
            horizontalCompound = horizontalCompound,
            verticalCompound = verticalCompound
        )
    }

    companion object {
        /** 竖屏默认映射 */
        val DEFAULT_PORTRAIT: Map<FaceAction, GestureBehavior> = mapOf(
            FaceAction.DOUBLE_BLINK to GestureBehavior.TOGGLE_CROSSHAIR,
            FaceAction.LONG_BLINK to GestureBehavior.CLICK,
            FaceAction.HEAD_DOWN to GestureBehavior.SWIPE_DOWN,
            FaceAction.LOOK_UP to GestureBehavior.SWIPE_UP,
            FaceAction.SHAKE_LEFT to GestureBehavior.SWIPE_LEFT,
            FaceAction.SHAKE_RIGHT to GestureBehavior.SWIPE_RIGHT,
            FaceAction.MOUTH_OPEN to GestureBehavior.PRESS_START,
            FaceAction.MOUTH_CLOSE to GestureBehavior.PRESS_END,
            FaceAction.BLINK to GestureBehavior.NONE
        )

        /** 横屏普通模式允许尝试播放器的中心双击快捷操作。 */
        val DEFAULT_LANDSCAPE: Map<FaceAction, GestureBehavior> =
            DEFAULT_PORTRAIT + mapOf(
                FaceAction.SHAKE_LEFT to GestureBehavior.VIDEO_SWIPE_LEFT,
                FaceAction.SHAKE_RIGHT to GestureBehavior.VIDEO_SWIPE_RIGHT,
                FaceAction.LONG_BLINK to GestureBehavior.DOUBLE_CLICK_CENTER
            )

        /** 光标模式内直接点击当前光标尖端。 */
        val DEFAULT_CROSSHAIR: Map<FaceAction, GestureBehavior> = mapOf(
            FaceAction.DOUBLE_BLINK to GestureBehavior.TOGGLE_CROSSHAIR,
            FaceAction.LONG_BLINK to GestureBehavior.CLICK,
            FaceAction.HEAD_DOWN to GestureBehavior.NONE,
            FaceAction.LOOK_UP to GestureBehavior.NONE,
            FaceAction.SHAKE_LEFT to GestureBehavior.NONE,
            FaceAction.SHAKE_RIGHT to GestureBehavior.NONE,
            FaceAction.MOUTH_OPEN to GestureBehavior.NONE,
            FaceAction.MOUTH_CLOSE to GestureBehavior.NONE,
            FaceAction.BLINK to GestureBehavior.NONE
        )

        /** 完整默认配置（依赖上面的默认映射表，必须声明在它们之后，否则初始化时会拿到 null） */
        val DEFAULT = AppConfig()
    }
}
