package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody
import java.text.Normalizer
import java.util.Locale

enum class SearchScope { ALL, SAVED, FEATURED }

data class SearchHit(val body: CelestialBody, val score: Int)

/**
 * 统一目的地搜索：归一化全角/半角、空格与分隔符；彻底移出动态 condition；
 * 支持父天体中英文、本名、别名、标签、组合无空格输入与单字保护。
 */
object DestinationSearch {
    private val parentEn = mapOf(
        "地球" to "Earth", "火星" to "Mars", "月球" to "Moon", "水星" to "Mercury",
        "金星" to "Venus", "木星" to "Jupiter", "土星" to "Saturn", "天王星" to "Uranus",
        "海王星" to "Neptune", "冥王星" to "Pluto", "太阳" to "Sun", "系外行星" to "Exoplanet",
        "银河系" to "Milky Way", "本星系群" to "Local Group",
    )
    private val synonyms = mapOf(
        "珠峰" to "珠穆朗玛峰", "埃佛勒斯" to "珠穆朗玛峰", "珠穆朗玛" to "珠穆朗玛峰",
        "黑洞" to "黑洞", "超新星" to "超新星", "超新星遗迹" to "超新星遗迹",
        "新星" to "新星", "磁星" to "磁星", "银河" to "银河系", "银河系" to "银河系",
        "火星" to "火星", "木星" to "木星", "土星" to "土星", "月球" to "月球", "月亮" to "月球",
        "太阳" to "太阳", "北极" to "北极", "南极" to "南极", "铁雨" to "铁雨",
        "玻璃雨" to "玻璃雨", "甲烷" to "甲烷", "火山" to "火山", "喷泉" to "喷泉",
    )

    fun normalize(raw: String): String {
        val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC)
            .lowercase(Locale.ROOT)
            .replace('−', '-').replace('－', '-').replace('—', '-').replace('–', '-')
        return nfkc.replace(Regex("[\\s\\p{Punct}，。、；：！？（）【】《》_]+"), "")
    }

    private fun tokens(raw: String): List<String> {
        val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
            .replace('−', '-').replace('－', '-').replace('—', '-').replace('–', '-')
        return nfkc.split(Regex("[\\s\\p{Punct}，。、；：！？（）【】《》_]+")).filter { it.isNotBlank() }
    }

    private fun docStrings(body: CelestialBody): List<Pair<String, Int>> {
        val parentZh = body.parentNameZh
        val parentEnName = body.parentNameEn.ifBlank { parentEn[parentZh].orEmpty() }
        val names = mutableListOf<Pair<String, Int>>()
        names += body.cleanNameZh to 1000
        names += body.nameZh to 900
        names += body.nameEn to 850
        body.aliases.forEach { names += it to 820 }
        if (parentZh.isNotBlank()) names += parentZh to 460
        if (parentEnName.isNotBlank()) names += parentEnName to 440
        body.tags.forEach { names += it to 480 }
        names += "$parentZh${body.cleanNameZh}" to 560
        names += "$parentEnName${body.nameEn}" to 540
        names += "${body.parentBodyId}${normalize(body.cleanNameZh)}" to 300
        return names
    }

    fun search(
        bodies: List<CelestialBody>,
        query: String,
        scope: SearchScope = SearchScope.ALL,
        savedIds: Set<String> = emptySet(),
        featuredIds: Set<String> = emptySet(),
    ): List<SearchHit> {
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val qNorm = normalize(raw)
        if (qNorm.isEmpty()) return emptyList()
        val queryTokens = tokens(raw)
        val expanded = listOf(raw) + (synonyms[raw]?.let { listOf(it) } ?: emptyList())
        val singleChar = qNorm.length == 1
        val results = mutableListOf<SearchHit>()
        for (body in bodies) {
            if (scope == SearchScope.SAVED && body.id !in savedIds) continue
            if (scope == SearchScope.FEATURED && body.id !in featuredIds) continue
            val docs = docStrings(body)
            var best = 0
            var matchedParentOnly = false
            for ((text, base) in docs) {
                val normText = normalize(text)
                if (normText.isBlank()) continue
                if (singleChar && base < 800 && !normText.startsWith(qNorm)) continue
                val hit = when {
                    expanded.any { normalize(it) == normText } -> base + 60
                    expanded.any { normText.startsWith(normalize(it)) } -> base + 30
                    expanded.any { normText.contains(normalize(it)) } && qNorm.length >= 2 -> base
                    queryTokens.size > 1 && queryTokens.all { t -> normText.contains(normalize(t)) } -> base - 80
                    else -> 0
                }
                if (hit > best) {
                    best = hit
                    matchedParentOnly = base == 460 || base == 440
                }
            }
            if (best > 0) {
                val bonus = when {
                    body.id in savedIds -> 15
                    body.id in featuredIds -> 8
                    else -> 0
                }
                results += SearchHit(body, best + bonus)
            }
        }
        return results.sortedWith(compareByDescending<SearchHit> { it.score }.thenBy { it.body.id })
    }
}
