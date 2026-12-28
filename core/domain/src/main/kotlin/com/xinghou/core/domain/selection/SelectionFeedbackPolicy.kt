package com.xinghou.core.domain.selection

/** 选中反馈门控：已有待处理选中时拒绝重复触发，防止连点重复返回；点击动画不设人为等待延迟。 */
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
