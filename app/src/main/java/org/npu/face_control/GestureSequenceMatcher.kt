package org.npu.face_control

import org.npu.face_control.FaceAnalyzer.FaceAction
import org.npu.face_control.config.GestureBehavior

internal data class GestureSequenceRule(
    val steps: List<FaceAction>,
    val behavior: GestureBehavior,
    val gapMs: Long
)

internal sealed interface GestureMatch {
    data class Single(val action: FaceAction) : GestureMatch
    data class Compound(val behavior: GestureBehavior) : GestureMatch
}

/** Identifies ordered actions, keeping only the first single action if a sequence fails. */
internal class GestureSequenceMatcher {
    private var firstAction: FaceAction? = null
    private var completed: GestureBehavior? = null
    private var candidates = emptyList<GestureSequenceRule>()
    private var stepIndex = 0
    private var lastAt = 0L
    val deadline: Long?
        get() = candidates.maxOfOrNull { lastAt + it.gapMs }

    fun offer(action: FaceAction, now: Long, rules: List<GestureSequenceRule>): List<GestureMatch> = buildList {
        finishExpired(now)?.let(::add)
        var matching = if (firstAction == null) {
            rules.filter { it.steps.first() == action }
        } else {
            candidates.filter { now - lastAt < it.gapMs && it.steps[stepIndex] == action }
        }
        if (matching.isEmpty() && firstAction != null) {
            fallback()?.let(::add)
            reset()
            matching = rules.filter { it.steps.first() == action }
        }
        if (matching.isEmpty()) {
            add(GestureMatch.Single(action))
            return@buildList
        }
        if (firstAction == null) firstAction = action
        lastAt = now
        stepIndex++
        matching.firstOrNull { it.steps.size == stepIndex }?.let { completed = it.behavior }
        candidates = matching.filter { it.steps.size > stepIndex }
        if (candidates.isEmpty()) {
            fallback()?.let(::add)
            reset()
        }
    }

    fun finishExpired(now: Long): GestureMatch? {
        if (deadline?.let { now >= it } != true) return null
        return fallback().also { reset() }
    }

    fun reset() {
        firstAction = null
        completed = null
        candidates = emptyList()
        stepIndex = 0
    }

    private fun fallback(): GestureMatch? =
        completed?.let { GestureMatch.Compound(it) } ?: firstAction?.let { GestureMatch.Single(it) }
}
