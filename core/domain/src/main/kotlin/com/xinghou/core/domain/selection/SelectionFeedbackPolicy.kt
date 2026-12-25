package com.xinghou.core.domain.selection

/** 管理页选中反馈延迟：动效开启时停留约 180ms 让高亮可见，关闭时立即切换。 */
fun selectionFeedbackDelayMillis(motionEnabled: Boolean): Long = if (motionEnabled) 180L else 0L

/** 选中反馈门控：已有待处理选中时拒绝重复触发，防止连点重复返回。 */
class SelectionGate {
    private var active = false

    fun tryStart(): Boolean = synchronized(this) {
        if (active) {
            false
        } else {
            active = true
            true
        }
    }

    fun reset() {
        synchronized(this) { active = false }
    }
}
