package com.xinghou.core.domain.destinations

import com.xinghou.core.model.CelestialBody
import java.text.Normalizer
import java.util.Locale

private val punctuationPattern = Regex("[\\s\\p{Punct}，。、；：！？（）【】《》_]+")

private val parentEnNames = mapOf(
    "地球" to "Earth", "火星" to "Mars", "月球" to "Moon", "水星" to "Mercury",
    "金星" to "Venus", "木星" to "Jupiter", "土星" to "Saturn", "天王星" to "Uranus",
    "海王星" to "Neptune", "冥王星" to "Pluto", "太阳" to "Sun", "系外行星" to "Exoplanet",
    "银河系" to "Milky Way", "本星系群" to "Local Group",
)

private val searchSynonyms = mapOf(
    "珠峰" to "珠穆朗玛峰", "埃佛勒斯" to "珠穆朗玛峰", "珠穆朗玛" to "珠穆朗玛峰",
    "黑洞" to "黑洞", "超新星" to "超新星", "超新星遗迹" to "超新星遗迹",
    "新星" to "新星", "磁星" to "磁星", "银河" to "银河系", "银河系" to "银河系",
    "火星" to "火星", "木星" to "木星", "土星" to "土星", "月球" to "月球", "月亮" to "月球",
    "太阳" to "太阳", "北极" to "北极", "南极" to "南极", "铁雨" to "铁雨",
    "玻璃雨" to "玻璃雨", "甲烷" to "甲烷", "火山" to "火山", "喷泉" to "喷泉",
)

/** 归一化：全角/半角统一、去空白与标点、小写。 */
internal fun normalizeText(raw: String): String {
    val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC)
        .lowercase(Locale.ROOT)
        .replace('−', '-').replace('－', '-').replace('—', '-').replace('–', '-')
    return punctuationPattern.replace(nfkc, "")
}

private fun tokenizeText(raw: String): List<String> {
    val nfkc = Normalizer.normalize(raw.trim(), Normalizer.Form.NFKC).lowercase(Locale.ROOT)
        .replace('−', '-').replace('－', '-').replace('—', '-').replace('–', '-')
    return nfkc.split(punctuationPattern).filter { it.isNotBlank() }
}

/**
 * 预归一化搜索索引：构建期完成 NFKC 归一化与同义词归一化，
 * 查询期只做字符串 equals / startsWith / contains，避免热路径重复 Normalizer / Regex。
 */
class DestinationSearchIndex private constructor(
    private val entries: List<Entry>,
) {
    private data class DocField(val normalized: String, val base: Int)
    private class Entry(val body: CelestialBody, val docs: List<DocField>)

    fun search(
        query: String,
        scope: SearchScope = SearchScope.ALL,
        savedIds: Set<String> = emptySet(),
        featuredIds: Set<String> = emptySet(),
    ): List<SearchHit> {
        val raw = query.trim()
        if (raw.isEmpty()) return emptyList()
        val qNorm = normalizeText(raw)
        if (qNorm.isEmpty()) return emptyList()
        val tokenNorms = tokenizeText(raw).map { normalizeText(it) }.filter { it.isNotBlank() }
        val expandedNorms = buildList {
            add(qNorm)
            val synonym = searchSynonyms[raw] ?: searchSynonyms[qNorm]
            if (synonym != null) {
                val normalizedSynonym = normalizeText(synonym)
                if (normalizedSynonym.isNotEmpty() && normalizedSynonym != qNorm) add(normalizedSynonym)
            }
        }
        val singleChar = qNorm.length == 1
        val results = ArrayList<SearchHit>(entries.size)
        for (entry in entries) {
            val body = entry.body
            if (scope == SearchScope.SAVED && body.id !in savedIds) continue
            if (scope == SearchScope.FEATURED && body.id !in featuredIds) continue
            var best = 0
            for (doc in entry.docs) {
                val text = doc.normalized
                if (text.isBlank()) continue
                if (singleChar && doc.base < 800) continue
                var hit = 0
                for (candidate in expandedNorms) {
                    if (text == candidate) {
                        hit = maxOf(hit, doc.base + 60)
                        break
                    }
                    if (text.startsWith(candidate)) {
                        hit = maxOf(hit, doc.base + 30)
                    } else if (qNorm.length >= 2 && text.contains(candidate)) {
                        hit = maxOf(hit, doc.base)
                    }
                }
                if (hit == 0 && doc.base >= 800 && tokenNorms.size > 1 && tokenNorms.all { text.contains(it) }) {
                    hit = doc.base - 80
                }
                if (hit > best) best = hit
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
        results.sortWith(compareByDescending<SearchHit> { it.score }.thenBy { it.body.id })
        return results
    }

    companion object {
        fun build(bodies: List<CelestialBody>): DestinationSearchIndex =
            DestinationSearchIndex(bodies.map { body -> Entry(body, docFields(body)) })

        private fun docFields(body: CelestialBody): List<DocField> {
            val parentZh = body.parentNameZh
            val parentEnName = body.parentNameEn.ifBlank { parentEnNames[parentZh].orEmpty() }
            val rawDocs = buildList {
                add(body.cleanNameZh to 1000)
                add(body.nameZh to 900)
                add(body.nameEn to 850)
                body.aliases.forEach { add(it to 820) }
                if (parentZh.isNotBlank()) add(parentZh to 460)
                if (parentEnName.isNotBlank()) add(parentEnName to 440)
                body.tags.forEach { add(it to 480) }
                add("$parentZh${body.cleanNameZh}" to 560)
                add("$parentEnName${body.nameEn}" to 540)
                add("${body.parentBodyId}${normalizeText(body.cleanNameZh)}" to 300)
            }
            return rawDocs.map { (text, base) -> DocField(normalizeText(text), base) }
        }
    }
}
