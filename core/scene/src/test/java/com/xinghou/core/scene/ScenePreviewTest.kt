package com.xinghou.core.scene

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScenePreviewTest {

    private fun body(
        id: String,
        kind: SceneKind,
        condition: String = "晴",
        elevationM: Double = 0.0,
        solarElevationDeg: Double = 20.0,
    ): CelestialBody = CelestialBody(
        id = id,
        nameZh = "测试站",
        nameEn = "Test",
        bodyType = BodyType.PLANET,
        landable = true,
        primaryMetricLabel = "地表温度",
        temperatureKind = TemperatureKind.SURFACE,
        locationName = "测试站",
        condition = condition,
        temperatureC = 10,
        highC = 14,
        lowC = 6,
        environmentPill = EnvironmentPill("", PillKind.WIND),
        scene = SceneSpec(kind, 0xFF2A1A12, 0xFF3A2418, 0xFF120C08, 0xFFF5F7FA, 0xFFB0B8C6, 0xFFF2A05C, 0xFFF2A05C, 0xFFD98A4A),
        forecast = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        climateSpec = ClimateSpec(model = ClimateModelKind.entries.first(), elevationM = elevationM),
        solarElevationDeg = solarElevationDeg,
    )

    @Test
    fun centerCropRectKeepsSourceAspectForWideAndTallTargets() {
        val wideCrop = ScenePreview.centerCropRect(160, 96, 240, 100)
        assertEquals(listOf(0, 15, 160, 66), wideCrop.toList())
        val tallCrop = ScenePreview.centerCropRect(160, 96, 120, 100)
        assertEquals(listOf(22, 0, 115, 96), tallCrop.toList())
    }

    @Test
    fun previewFramesAreOpaqueAndNonUniformForRepresentativeScenes() {
        val epoch = 1_767_196_800_000L
        val cases = listOf(
            body("everest", SceneKind.EARTH_NIGHT_CLOUD, elevationM = 5200.0),
            body("mars_dust", SceneKind.MARS_TWILIGHT, condition = "尘暴"),
            body("earth_rain", SceneKind.EARTH_NIGHT_CLOUD, condition = "雷暴"),
            body("iron_rain", SceneKind.EXO_HOT_JUPITER, condition = "铁雨"),
            body("black_hole", SceneKind.BLACK_HOLE),
        )
        val w = ScenePreview.WIDTH
        val h = ScenePreview.HEIGHT
        for (b in cases) {
            val pixels = IntArray(w * h)
            ScenePreview.renderPixels(b, epoch, pixels)
            assertTrue("${b.id} opaque", pixels.all { (it ushr 24) and 0xFF == 0xFF })
            val distinct = pixels.toSet().size
            assertTrue("${b.id} non-uniform=$distinct", distinct >= 24)
        }
    }

    @Test
    fun previewKeyChangesWithWeatherTimeAndSolarPosition() {
        val epoch = 1_767_196_800_000L
        val base = body("everest", SceneKind.EARTH_NIGHT_CLOUD, condition = "晴", elevationM = 5200.0)
        val same = base.copy()
        assertEquals(ScenePreview.key(base, epoch), ScenePreview.key(same, epoch))
        assertNotEquals(ScenePreview.key(base, epoch), ScenePreview.key(base.copy(condition = "小雪"), epoch))
        assertNotEquals(
            ScenePreview.key(base, epoch),
            ScenePreview.key(base.copy(solarElevationDeg = 42.0), epoch),
        )
        // 月相按 1/30 分桶：同桶稳定，跨日变化
        assertEquals(
            ScenePreview.key(base, epoch),
            ScenePreview.key(base, epoch + 60_000L),
        )
        assertNotEquals(
            ScenePreview.key(base, epoch),
            ScenePreview.key(base, epoch + 5L * 24 * 60 * 60 * 1000L),
        )
    }
}
