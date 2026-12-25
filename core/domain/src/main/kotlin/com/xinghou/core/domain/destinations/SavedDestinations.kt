package com.xinghou.core.domain.destinations

/**
 * 已添加目的地（首页可切换列表）的纯逻辑：
 * 默认列表、有效性归一化、去重添加、至少保留一项、相邻回退与首尾回绕。
 */
object SavedDestinations {

    /** 统一可添加上限：普通地点与特殊天体合并计数，对齐小米天气最多 10 个城市。 */
    const val MaxCount: Int = 10

    val DefaultIds: List<String> = listOf(
        "mars_029",
        "earth_everest",
        "moon_017",
        "jupiter_044",
    )

    /** 过滤有效目的地并去重；为空时回退到默认列表，默认列表也不可用时取目录第一个。 */
    fun normalize(raw: List<String>?, available: Set<String>): List<String> {
        val cleaned = raw.orEmpty().filter { it in available }.distinct().take(MaxCount)
        if (cleaned.isNotEmpty()) return cleaned
        val defaults = DefaultIds.filter { it in available }.distinct().take(MaxCount)
        if (defaults.isNotEmpty()) return defaults
        return available.take(1)
    }

    fun ensureContains(saved: List<String>, available: Set<String>, bodyId: String?): List<String> {
        val base = normalize(saved, available)
        if (bodyId != null && bodyId in available && bodyId !in base && base.size < MaxCount) {
            return base + bodyId
        }
        return base
    }

    fun canAdd(saved: List<String>, available: Set<String>, bodyId: String): Boolean =
        bodyId in available && bodyId !in saved && saved.size < MaxCount

    fun add(saved: List<String>, available: Set<String>, bodyId: String): List<String> {
        if (!canAdd(saved, available, bodyId)) return saved
        return saved + bodyId
    }

    fun remainingSlots(saved: List<String>): Int = (MaxCount - saved.size).coerceAtLeast(0)

    /** 至少保留 1 个；删除不存在项或最后一个项时返回原列表。 */
    fun remove(saved: List<String>, bodyId: String): List<String> {
        if (bodyId !in saved || saved.size <= 1) return saved
        return saved.filterNot { it == bodyId }
    }

    /** 移除当前选中项后应切到的相邻项：优先原位置的后一项，越界时取前一项。 */
    fun neighborAfterRemoval(saved: List<String>, removedId: String, selectedId: String): String? {
        if (saved.isEmpty()) return null
        if (removedId !in saved) return selectedId.takeIf { it in saved } ?: saved.first()
        if (selectedId != removedId) {
            return selectedId.takeIf { it in saved } ?: saved.firstOrNull { it != removedId }
        }
        if (saved.size <= 1) return saved.first()
        val index = saved.indexOf(removedId)
        val remaining = saved.filterNot { it == removedId }
        return remaining.getOrNull(index.coerceAtMost(remaining.lastIndex)) ?: remaining.first()
    }

    fun next(saved: List<String>, currentId: String): String? {
        if (saved.isEmpty()) return null
        val index = saved.indexOf(currentId)
        return if (index < 0) saved.first() else saved[(index + 1) % saved.size]
    }

    fun previous(saved: List<String>, currentId: String): String? {
        if (saved.isEmpty()) return null
        val index = saved.indexOf(currentId)
        return if (index < 0) saved.last() else saved[(index - 1 + saved.size) % saved.size]
    }

    /** 首页切换方向：新位置在旧位置之后为 +1，之前为 -1，无法判断时按向后处理。 */
    fun direction(saved: List<String>, fromId: String, toId: String): Int {
        val from = saved.indexOf(fromId)
        val to = saved.indexOf(toId)
        if (from < 0 || to < 0 || from == to) return 1
        if (from == 0 && to == saved.lastIndex) return -1
        if (from == saved.lastIndex && to == 0) return 1
        return if (to > from) 1 else -1
    }

    /** 管理页提示条：确认恢复默认或已保存列表实际变化（删除/撤销/恢复）后清空残留提示。 */
    fun noticeAfterMutation(current: String, resetConfirmed: Boolean = false, savedIdsChanged: Boolean = false): String =
        if (resetConfirmed || savedIdsChanged) "" else current
}
