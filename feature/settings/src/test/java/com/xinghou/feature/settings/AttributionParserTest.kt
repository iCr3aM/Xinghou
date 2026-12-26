package com.xinghou.feature.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AttributionParserTest {

    private val sample = buildString {
        appendLine("# 分组署名资源")
        appendLine("[REQUIRED]")
        appendLine("界面字体 Sarasa UI SC（SIL Open Font License 1.1）：字体文件经子集化处理，随包附许可证。")
        appendLine()
        appendLine("[PUBLIC]")
        appendLine("[OTHER]")
        appendLine("气候数据：星候离线气候数据 v2.0")
        appendLine("基础资料：NASA、JPL、USGS、IAU、PDS、ESA 公开资料，版权归原机构")
    }

    @Test
    fun parsesThreeSectionsWithExpectedCounts() {
        val groups = parseAttribution(sample)
        assertEquals(1, groups.required.size)
        assertEquals(0, groups.publicItems.size)
        assertEquals(2, groups.other.size)
        assertTrue(groups.required.first().contains("SIL Open Font License 1.1"))
    }

    @Test
    fun unknownHeaderAndLeadingLinesAreTolerated() {
        val text = """
            leading line before header
            [UNKNOWN]
            unknown section item
            [required]
            required item
            [public]
            public item
        """.trimIndent()
        val groups = parseAttribution(text)
        assertEquals(listOf("required item"), groups.required)
        assertEquals(listOf("public item"), groups.publicItems)
        assertEquals(listOf("leading line before header", "unknown section item"), groups.other)
    }

    @Test
    fun emptyTextReturnsEmptyGroups() {
        val groups = parseAttribution("")
        assertEquals(0, groups.required.size)
        assertEquals(0, groups.publicItems.size)
        assertEquals(0, groups.other.size)
    }
}
