package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody
import kotlin.random.Random

private const val SPECIAL_GROUP = "special"
private const val EXO_GROUP = "exo"
private const val SPECIAL_TARGET = 3

/**
 * 推荐分组：特殊对象独立成组；系外行星（parentBodyId 以 exo_ 开头）归 exo 组；
 * 其余按父天体分组（earth/mars/moon/mercury/venus/pluto/sun/jupiter/saturn/uranus/neptune 共 11 组，加 exo 为 12 个主组）。
 */
fun recommendationGroupOf(body: CelestialBody): String = when {
    body.specialSpec != null || body.extremeTemperatureK != null ||
        body.forecastKind != "NORMAL" || body.category.isNotBlank() -> SPECIAL_GROUP
    body.parentBodyId.startsWith("exo_") -> EXO_GROUP
    else -> body.parentBodyId
}

/**
 * 推荐目的地会话：同一 seed 产生固定的分层候选序列（12 主组各 1 席 + 特殊组 3 席 + 其余按组交错），
 * featuredIds 只按当前 savedIds 过滤该序列，因此同一会话内已添加项变化时保留项相对顺序稳定，
 * 且不强制默认 4 项占席。
 */
class RecommendationSession(private val seed: Long) {
    private var cachedOrder: List<CelestialBody>? = null

    private fun shuffledGroup(group: String, bodies: List<CelestialBody>): List<CelestialBody> {
        val sorted = bodies.sortedBy { it.id }
        val rng = Random(seed * 31L + group.hashCode().toLong())
        val mutable = sorted.toMutableList()
        for (i in mutable.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = mutable[i]
            mutable[i] = mutable[j]
            mutable[j] = tmp
        }
        return mutable
    }

    private fun buildOrder(allBodies: List<CelestialBody>): List<CelestialBody> {
        cachedOrder?.let { return it }
        val distinct = allBodies.distinctBy { it.id }
        val byGroup = distinct.groupBy { recommendationGroupOf(it) }
        val groupKeys = byGroup.keys.sorted()
        val shuffled = groupKeys.associateWith { key -> shuffledGroup(key, byGroup.getValue(key)) }
        val mainGroups = groupKeys.filter { it != SPECIAL_GROUP }
        val special = shuffled[SPECIAL_GROUP].orEmpty()
        val order = ArrayList<CelestialBody>(distinct.size)
        val picked = HashSet<String>()
        // 第一轮：每个主组 1 席
        mainGroups.forEach { key ->
            shuffled.getValue(key).firstOrNull()?.let { if (picked.add(it.id)) order += it }
        }
        // 第二轮：特殊组目标席
        special.take(SPECIAL_TARGET).forEach { if (picked.add(it.id)) order += it }
        // 其余：主组与特殊组按组交错补足（保持组内确定性顺序）
        val cursors = HashMap<String, Int>()
        groupKeys.forEach { cursors[it] = 0 }
        var added = true
        while (added && order.size < distinct.size) {
            added = false
            for (key in groupKeys) {
                val list = shuffled.getValue(key)
                var index = cursors.getValue(key)
                while (index < list.size && list[index].id in picked) index++
                cursors[key] = index
                if (index < list.size) {
                    val body = list[index]
                    if (picked.add(body.id)) {
                        order += body
                        added = true
                    }
                    cursors[key] = index + 1
                }
            }
        }
        cachedOrder = order
        return order
    }

    fun featuredIds(
        allBodies: List<CelestialBody>,
        savedIds: Set<String>,
        count: Int = 16,
    ): List<String> {
        if (count <= 0 || allBodies.isEmpty()) return emptyList()
        val order = buildOrder(allBodies)
        val result = ArrayList<String>(count)
        for (body in order) {
            if (result.size >= count) break
            if (body.id !in savedIds) result += body.id
        }
        if (result.size < count) {
            for (body in order) {
                if (result.size >= count) break
                if (body.id !in result) result += body.id
            }
        }
        return result
    }
}
