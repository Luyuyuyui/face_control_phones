package org.npu.face_control.config

/** Threshold snapshot shared by the sensitivity screen and the running analyzer. */
data class RuntimeTuning(
    val blinkEarThreshold: Float = 0.18f,
    val longBlinkMinMs: Long = 800L,
    val doubleBlinkMinIntervalMs: Long = 80L,
    val doubleBlinkMaxIntervalMs: Long = 700L,
    val shakeLeftRatio: Float = 0.70f,
    val shakeRightRatio: Float = 0.30f,
    val nodRatio: Float = 0.55f,
    val lookUpRatio: Float = 0.45f,
    val mouthOpenMar: Float = 0.50f,
    val crosshairStepPx: Float = 12f,
    val crosshairShakeLeftRatio: Float = 0.60f,
    val crosshairShakeRightRatio: Float = 0.40f,
    val crosshairNodRatio: Float = 0.55f,
    val crosshairLookUpRatio: Float = 0.45f,
    val sequenceConfirmMs: Long = 650L,
    val customSequenceGapMs: Long = 1600L
) {
    fun eyeThresholdFor(openEyeBaseline: Float): Float =
        blinkEarThreshold * openEyeBaseline.coerceAtLeast(0.05f) / REFERENCE_EAR

    companion object {
        const val REFERENCE_EAR = 0.30f
        val DEFAULT = RuntimeTuning()
    }
}
