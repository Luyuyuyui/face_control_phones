package org.npu.face_control

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.config.CompoundGesture
import org.npu.face_control.config.configurableActions

/** Camera events and the editor both update this session on the main thread. */
internal object GestureRecording {
    private val recording = MutableStateFlow<List<FaceAction>?>(null)
    val steps = recording.asStateFlow()
    val isActive: Boolean get() = recording.value != null

    fun start() { recording.value = emptyList() }

    fun stop() { recording.value = null }

    fun capture(action: FaceAction): Boolean {
        val current = recording.value ?: return false
        if (action in configurableActions && current.size < CompoundGesture.MAX_STEPS) {
            recording.value = current + action
        }
        return true
    }
}
