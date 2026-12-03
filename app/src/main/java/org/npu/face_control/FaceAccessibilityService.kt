package org.npu.face_control

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** 命中检测结果：点击/长按实际命中目标矩形 */
data class HitTestResult(
    val clickTarget: Rect?,
    val longClickTarget: Rect?
)

class FaceAccessibilityService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var activePress: ContinuousPress? = null
    private var tapSequence = 0

    private class ContinuousPress(val path: Path) {
        var releaseRequested = false
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}

    override fun onInterrupt() = stopPendingActions()

    private fun performClickAction(x: Float, y: Float, onComplete: (() -> Unit)? = null) {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0, 40)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val callback = onComplete?.let {
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = it()
            }
        }
        dispatchGesture(gesture, callback, handler)
    }

    /**
     * 优先执行控件点击。没有可点击节点或控件拒绝操作时，点击准心的真实坐标。
     */
    fun performSmartClick(x: Float, y: Float, onComplete: (() -> Unit)? = null) {
        val leaf = rootInActiveWindow?.let { findSmallestContaining(it, x, y) }
        val clickable = leaf?.let { findActionableSelfOrAncestor(it) { node -> node.isClickable } }
        val clicked = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (clickable !== leaf) clickable?.recycle()
        leaf?.recycle()
        if (clicked) onComplete?.invoke() else performClickAction(x, y, onComplete)
    }

    /** Wait for the first tap to complete before sending the second at the cursor. */
    fun performDoubleClick(x: Float, y: Float, onComplete: (() -> Unit)? = null) {
        val sequence = ++tapSequence
        performClickAction(x, y) {
            handler.postDelayed({
                if (tapSequence == sequence && instance === this) performClickAction(x, y, onComplete)
            }, 70L)
        }
    }

    /**
     * 智能长按：对「光标正下方」的可长按元素执行 ACTION_LONG_CLICK。
     * @return true 表示已通过节点动作执行；false 表示下方无可长按元素，调用方应回退到持续按压。
     */
    fun performSmartLongClick(x: Float, y: Float): Boolean {
        val root = rootInActiveWindow ?: return false
        val leaf = findSmallestContaining(root, x, y) ?: return false
        val longClickable = findActionableSelfOrAncestor(leaf) { it.isLongClickable }
        if (longClickable == null) {
            leaf.recycle()
            return false
        }
        val ok = longClickable.performAction(AccessibilityNodeInfo.ACTION_LONG_CLICK)
        if (longClickable !== leaf) leaf.recycle()
        longClickable.recycle()
        return ok
    }

    /**
     * 命中检测：返回点击命中目标、长按命中目标，供光标模式高亮显示。
     * 只找「光标正下方」的最小节点及其可点击/可长按祖先，不做半径搜索。
     */
    fun hitTest(x: Float, y: Float): HitTestResult {
        val root = rootInActiveWindow
        if (root == null) return HitTestResult(null, null)
        val rect = Rect()
        val ix = x.toInt()
        val iy = y.toInt()

        // 用根节点 bounds 估算屏幕面积，用于过滤「覆盖大半个屏幕」的容器节点
        val rootRect = Rect()
        root.getBoundsInScreen(rootRect)
        val screenArea = (rootRect.width().toLong() * rootRect.height().toLong()).coerceAtLeast(1L)
        val maxInteractiveArea = screenArea * 3 / 10

        // 遍历：找包含点的最小节点
        var leaf: AccessibilityNodeInfo? = null
        var leafArea = Long.MAX_VALUE
        val stack = mutableListOf<AccessibilityNodeInfo>(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeAt(stack.lastIndex)
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) {
                node.recycle()
                continue
            }
            if (rect.contains(ix, iy)) {
                val area = rect.width().toLong() * rect.height().toLong()
                if (area < leafArea) {
                    leaf?.recycle()
                    leaf = node
                    leafArea = area
                } else {
                    node.recycle()
                }
            } else {
                node.recycle()
            }
        }

        // 从 leaf 向上找可点击/可长按祖先（跳过超大节点）
        var clickTarget: Rect? = null
        var longClickTarget: Rect? = null
        var cur: AccessibilityNodeInfo? = leaf
        while (cur != null) {
            val curRect = Rect()
            cur.getBoundsInScreen(curRect)
            val area = curRect.width().toLong() * curRect.height().toLong()
            val smallEnough = area <= maxInteractiveArea
            if (clickTarget == null && cur.isClickable && smallEnough) {
                clickTarget = curRect
            }
            if (longClickTarget == null && cur.isLongClickable && smallEnough) {
                longClickTarget = curRect
            }
            val parent = cur.parent
            if (cur !== leaf) cur.recycle()
            cur = parent
        }
        leaf?.recycle()
        return HitTestResult(clickTarget, longClickTarget)
    }

    /** 遍历节点树，返回包含 (x,y) 的最小面积节点（最深/最具体的元素）。 */
    private fun findSmallestContaining(
        root: AccessibilityNodeInfo,
        x: Float,
        y: Float
    ): AccessibilityNodeInfo? {
        var best: AccessibilityNodeInfo? = null
        var bestArea = Long.MAX_VALUE
        val rect = Rect()
        val ix = x.toInt()
        val iy = y.toInt()
        val stack = mutableListOf<AccessibilityNodeInfo>(root)
        while (stack.isNotEmpty()) {
            val node = stack.removeAt(stack.lastIndex)
            val childCount = node.childCount
            for (i in 0 until childCount) {
                node.getChild(i)?.let { stack.add(it) }
            }
            node.getBoundsInScreen(rect)
            if (rect.width() <= 0 || rect.height() <= 0) {
                node.recycle()
                continue
            }
            if (rect.contains(ix, iy)) {
                val area = rect.width().toLong() * rect.height().toLong()
                if (area < bestArea) {
                    best?.recycle()
                    best = node
                    bestArea = area
                } else {
                    node.recycle()
                }
            } else {
                node.recycle()
            }
        }
        return best
    }

    /**
     * 从 node 出发向上（含自身）找第一个满足 predicate 的节点。
     * 调用方负责回收返回的节点与传入的 node；中间节点在此回收。
     */
    private fun findActionableSelfOrAncestor(
        node: AccessibilityNodeInfo,
        predicate: (AccessibilityNodeInfo) -> Boolean
    ): AccessibilityNodeInfo? {
        var current: AccessibilityNodeInfo? = node
        while (current != null) {
            if (predicate(current)) {
                return current
            }
            val parent = current.parent
            if (current !== node) {
                current.recycle()
            }
            current = parent
        }
        return null
    }

    fun startContinuousPress(x: Float, y: Float) {
        if (activePress != null) return
        val press = ContinuousPress(Path().apply { moveTo(x, y) })
        activePress = press
        dispatchPressSegment(press, GestureDescription.StrokeDescription(press.path, 0, 100, true), false)
    }

    private fun dispatchPressSegment(
        press: ContinuousPress,
        stroke: GestureDescription.StrokeDescription,
        finalSegment: Boolean
    ) {
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                if (activePress !== press) return
                if (finalSegment) {
                    activePress = null
                } else {
                    val release = press.releaseRequested
                    val next = stroke.continueStroke(press.path, 0, if (release) 16L else 100L, !release)
                    dispatchPressSegment(press, next, release)
                }
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                if (activePress === press) activePress = null
            }
        }, handler)
        if (!accepted && activePress === press) activePress = null
    }

    fun stopContinuousPress() {
        activePress?.releaseRequested = true
    }

    fun stopPendingActions() {
        tapSequence++
        stopContinuousPress()
    }

    fun performTouchLongClick(x: Float, y: Float, onComplete: (() -> Unit)? = null) {
        val path = Path().apply { moveTo(x, y) }
        val duration = android.view.ViewConfiguration.getLongPressTimeout().toLong() + 100L
        val stroke = GestureDescription.StrokeDescription(path, 0, duration)
        val callback = onComplete?.let {
            object : GestureResultCallback() {
                override fun onCompleted(gestureDescription: GestureDescription?) = it()
            }
        }
        dispatchGesture(GestureDescription.Builder().addStroke(stroke).build(), callback, handler)
    }

    fun performSwipeAction(startX: Float, startY: Float, endX: Float, endY: Float) {
        val path = Path().apply {
            moveTo(startX, startY)
            lineTo(endX, endY)
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 300)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile var instance: FaceAccessibilityService? = null
            private set
        private val connection = MutableStateFlow(false)
        val connected = connection.asStateFlow()
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        connection.value = true
    }

    override fun onUnbind(intent: android.content.Intent?): Boolean {
        stopPendingActions()
        if (instance === this) {
            instance = null
            connection.value = false
            stopService(android.content.Intent(this, FaceControlForegroundService::class.java))
        }
        return super.onUnbind(intent)
    }
}
