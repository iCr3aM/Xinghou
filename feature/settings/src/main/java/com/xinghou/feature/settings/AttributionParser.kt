package com.xinghou.feature.settings

data class AttributionGroups(
    val required: List<String>,
    val publicItems: List<String>,
    val other: List<String>,
)

/**
 * 解析分组署名资源：支持 [REQUIRED] / [PUBLIC] / [OTHER] 三段头，
 * 跳过空行与 # 注释；未识别段头或段头前的内容容错归入 other，绝不把必署条目丢到公有领域。
 */
fun parseAttribution(text: String): AttributionGroups {
    val required = mutableListOf<String>()
    val publicItems = mutableListOf<String>()
    val other = mutableListOf<String>()
    var section = "OTHER"
    for (rawLine in text.lineSequence()) {
        val line = rawLine.trim()
        if (line.isEmpty() || line.startsWith("#")) continue
        val header = line.uppercase()
        if (header == "[REQUIRED]") {
            section = "REQUIRED"
            continue
        }
        if (header == "[PUBLIC]") {
            section = "PUBLIC"
            continue
        }
        if (header == "[OTHER]") {
            section = "OTHER"
            continue
        }
        if (line.startsWith("[") && line.endsWith("]")) {
            section = "OTHER"
            continue
        }
        when (section) {
            "REQUIRED" -> required += line
            "PUBLIC" -> publicItems += line
            else -> other += line
        }
    }
    return AttributionGroups(required = required, publicItems = publicItems, other = other)
}
