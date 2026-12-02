package org.npu.face_control

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Latest numeric diagnostics. Camera frames are handled separately by the analyzer. */
internal data class FaceMetrics(
    val tracking: Boolean = false,
    val ear: Float = 0f,
    val eyeThreshold: Float = 0f,
    val horizontal: Float? = null,
    val vertical: Float? = null,
    val mar: Float? = null,
    val lastAction: FaceAnalyzer.FaceAction? = null
)

internal object LiveMetrics {
    private val current = MutableStateFlow(FaceMetrics())
    val values = current.asStateFlow()

    fun update(metrics: FaceMetrics) { current.value = metrics }
}
