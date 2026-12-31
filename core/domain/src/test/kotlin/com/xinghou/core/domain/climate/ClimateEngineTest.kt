package com.xinghou.core.domain.climate

import com.xinghou.core.domain.astronomy.AstronomyEngine
import com.xinghou.core.model.ClimateModelKind
import com.xinghou.core.model.ClimateSpec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import kotlin.math.roundToLong

class ClimateEngineTest {

    private val refEpoch = Instant.parse("2026-12-23T00:00:00Z").toEpochMilli()

    @Test
    fun mars24_matchesNasaWorkedExample1() {
        val a = AstronomyEngine.mars24(
            Instant.parse("2000-01-06T00:00:00Z").toEpochMilli(),
            latDeg = 0.0,
            lonEastDeg = 0.0,
            ttMinusUtcS = 64.184,
        )
        assertEquals(277.18758, a.lsDeg, 0.02)
        assertEquals(23.64840, a.ltstHours, 0.001)
        assertEquals(-25.22824, a.declinationDeg, 0.02)
        assertEquals(154.26176, a.solarZenithDeg, 0.02)
        assertEquals(191.03905, a.solarAzimuthDeg, 0.02)
    }

    @Test
    fun mars24_matchesNasaWorkedExample2() {
        val a = AstronomyEngine.mars24(
            Instant.parse("2004-01-03T13:46:31Z").toEpochMilli(),
            latDeg = -14.640,
            lonEastDeg = 360.0 - 184.702,
            ttMinusUtcS = 64.184,
        )
        assertTrue("LTST near midnight: ${a.ltstHours}", a.ltstHours < 0.002 || a.ltstHours > 23.998)
        assertEquals(180.0, a.solarAzimuthDeg, 0.2)
    }

    @Test
    fun mars_jezero_hasMedaConsistentDiurnalRange() {
        val spec = ClimateSpec(
            model = ClimateModelKind.MARS, bodyId = "mars",
            latitudeDeg = 18.44, longitudeEastDeg = 77.45, tau = 0.42,
        )
        val s = ClimateEngine.compute(spec, refEpoch)
        assertTrue("diurnal range ${s.highC - s.lowC}", s.highC - s.lowC in 50..70)
        assertTrue("high ${s.highC}", s.highC > -25 && s.highC < 0)
        assertTrue("low ${s.lowC}", s.lowC < -65 && s.lowC > -85)
        assertTrue(s.lowC <= s.temperatureC && s.temperatureC <= s.highC)
        assertEquals(15, s.forecast15.size)
        assertEquals(25, s.hourly.size)
        assertEquals("现在", s.hourly[1].timeLabel)
        assertTrue(s.hourly[0].timeLabel.matches(Regex("\\d{2}:00")))
        assertTrue(s.hourly.all { it.timeLabel == "现在" || it.timeLabel.matches(Regex("\\d{2}:00")) })
        assertEquals("今天", s.forecast15[0].label)
        assertEquals("明天", s.forecast15[1].label)
        assertTrue(s.forecast15[2].label.matches(Regex("周[一二三四五六日]")))
        assertEquals("12/23", s.forecast15[0].dateText)
        assertTrue(s.forecast15.all { it.dateText.matches(Regex("\\d{2}/\\d{2}")) })
    }

    @Test
    fun moon_equator_matchesDivinerBenchmark() {
        val curve = ClimateEngine.airlessCurveK("moon", 0.0)
        val high = kotlin.math.round(curve.maxOrNull()!! - 273.15).toInt()
        val low = kotlin.math.round(curve.minOrNull()!! - 273.15).toInt()
        assertTrue("range ${high - low}", high - low > 250)
        assertTrue("high $high", high in 105..120)
        assertTrue("low $low", low in -185..-165)

        val s = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon", latitudeDeg = 0.0),
            refEpoch,
        )
        assertEquals(s.forecast15[0].highC, s.highC)
        assertEquals(s.forecast15[0].lowC, s.lowC)
        assertTrue(s.lowC <= s.temperatureC && s.temperatureC <= s.highC)
    }

    @Test
    fun mercury_hot_pole_matchesNasaBenchmark() {
        val curve = ClimateEngine.airlessCurveK("mercury", 0.0, nstep = 360)
        val high = kotlin.math.round(curve.maxOrNull()!! - 273.15).toInt()
        val low = kotlin.math.round(curve.minOrNull()!! - 273.15).toInt()
        assertTrue("range ${high - low}", high - low > 500)
        assertTrue("high $high", high in 420..445)

        val s = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.MERCURY, bodyId = "mercury", latitudeDeg = 0.0, longitudeEastDeg = 0.0),
            refEpoch,
        )
        assertEquals(s.forecast15[0].highC, s.highC)
        assertEquals(s.forecast15[0].lowC, s.lowC)
    }

    @Test
    fun venus_profile_followsViraAltitude() {
        val surface = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.VENUS, bodyId = "venus", referenceTempK = 737.0),
            refEpoch,
        )
        val maxwell = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.VENUS, bodyId = "venus", elevationM = 10500.0, referenceTempK = 737.0),
            refEpoch,
        )
        assertEquals(464, surface.temperatureC)
        assertEquals(464, surface.highC)
        assertEquals(381.0, maxwell.temperatureC.toDouble(), 2.0)
    }

    @Test
    fun giant_planets_matchNasaOneBarValues() {
        val cases = mapOf(
            "jupiter" to Triple(165.0, 112.0, 3.0),
            "saturn" to Triple(134.0, 84.0, 2.0),
            "uranus" to Triple(76.0, 53.0, 1.5),
            "neptune" to Triple(72.0, 55.0, 1.5),
        )
        cases.forEach { (body, anchors) ->
            val s = ClimateEngine.compute(
                ClimateSpec(
                    model = ClimateModelKind.GIANT, bodyId = body, latitudeDeg = 0.0,
                    referenceTempK = anchors.first, reference01BarK = anchors.second,
                    latitudeAmpK = anchors.third, referencePressureBar = 1.0,
                ),
                refEpoch,
            )
            assertEquals("$body 1 bar", anchors.first - 273.15, s.temperatureC.toDouble(), 2.0)
            assertEquals("$body steady", s.temperatureC, s.highC)
        }
    }

    @Test
    fun sun_layers_and_deep_sea_are_steady() {
        val sun = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.SUN, bodyId = "sun", referenceTempK = 5772.0),
            refEpoch,
        )
        assertEquals(5499, sun.temperatureC)
        assertEquals(5499, sun.highC)
        assertEquals(5499, sun.lowC)

        val sea = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.DEEP_SEA, bodyId = "earth", referenceTempK = 276.15),
            refEpoch,
        )
        assertEquals(3, sea.temperatureC)
        assertEquals(4, sea.highC)
        assertEquals(1, sea.lowC)
    }

    @Test
    fun earth_thunderstormOnlyAppearsInWarmHumidRainDays() {
        val warmHumid = ClimateSpec(
            model = ClimateModelKind.EARTH,
            bodyId = "earth_test_warm",
            latitudeDeg = 23.1,
            longitudeEastDeg = 113.3,
            earthBaseHighC = 28.0,
            humidityBasePct = 78.0,
            precipBaseProbPct = 45.0,
            cloudBasePct = 62.0,
            weatherSeed = 42,
        )
        val warmConditions = (0 until 365 step 2).map {
            ClimateEngine.compute(warmHumid, refEpoch + it * 86_400_000L).condition
        }
        assertTrue("暖湿点位应出现雷阵雨", warmConditions.any { it.contains("雷") })

        val cold = warmHumid.copy(
            bodyId = "earth_test_cold",
            latitudeDeg = 42.0,
            earthBaseHighC = -6.0,
            humidityBasePct = 82.0,
            precipBaseProbPct = 50.0,
            weatherSeed = 42,
        )
        val coldConditions = (0 until 365 step 2).map {
            ClimateEngine.compute(cold, refEpoch + it * 86_400_000L).condition
        }
        assertTrue("寒冷点位不应出现雷阵雨", coldConditions.none { it.contains("雷") })
    }

    @Test
    fun earth_offline_curve_is_bounded() {
        val s = ClimateEngine.compute(
            ClimateSpec(
                model = ClimateModelKind.EARTH, bodyId = "earth", latitudeDeg = 22.5, longitudeEastDeg = 114.0,
                earthBaseTempC = 18.0, earthBaseHighC = 22.0, earthBaseLowC = 14.0,
            ),
            refEpoch,
        )
        assertTrue(s.lowC <= s.temperatureC && s.temperatureC <= s.highC)
        assertEquals(15, s.forecast15.size)
    }

    @Test
    fun earth_seasonal_cycle_follows_solar_declination() {
        val spec = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth", latitudeDeg = 28.0, longitudeEastDeg = 86.9,
            earthBaseTempC = -33.0, earthBaseHighC = -29.0, earthBaseLowC = -43.0,
        )
        val winter = ClimateEngine.compute(spec, Instant.parse("2026-12-21T06:00:00Z").toEpochMilli())
        val summer = ClimateEngine.compute(spec, Instant.parse("2026-06-21T06:00:00Z").toEpochMilli())
        assertTrue("summer ${summer.temperatureC} should exceed winter ${winter.temperatureC}",
            summer.temperatureC - winter.temperatureC >= 6)
    }

    @Test
    fun airless_forecast_uses_daily_range_not_full_lunation() {
        val s = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon", latitudeDeg = 0.0),
            refEpoch,
        )
        // 状态行与当日/3 日/15 日同源：都用当日 ±0.5 地球日窗口，不再用整月极值。
        assertTrue("today range ${s.highC - s.lowC}", s.highC - s.lowC < 40)
        assertEquals(s.forecast15[0].highC, s.highC)
        assertEquals(s.forecast15[0].lowC, s.lowC)
        assertEquals(s.forecast[0].highC, s.highC)
        assertEquals(s.forecast[0].lowC, s.lowC)
        s.forecast15.forEach { assertTrue(it.lowC <= it.highC) }
    }

    @Test
    fun hourly_labels_follow_device_clock_for_special_bodies() {
        val epoch = Instant.parse("2026-12-25T11:29:00Z").toEpochMilli()
        val expectedHour = java.time.Instant.ofEpochMilli(epoch)
            .atZone(java.time.ZoneId.systemDefault()).hour
        val s = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.MOON, bodyId = "moon", latitudeDeg = 0.0),
            epoch,
        )
        assertEquals(25, s.hourly.size)
        assertEquals("现在", s.hourly[1].timeLabel)
        assertEquals(String.format(java.util.Locale.US, "%02d:00", ((expectedHour - 1 + 24) % 24)), s.hourly[0].timeLabel)
        assertEquals(String.format(java.util.Locale.US, "%02d:00", ((expectedHour + 1) % 24)), s.hourly[2].timeLabel)
        for (i in 3 until s.hourly.size) {
            val prev = s.hourly[i - 1].timeLabel.substring(0, 2).toInt()
            val cur = s.hourly[i].timeLabel.substring(0, 2).toInt()
            assertEquals((prev + 1) % 24, cur)
        }
    }

    @Test
    fun hourly_glyph_follows_local_daylight() {
        val spec = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth", latitudeDeg = 0.0, longitudeEastDeg = 0.0,
            earthBaseTempC = 20.0, earthBaseHighC = 24.0, earthBaseLowC = 16.0,
        )
        val noon = ClimateEngine.compute(spec, Instant.parse("2026-12-23T12:00:00Z").toEpochMilli())
        val midnight = ClimateEngine.compute(spec, Instant.parse("2026-12-23T00:00:00Z").toEpochMilli())
        assertEquals(com.xinghou.core.model.WeatherGlyphKind.CLOUD_SUN, noon.glyph)
        assertEquals(com.xinghou.core.model.WeatherGlyphKind.MOON, midnight.glyph)
    }

    @Test
    fun moon_mean_bias_is_reduced_by_hayne_conductivity() {
        // 整月极值直接校验温度曲线本身（状态行/当日预报已改为当日窗口口径）。
        val curveK = ClimateEngine.airlessCurveK("moon", 0.0)
        val lowC = kotlin.math.round(curveK.minOrNull()!! - 273.15).toInt()
        val highC = kotlin.math.round(curveK.maxOrNull()!! - 273.15).toInt()
        assertTrue("lunation low $lowC", lowC in -185..-165)
        assertTrue("lunation high $highC", highC in 105..120)
    }

    @Test
    fun exoplanet_landable_and_equilibrium_models() {
        val rocky = ClimateEngine.compute(
            ClimateSpec(
                model = ClimateModelKind.EXOPLANET, bodyId = "exoplanet",
                latitudeDeg = 0.0, longitudeEastDeg = 90.0,
                referenceTempK = 228.48 + 33.0, dayNightAmpK = 1.5,
                tidallyLocked = true, orbitalPeriodDays = 6.101,
            ),
            refEpoch,
        )
        assertEquals(-12, rocky.temperatureC)
        assertTrue(rocky.lowC <= rocky.temperatureC && rocky.temperatureC <= rocky.highC)
        assertEquals(15, rocky.forecast15.size)

        val hot = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.EQUILIBRIUM, bodyId = "exoplanet", referenceTempK = 1209.0),
            refEpoch,
        )
        assertEquals(936, hot.temperatureC)
        assertEquals(hot.temperatureC, hot.highC)
        assertEquals(hot.temperatureC, hot.lowC)
    }

    @Test
    fun mars_global_storm_narrows_diurnal_range() {
        val spec = ClimateSpec(
            model = ClimateModelKind.MARS, bodyId = "mars",
            latitudeDeg = 18.44, longitudeEastDeg = 77.45, tau = 0.42,
        )
        // 全球风暴概率化：约一半年份有风暴（Zurek & Martin 1993：20 个火星年 9 有 11 无），非固定 3 年周期
        val stormTauYears = (36..100).count { ClimateEngine.marsTau(251.0, it, 0.42) > 6.0 }
        assertTrue("应有约一半年份出现全球风暴（实测 $stormTauYears/65）", stormTauYears in 15..35)
        val stormYear = (36..100).first { ClimateEngine.marsTau(251.0, it, 0.42) > 6.0 }
        val quietYear = (36..100).first { ClimateEngine.marsTau(251.0, it, 0.42) < 1.0 }
        // 风暴年 Ls≈251°（近日点）附近应达尘暴级
        assertTrue(ClimateEngine.marsTau(251.0, stormYear, 0.42) in 6.0..9.0)
        val anchor = Instant.parse("2021-02-07T00:00:00Z")
        val stormEpoch = anchor.plusSeconds(((stormYear - 36) * 686.98 + 479).roundToLong() * 86_400L).toEpochMilli()
        val quietEpoch = anchor.plusSeconds(((quietYear - 36) * 686.98 + 479).roundToLong() * 86_400L).toEpochMilli()
        val storm = ClimateEngine.compute(spec, stormEpoch)
        val quiet = ClimateEngine.compute(spec, quietEpoch)
        assertEquals(stormYear, ClimateEngine.marsYear(stormEpoch))
        assertEquals(quietYear, ClimateEngine.marsYear(quietEpoch))
        assertTrue("storm ${storm.highC - storm.lowC} vs quiet ${quiet.highC - quiet.lowC}",
            storm.highC - storm.lowC < quiet.highC - quiet.lowC)
        assertTrue(storm.condition == "尘暴")
        assertTrue(storm.pillText?.contains("km") == true)
        // 防止高尘向下长波发射率失控：全球风暴下仍应是严寒而非异常高温
        assertTrue("storm high ${storm.highC}", storm.highC in -90..-20)
        assertTrue("storm low ${storm.lowC}", storm.lowC in -110..-60)
    }

    @Test
    fun hd189733b_upgradesToGlassRainWithoutChangingCloudTopTemperature() {
        val spec = ClimateSpec(model = ClimateModelKind.EQUILIBRIUM, bodyId = "exo_hd_189733b", referenceTempK = 1209.0)
        val s = ClimateEngine.compute(spec, refEpoch)
        assertEquals("玻璃雨", s.condition)
        assertEquals("玻璃雨", s.nightCondition)
        assertEquals(com.xinghou.core.model.WeatherGlyphKind.RAIN, s.glyph)
        assertEquals(936, s.temperatureC)
        assertTrue(s.forecast15.all { it.condition == "玻璃雨" })
        assertTrue(s.forecast15.first().windText?.contains("超音速风") == true)
        // 风场与雨量指标口径一致：风场不再被“高空风”覆盖，玻璃雨不伪造地球雨量
        assertTrue(s.wind?.label?.contains("超音速风") == true)
        assertEquals(0.0, s.metrics.precipMm ?: 0.0, 1e-6)
        // 其他热木星仍保持云层/炽热条件，避免误伤
        val other = ClimateEngine.compute(spec.copy(bodyId = "exoplanet"), refEpoch)
        assertEquals("高温 云层", other.condition)
    }

    @Test
    fun marsLowDustSeasonShowsWaterIceCloudAndPolarFrost() {
        // 使用目录真实 τ=0.42 与北极高原纬度，防止合成低 τ 掩盖季节 τ 对霜/云的掩蔽。
        val equatorial = ClimateSpec(
            model = ClimateModelKind.MARS, bodyId = "mars",
            latitudeDeg = 10.0, longitudeEastDeg = 77.45, tau = 0.42,
        )
        val northPolar = equatorial.copy(bodyId = "mars_037", latitudeDeg = 87.32)
        val eqConds = (0 until 700 step 5).map {
            ClimateEngine.compute(equatorial, refEpoch + it * 86_400_000L).condition
        }
        val polarConds = (0 until 700 step 5).map {
            ClimateEngine.compute(northPolar, refEpoch + it * 86_400_000L).condition
        }
        assertTrue("赤道远日点季应出现水冰云", eqConds.any { it == "水冰云" })
        assertTrue("北极高原冬季应出现 CO₂ 霜", polarConds.any { it == "CO₂ 霜" })
        assertTrue("北极高原秋季应出现极冠云", polarConds.any { it == "极冠云" })
        // 沙尘优先：高 τ 仍必须显示尘暴
        val dusty = equatorial.copy(tau = 3.2)
        assertEquals("尘暴", ClimateEngine.compute(dusty, refEpoch).condition)
    }

    @Test
    fun earthRainSnowIntensityAndMetricsStayConsistent() {
        val warmHumid = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth_test_intensity",
            latitudeDeg = 23.1, longitudeEastDeg = 113.3,
            earthBaseHighC = 28.0, humidityBasePct = 80.0,
            precipBaseProbPct = 85.0, cloudBasePct = 62.0, weatherSeed = 42,
        )
        val wet = (0 until 120).map {
            ClimateEngine.compute(warmHumid, refEpoch + it * 86_400_000L)
        }.filter { it.condition in setOf("小雨", "中雨", "大雨", "雷阵雨") }
        assertTrue("应出现大雨", wet.any { it.condition == "大雨" })
        assertTrue("应出现中雨", wet.any { it.condition == "中雨" })
        assertTrue("应出现小雨", wet.any { it.condition == "小雨" })
        wet.forEach { s ->
            val hourlyMax = s.hourly.mapNotNull { it.precipitationMm }.maxOrNull() ?: 0.0
            assertEquals("指标雨量应与逐时同源 ${s.condition}", hourlyMax, s.metrics.precipMm ?: -1.0, 1e-6)
        }

        val coldSnow = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth_test_snow",
            latitudeDeg = 60.0, longitudeEastDeg = 10.0,
            earthBaseHighC = -1.0, humidityBasePct = 75.0,
            precipBaseProbPct = 85.0, cloudBasePct = 70.0, weatherSeed = 77,
        )
        val heavyCold = coldSnow.copy(bodyId = "earth_test_heavy_snow", earthBaseHighC = -10.0, weatherSeed = 91)
        val snowConds = (0 until 120).flatMap { k ->
            listOf(
                ClimateEngine.compute(coldSnow, refEpoch + k * 86_400_000L),
                ClimateEngine.compute(heavyCold, refEpoch + k * 86_400_000L),
            )
        }.filter { it.condition.contains("雪") }
        assertTrue("应出现小雪", snowConds.any { it.condition == "小雪" })
        assertTrue("应出现降雪", snowConds.any { it.condition == "降雪" })
        assertTrue("应出现大雪", snowConds.any { it.condition == "大雪" })
    }

    @Test
    fun dryColdPointDoesNotGetWarmSeasonIntensityLeak() {
        val cold = ClimateSpec(
            model = ClimateModelKind.EARTH, bodyId = "earth_test_cold_dry",
            latitudeDeg = 42.0, longitudeEastDeg = 90.0,
            earthBaseHighC = -12.0, humidityBasePct = 40.0,
            precipBaseProbPct = 20.0, cloudBasePct = 30.0, weatherSeed = 19,
        )
        val conds = (0 until 90).map {
            ClimateEngine.compute(cold, refEpoch + it * 86_400_000L).condition
        }
        assertTrue(conds.none { it.contains("雷") })
        assertTrue(conds.none { it == "大雨" || it == "中雨" })
    }

    @Test
    fun venusConditionsStaySulfuricWithWeakDischargeVariants() {
        val spec = ClimateSpec(model = ClimateModelKind.VENUS, bodyId = "venus", referenceTempK = 737.0)
        val conds = (0 until 40).map {
            ClimateEngine.compute(spec, refEpoch + it * 12L * 3_600_000L).condition
        }
        assertTrue("所有金星条件都应属于硫酸云", conds.all { it.startsWith("硫酸云") })
        assertTrue("应出现超旋变体", conds.any { it == "硫酸云 超旋" })
        assertTrue("应出现放电迹象变体（Akatsuki 零检出后仅低概率呈现）", conds.any { it == "硫酸云 放电迹象" })
        assertTrue("应保留基础硫酸云", conds.any { it == "硫酸云" })
        assertTrue("金星不应出现地球降雨条件", conds.none { it.contains("雨") })
    }

    @Test
    fun giantConditionsCoverGreatRedSpotDarkSpotThunderAndPolarHaze() {
        fun giant(bodyId: String, lat: Double): ClimateSpec = ClimateSpec(
            model = ClimateModelKind.GIANT, bodyId = bodyId, latitudeDeg = lat,
            referenceTempK = 165.0, reference01BarK = 112.0, latitudeAmpK = 3.0,
            referencePressureBar = 1.0,
        )
        val epochs = (0 until 120).map { refEpoch + it * 6L * 3_600_000L }
        fun conds(spec: ClimateSpec) = epochs.map { ClimateEngine.compute(spec, it).condition }.distinct()

        val grs = ClimateEngine.compute(giant("jupiter", -22.0), refEpoch).condition
        assertEquals("大红斑 风暴", grs)
        assertEquals("极区 风暴", ClimateEngine.compute(giant("jupiter", 75.0), refEpoch).condition)
        val jupiterBelt = conds(giant("jupiter", 0.0))
        assertTrue("木星应出现氨云雷暴", jupiterBelt.any { it == "氨云 雷暴" })
        assertTrue("木星应保留氨云", jupiterBelt.any { it == "氨云" })

        assertEquals("六边形急流", ClimateEngine.compute(giant("saturn", 78.0), refEpoch).condition)
        assertEquals("极区 风暴", ClimateEngine.compute(giant("saturn", -75.0), refEpoch).condition)
        val saturnMid = conds(giant("saturn", 10.0))
        assertTrue("土星应出现纬向云带", saturnMid.any { it == "纬向云带" })
        assertTrue("土星应出现氨云雷暴", saturnMid.any { it == "氨云 雷暴" })

        assertEquals("极区 甲烷霾", ClimateEngine.compute(giant("uranus", 80.0), refEpoch).condition)
        assertEquals("极区 甲烷霾", ClimateEngine.compute(giant("uranus", -80.0), refEpoch).condition)
        val uranusMid = conds(giant("uranus", 0.0))
        assertTrue("天王星应出现甲烷云", uranusMid.any { it == "甲烷云" })
        assertTrue("天王星应出现甲烷云风暴", uranusMid.any { it == "甲烷云 风暴" })

        // 大暗斑为瞬变事件：跨多个 5 年周期扫描，应既有活跃期也有空窗期（证伪"常驻 35% 槽位"旧口径）
        val neptuneSpot = (0 until 260).map {
            ClimateEngine.compute(giant("neptune", -20.0), refEpoch + it * 8L * 86_400_000L).condition
        }
        assertTrue("海王星应在瞬变窗口内出现大暗斑风暴", neptuneSpot.any { it == "大暗斑 风暴" })
        assertTrue("大暗斑空窗期不应出现风暴（瞬变而非常驻）", neptuneSpot.count { it == "大暗斑 风暴" } < neptuneSpot.size / 2)
        assertTrue("海王星应保留强风", neptuneSpot.any { it == "强风" })
    }

    @Test
    fun forecast_wind_text_present_for_all_models() {
        val samples = listOf(
            ClimateModelKind.GIANT to ClimateSpec(
                model = ClimateModelKind.GIANT, bodyId = "jupiter", referenceTempK = 165.0,
                reference01BarK = 112.0, latitudeAmpK = 3.0,
            ),
            ClimateModelKind.VENUS to ClimateSpec(model = ClimateModelKind.VENUS, bodyId = "venus", referenceTempK = 737.0),
            ClimateModelKind.SUN to ClimateSpec(model = ClimateModelKind.SUN, bodyId = "sun", referenceTempK = 5772.0),
            ClimateModelKind.PLUTO to ClimateSpec(model = ClimateModelKind.PLUTO, bodyId = "pluto"),
            ClimateModelKind.EQUILIBRIUM to ClimateSpec(model = ClimateModelKind.EQUILIBRIUM, bodyId = "exo", referenceTempK = 1209.0),
        )
        samples.forEach { (model, spec) ->
            val s = ClimateEngine.compute(spec, refEpoch)
            assertTrue("$model windText blank", s.forecast15.all { !it.windText.isNullOrBlank() })
        }
    }

    @Test
    fun pluto_energy_balance_matches_fact_sheet_range() {
        val curve = ClimateEngine.plutoCurveK(ClimateEngine.plutoSunDistanceAu(refEpoch), 7.62)
        val range = curve.maxOrNull()!! - curve.minOrNull()!!
        assertTrue("pluto range $range", range in 3.0..15.0)

        val s = ClimateEngine.compute(
            ClimateSpec(model = ClimateModelKind.PLUTO, bodyId = "pluto",
                latitudeDeg = 7.62, longitudeEastDeg = 183.22),
            refEpoch,
        )
        assertTrue("pluto ${s.temperatureC}", s.temperatureC in -248..-235)
        assertEquals(s.forecast15[0].highC, s.highC)
        assertEquals(s.forecast15[0].lowC, s.lowC)
        assertTrue(s.lowC <= s.temperatureC && s.temperatureC <= s.highC)
    }
}
