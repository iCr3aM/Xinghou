package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody

/** 5 条特例只覆盖规范化短名，其余走通用规则：去父前缀、去内部空格、保留可读剩余部分。 */
private val specialTitles: Map<String, String> = mapOf(
    "sun_core_center" to "太阳核心",
    "bh_cyg_x1" to "X-1",
    "nova_t_coronae_borealis" to "T CrB",
)

/** 添加页第一行：固定地点短名，不带重复的父天体前缀。 */
fun destinationTitleFor(body: CelestialBody): String {
    specialTitles[body.id]?.let { return it }
    val parent = body.parentNameZh.trim()
    val base = body.shortNameZh.trim().ifBlank { body.cleanNameZh }
    if (parent.isNotBlank() && base.startsWith(parent)) {
        val stripped = base.removePrefix(parent).trim().replace(" ", "")
        if (stripped.length >= 2) return stripped
    }
    return base
}

/** 添加页第二行：固定所属位置（父天体），父名为空时回退地点首段或本名。 */
fun destinationLocationFor(body: CelestialBody): String {
    val parent = body.parentNameZh.trim()
    if (parent.isNotBlank()) return parent
    val fromLocation = body.locationName.trim().substringBefore(' ').trim()
    if (fromLocation.isNotBlank()) return fromLocation
    return body.nameZh.trim()
}

fun destinationCardLabelFor(body: CelestialBody): Pair<String, String> =
    destinationTitleFor(body) to destinationLocationFor(body)
