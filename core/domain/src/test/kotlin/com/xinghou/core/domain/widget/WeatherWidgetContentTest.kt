package com.xinghou.core.domain.widget

import com.xinghou.core.model.AlertSeverity
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.HazardCategory
import com.xinghou.core.model.HazardKind
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.model.TemperatureUnit
import com.xinghou.core.model.WeatherAlert
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherWidgetContentTest {
    private fun body(alerts: List<WeatherAlert> = emptyList()): CelestialBody = CelestialBody(
        id = "mars_029",
        parentBodyId = "mars",
        parentNameZh = "火星",
        nameZh = "耶泽罗撞击坑",
        nameEn = "Jezero",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "耶泽罗撞击坑",
        condition = "晴 扬尘",
        temperatureC = -31,
        highC = -19,
        lowC = -73,
        environmentPill = EnvironmentPill("扬尘 2 级", PillKind.DUST),
        scene = SceneSpec(
            kind = SceneKind.MARS_TWILIGHT,
            topColor = 0xFF2A1B1E,
            midColor = 0xFF4A2420,
            bottomColor = 0xFF1B1115,
            contentTopColor = 0xFF1A213C,
            contentBottomColor = 0xFF0D1226,
            accentStartColor = 0xFFE3B98C,
            accentMidColor = 0xFFE3B98C,
            accentEndColor = 0xFFE3B98C,
        ),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        alerts = alerts,
    )

    private fun alert(
        id: String,
        severity: AlertSeverity,
        persistent: Boolean = false,
        validFromMillis: Long? = null,
        expiresAtMillis: Long? = null,
    ): WeatherAlert = WeatherAlert(
        id = id,
        dedupeKey = "key-$id",
        title = "标题-$id",
        severity = severity,
        updatedAtMillis = 1_767_196_800_000L,
        validFromMillis = validFromMillis,
        expiresAtMillis = expiresAtMillis,
        body = "正文",
        kind = HazardKind.RISK,
        category = HazardCategory.ATMOSPHERE,
        persistent = persistent,
    )

    @Test
    fun contentUsesSelectedDestinationAndUnit() {
        val now = 1_767_196_800_000L
        val content = WeatherWidgetContentFactory.from(body(), TemperatureUnit.CELSIUS, now)
        assertEquals("火星 耶泽罗撞击坑", content.title)
        assertEquals("晴 扬尘", content.condition)
        assertEquals("−31°", content.temperature)
        assertEquals("−19°", content.high)
        assertEquals("−73°", content.low)
        assertEquals("扬尘 2 级", content.pillText)
        assertNull(content.alertTitle)

        val fahrenheit = WeatherWidgetContentFactory.from(body(), TemperatureUnit.FAHRENHEIT, now)
        assertEquals("−24°F", fahrenheit.temperature)
        assertEquals("−2°F", fahrenheit.high)
        assertEquals("−99°F", fahrenheit.low)
    }

    @Test
    fun contentShowsHighestActiveNonEnvironmentAlert() {
        val now = 1_767_196_800_000L
        val content = WeatherWidgetContentFactory.from(
            body(
                listOf(
                    alert("env", AlertSeverity.SEVERE, persistent = true),
                    alert("future", AlertSeverity.SEVERE, validFromMillis = now + 3_600_000L),
                    alert("expired", AlertSeverity.SEVERE, expiresAtMillis = now - 1L),
                    alert("yellow", AlertSeverity.NOTICE),
                    alert("orange", AlertSeverity.WARN),
                ),
            ),
            TemperatureUnit.CELSIUS,
            now,
        )
        assertEquals("标题-orange", content.alertTitle)
    }

    @Test
    fun layoutPolicyChoosesSmallAndWideByWidth() {
        val small = WeatherWidgetLayoutPolicy.resolve(110f)
        assertEquals(WeatherWidgetLayout.SMALL, small.layout)
        assertFalse(small.showDetailLine)

        val boundary = WeatherWidgetLayoutPolicy.resolve(199f)
        assertEquals(WeatherWidgetLayout.SMALL, boundary.layout)
        assertFalse(boundary.showDetailLine)

        val wide = WeatherWidgetLayoutPolicy.resolve(200f)
        assertEquals(WeatherWidgetLayout.WIDE, wide.layout)
        assertTrue(wide.showDetailLine)

        val wideLarge = WeatherWidgetLayoutPolicy.resolve(320f)
        assertEquals(WeatherWidgetLayout.WIDE, wideLarge.layout)
        assertTrue(wideLarge.showDetailLine)
    }
}
