package org.npu.face_control.config

import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.GestureSequenceRule

enum class GestureProfile {
    PORTRAIT, LANDSCAPE, POINTER
}

internal val configurableActions = listOf(
    FaceAction.DOUBLE_BLINK, FaceAction.LONG_BLINK, FaceAction.HEAD_DOWN, FaceAction.LOOK_UP,
    FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT, FaceAction.MOUTH_OPEN, FaceAction.MOUTH_CLOSE
)

internal val pointerDirections = setOf(
    FaceAction.HEAD_DOWN, FaceAction.LOOK_UP, FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT
)

data class PointerGestures(
    val enter: Set<FaceAction> = setOf(FaceAction.DOUBLE_BLINK),
    val exit: Set<FaceAction> = setOf(FaceAction.DOUBLE_BLINK)
)

data class CompoundGesture(
    val profile: GestureProfile,
    val steps: List<FaceAction>,
    val behavior: GestureBehavior
) {
    companion object {
        const val MIN_STEPS = 2
        const val MAX_STEPS = 6
    }
}

internal val horizontalPresetSteps = listOf(
    listOf(FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT, FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT),
    listOf(FaceAction.SHAKE_RIGHT, FaceAction.SHAKE_LEFT, FaceAction.SHAKE_RIGHT, FaceAction.SHAKE_LEFT)
)
internal val verticalPresetSteps = listOf(
    listOf(FaceAction.LOOK_UP, FaceAction.HEAD_DOWN, FaceAction.LOOK_UP, FaceAction.HEAD_DOWN),
    listOf(FaceAction.HEAD_DOWN, FaceAction.LOOK_UP, FaceAction.HEAD_DOWN, FaceAction.LOOK_UP)
)

internal fun migrateLegacyPointerMap(map: Map<FaceAction, GestureBehavior>): Map<FaceAction, GestureBehavior> =
    map.mapValues { (action, behavior) ->
        if (action in pointerDirections && behavior == GestureBehavior.NONE) GestureBehavior.MOVE_POINTER
        else behavior
    }

internal fun legacyPointerTriggers(saved: Map<FaceAction, String>): Set<FaceAction> =
    configurableActions.filterTo(linkedSetOf()) { action ->
        when (saved[action]) {
            "TOGGLE_CROSSHAIR" -> true
            null -> action == FaceAction.DOUBLE_BLINK
            else -> false
        }
    }

data class AppConfig(
    val customModeEnabled: Boolean = false,
    val sensitivity: RuntimeTuning = RuntimeTuning.DEFAULT,
    val portraitMap: Map<FaceAction, GestureBehavior> = DEFAULT_PORTRAIT,
    val landscapeMap: Map<FaceAction, GestureBehavior> = DEFAULT_LANDSCAPE,
    val crosshairMap: Map<FaceAction, GestureBehavior> = DEFAULT_CROSSHAIR,
    val customSensitivityEnabled: Boolean = customModeEnabled,
    val compoundGesturesEnabled: Boolean = true,
    val horizontalCompound: GestureBehavior = GestureBehavior.BACK,
    val verticalCompound: GestureBehavior = GestureBehavior.TOGGLE_PAUSE,
    val portraitPointer: PointerGestures = PointerGestures(),
    val landscapePointer: PointerGestures = PointerGestures(),
    val customSequences: List<CompoundGesture> = emptyList(),
    val language: AppLanguage = AppLanguage.ENGLISH
) {
    fun effective(): AppConfig {
        val mappings = if (customModeEnabled) this else DEFAULT
        return mappings.copy(
            sensitivity = if (customSensitivityEnabled) sensitivity else RuntimeTuning.DEFAULT,
            customSensitivityEnabled = customSensitivityEnabled,
            compoundGesturesEnabled = compoundGesturesEnabled,
            horizontalCompound = horizontalCompound,
            verticalCompound = verticalCompound,
            customSequences = customSequences,
            language = language
        )
    }

    fun mappings(profile: GestureProfile): Map<FaceAction, GestureBehavior> = when (profile) {
        GestureProfile.PORTRAIT -> portraitMap
        GestureProfile.LANDSCAPE -> landscapeMap
        GestureProfile.POINTER -> crosshairMap
    }

    fun mappedBehavior(profile: GestureProfile, action: FaceAction): GestureBehavior =
        mappings(profile)[action] ?: GestureBehavior.NONE

    fun withMapping(profile: GestureProfile, action: FaceAction, behavior: GestureBehavior): AppConfig {
        val updated = mappings(profile) + (action to behavior)
        return when (profile) {
            GestureProfile.PORTRAIT -> copy(portraitMap = updated)
            GestureProfile.LANDSCAPE -> copy(landscapeMap = updated)
            GestureProfile.POINTER -> copy(crosshairMap = updated)
        }
    }

    fun pointerGestures(orientation: GestureProfile): PointerGestures = when (orientation) {
        GestureProfile.PORTRAIT -> portraitPointer
        GestureProfile.LANDSCAPE -> landscapePointer
        GestureProfile.POINTER -> error("Pointer mode needs a device orientation")
    }

    fun withPointerGestures(orientation: GestureProfile, gestures: PointerGestures): AppConfig = when (orientation) {
        GestureProfile.PORTRAIT -> copy(portraitPointer = gestures)
        GestureProfile.LANDSCAPE -> copy(landscapePointer = gestures)
        GestureProfile.POINTER -> error("Pointer mode needs a device orientation")
    }

    internal fun behaviorFor(orientation: GestureProfile, pointerActive: Boolean, action: FaceAction): GestureBehavior {
        val gestures = pointerGestures(orientation)
        return if (pointerActive) {
            if (action in gestures.exit) GestureBehavior.EXIT_POINTER else mappedBehavior(GestureProfile.POINTER, action)
        } else {
            if (action in gestures.enter) GestureBehavior.ENTER_POINTER else mappedBehavior(orientation, action)
        }
    }

    internal fun pointerMotion(direction: FaceAction, amount: Float, orientation: GestureProfile): Float =
        if (behaviorFor(orientation, true, direction) == GestureBehavior.MOVE_POINTER) amount else 0f

    internal fun sequenceRules(
        orientation: GestureProfile,
        pointerActive: Boolean,
        paused: Boolean
    ): List<GestureSequenceRule> {
        if (!compoundGesturesEnabled && !paused) return emptyList()
        val profile = if (pointerActive) GestureProfile.POINTER else orientation
        val blockedSteps = if (pointerActive) pointerGestures(orientation).exit else pointerGestures(orientation).enter
        val customRules = customSequences.asSequence()
            .filter { it.profile == profile || (paused && it.profile == GestureProfile.POINTER) }
            .map { GestureSequenceRule(it.steps, it.behavior, sensitivity.customSequenceGapMs) }
        val presets = if (pointerActive) emptySequence() else sequenceOf(
            horizontalPresetSteps to horizontalCompound, verticalPresetSteps to verticalCompound
        ).flatMap { (patterns, behavior) ->
            patterns.asSequence().map { GestureSequenceRule(it, behavior, sensitivity.sequenceConfirmMs) }
        }
        return (customRules + presets)
            .filter { rule ->
                if (paused) rule.behavior == GestureBehavior.TOGGLE_PAUSE
                else rule.behavior != GestureBehavior.NONE && rule.steps.none { it in blockedSteps }
            }
            .distinctBy { it.steps }
            .toList()
    }

    companion object {
        /** 竖屏默认映射 */
        val DEFAULT_PORTRAIT: Map<FaceAction, GestureBehavior> = mapOf(
            FaceAction.DOUBLE_BLINK to GestureBehavior.NONE,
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
            FaceAction.DOUBLE_BLINK to GestureBehavior.NONE,
            FaceAction.LONG_BLINK to GestureBehavior.CLICK,
            FaceAction.HEAD_DOWN to GestureBehavior.MOVE_POINTER,
            FaceAction.LOOK_UP to GestureBehavior.MOVE_POINTER,
            FaceAction.SHAKE_LEFT to GestureBehavior.MOVE_POINTER,
            FaceAction.SHAKE_RIGHT to GestureBehavior.MOVE_POINTER,
            FaceAction.MOUTH_OPEN to GestureBehavior.NONE,
            FaceAction.MOUTH_CLOSE to GestureBehavior.NONE,
            FaceAction.BLINK to GestureBehavior.NONE
        )

        /** 完整默认配置（依赖上面的默认映射表，必须声明在它们之后，否则初始化时会拿到 null） */
        val DEFAULT = AppConfig()
    }
}
