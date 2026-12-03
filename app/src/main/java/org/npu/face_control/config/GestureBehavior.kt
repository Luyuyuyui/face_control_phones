package org.npu.face_control.config

/** Names are persisted in the settings JSON. */
enum class GestureBehavior {
    NONE,
    SWIPE_UP,
    SWIPE_DOWN,
    SWIPE_LEFT,
    SWIPE_RIGHT,
    CLICK,
    DOUBLE_CLICK,
    LONG_CLICK,
    PRESS_START,
    PRESS_END,
    ENTER_POINTER,
    EXIT_POINTER,
    DOUBLE_CLICK_CENTER,
    VIDEO_SWIPE_LEFT,
    VIDEO_SWIPE_RIGHT,
    BACK,
    TOGGLE_PAUSE,
    MOVE_POINTER;

    internal val switchesPointer: Boolean
        get() = this == ENTER_POINTER || this == EXIT_POINTER

    companion object {
        val MAPPING_OPTIONS = entries.filter { !it.switchesPointer && it != MOVE_POINTER && it != TOGGLE_PAUSE }
        val POINTER_DIRECTION_OPTIONS = listOf(MOVE_POINTER) + MAPPING_OPTIONS
        private val sequenceOptions = listOf(
            BACK, CLICK, DOUBLE_CLICK, LONG_CLICK, SWIPE_UP, SWIPE_DOWN, SWIPE_LEFT, SWIPE_RIGHT,
            DOUBLE_CLICK_CENTER, TOGGLE_PAUSE
        )
        val PRESET_OPTIONS = listOf(NONE, BACK, TOGGLE_PAUSE, CLICK, DOUBLE_CLICK_CENTER)

        fun sequenceOptions(profile: GestureProfile): List<GestureBehavior> =
            if (profile == GestureProfile.POINTER) sequenceOptions else sequenceOptions + ENTER_POINTER
    }
}
