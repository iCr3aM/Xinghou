package com.xinghou.core.domain.climate

import com.xinghou.core.model.AdviceIcon
import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant

class SpecialWeatherEngineTest {
    private fun base(id: String) = CelestialBody(
        id = id,
        parentBodyId = id,
        parentNameZh = "测试",
        nameZh = "测试",
        nameEn = "Test",
        bodyType = BodyType.BLACK_HOLE,
        landable = false,
        primaryMetricLabel = "吸积流电子温度",
        temperatureKind = TemperatureKind.ACCRETION_PLASMA,
        locationName = "测试",
        condition = "监测中",
        temperatureC = 0,
        highC = 0,
        lowC = 0,
        environmentPill = EnvironmentPill("", PillKind.RADIATION),
        scene = SceneSpec(SceneKind.BLACK_HOLE, 0, 0, 0, 0, 0, 0, 0, 0),
        forecast = emptyList(),
        forecast15 = emptyList(),
        hourly = emptyList(),
        details = emptyList(),
        advice = emptyList(),
        extremeTemperatureK = 1.0e10,
    )

    @Test
    fun europaDoesNotForecastAnUnverifiedGeyserCycle() {
        val europa = SpecialWeatherEngine.compute(base("europa"), 0L)
        assertFalse(europa.condition.contains("喷泉"))
        assertFalse(europa.forecast15.any { it.condition.contains("喷泉") })
        assertFalse(europa.alerts.any { it.title.contains("喷泉") })
        assertTrue(SpecialWeatherEngine.compute(base("enceladus"), 0L).condition.contains("喷泉"))
    }

    @Test
    fun all_18_profiles_generate_25_hourly_15_daily_and_extreme_temperature() {
        val ids = listOf(
            "bh_sgr_a","bh_m87","bh_cyg_x1","bh_ss433","quasar_3c273","star_betelgeuse","star_eta_carinae",
            "sn1987a","crab_nebula","cas_a","tycho_snr","sgr_1806_20","sgr_j1935_2154","titan","io",
            "enceladus","wasp_76b","cancri_55_e",
            "bh_grs1915","bh_v404_cyg","nova_rs_ophiuchi","nova_t_coronae_borealis",
            "sn1006","kepler_snr","crab_pulsar","triton","europa","ceres","kelt_9b","k2_141b","milky_way",
            "bennu","comet_67p","charon","mimas","miranda",
            "star_sirius_b","star_luhman_16b","vela_pulsar","jwst_l2",
            "trappist_1b","trappist_1c","trappist_1d","trappist_1f","trappist_1g","trappist_1h",
            "lhs_3844b","kepler_10b","wasp_121b","kepler_16b","toi_700_d","ross_128b",
            "voyager_1","voyager_2","pioneer_10","pioneer_11",
        )
        ids.forEach { id ->
            assertNotNull("profile $id", SpecialWeatherEngine.profileFor(id))
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            assertEquals("$id hourly", 25, out.hourly.size)
            assertEquals("now", "现在", out.hourly[1].timeLabel)
            assertEquals("$id daily", 15, out.forecast15.size)
            assertEquals("$id forecast", 3, out.forecast.size)
            assertTrue("$id extreme", (out.extremeTemperatureK ?: 0.0) > 0.0)
            assertTrue("$id advice", out.advice.size == 6)
            assertTrue("$id icons", out.advice.map { it.icon }.distinct().size == 6)
            assertTrue("$id advice labels", out.advice.all { it.label.isNotBlank() && it.label.length <= 6 })
        }
    }

    @Test
    fun sgr_a_uses_calibrated_poisson_probability_and_other_activity_objects_stay_null() {
        val sgrA = SpecialWeatherEngine.compute(base("bh_sgr_a"), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
        assertEquals("PROBABILITY", sgrA.forecastKind)
        val spec = SpecialWeatherEngine.profileFor("bh_sgr_a")!!.eventRate!!
        assertTrue(spec.calibrated)
        assertEquals("POISSON", spec.mode)
        assertEquals(78, probabilityWindow(spec, 24.0))
        assertEquals(6, probabilityWindow(spec, 1.0))
        assertTrue(sgrA.forecast15.all { it.probability == 78 && it.probabilityCalibrated })
        assertTrue(sgrA.hourly.all { it.probability == 6 && it.probabilityCalibrated })
        val withDetails = base("bh_sgr_a").copy(
            details = listOf(
                com.xinghou.core.model.DetailMetric("温度基准", "x", "x"),
                com.xinghou.core.model.DetailMetric("观测层", "x", "x"),
            ),
        )
        val sgrWithDetails = SpecialWeatherEngine.compute(withDetails, Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
        assertTrue(sgrWithDetails.details[1].caption.contains("24 小时活动概率约 78%"))
        assertTrue(sgrA.alerts.any { it.kind == com.xinghou.core.model.HazardKind.WATCH && it.probabilityPct == null })

        listOf("bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154").forEach { id ->
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            assertEquals("$id forecastKind", "PROBABILITY", out.forecastKind)
            assertTrue("$id hourly", out.hourly.all { it.probability == null && !it.probabilityCalibrated })
            assertTrue("$id forecast", out.forecast15.all { it.probability == null && !it.probabilityCalibrated })
        }
    }

    @Test
    fun k2_141b_rock_rain_cycle_reaches_risk_alert_and_advice() {
        val baseTime = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        val profile = SpecialWeatherEngine.profileFor("k2_141b")!!
        val conditions = (0 until 16).map { k ->
            val t = baseTime + (k * profile.periodHours * 3_600_000.0 / 16.0).toLong()
            SpecialWeatherEngine.compute(base("k2_141b"), t)
        }
        assertTrue("岩雨应出现", conditions.any { it.condition == "岩雨" })
        assertTrue("岩浆海应出现", conditions.any { it.condition == "岩浆海" })
        assertTrue("超音速风应出现", conditions.any { it.condition == "超音速风" })
        val rain = conditions.first { it.condition == "岩雨" }
        assertTrue(rain.alerts.any { it.title == "岩雨风险" })
        assertTrue(rain.advice.any { it.label == "岩雨避让" })
        assertEquals(6, rain.advice.size)
    }

    @Test
    fun titan_methane_rain_phase_reaches_risk_alert() {
        val out = SpecialWeatherEngine.compute(base("titan"), 0L)
        assertEquals("甲烷雨", out.condition)
        assertTrue(out.alerts.any { it.title == "甲烷雨风险" && it.kind == com.xinghou.core.model.HazardKind.RISK })
        assertTrue(out.metrics.precipProbabilityPct == null)
        assertTrue(out.hourly.all { it.probability == null })
    }

    @Test
    fun event_novae_never_fabricate_periodic_outburst_and_xray_binaries_stay_quiet() {
        val tCrbWindowMillis = (0.83 * 700800.0 * 3_600_000.0).toLong()
        val tCrb = SpecialWeatherEngine.compute(base("nova_t_coronae_borealis"), tCrbWindowMillis)
        assertTrue(tCrb.condition.contains("低态") || tCrb.condition.contains("宁静"))
        assertTrue((listOf(tCrb.condition) + tCrb.forecast15.map { it.condition }).none { it.contains("新星爆发") })

        val v404 = SpecialWeatherEngine.compute(base("bh_v404_cyg"), 0L)
        assertTrue(v404.condition == "吸积稳定")
        assertTrue((listOf(v404.condition) + v404.forecast15.map { it.condition }).none { it.contains("X 射线暴") })
        assertTrue(v404.alerts.any { it.kind == com.xinghou.core.model.HazardKind.WATCH })
    }

    @Test
    fun probability_objects_never_leak_uncalibrated_probability_text() {
        listOf("bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154").forEach { id ->
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            assertTrue("$id hourly", out.hourly.all { it.probability == null })
            assertTrue("$id forecast", out.forecast15.all { it.probability == null })
            assertTrue("$id metrics", out.metrics.precipProbabilityPct == null)
            assertTrue("$id alerts", out.alerts.all { it.probabilityPct == null })
            assertTrue("$id advice", out.advice.none { it.reason.contains("概率") || it.detail.contains("概率") })
            assertTrue("$id details", out.details.none { it.caption.contains("概率约") })
        }
    }

    @Test
    fun extreme_temperature_bounds_contain_current_temperature() {
        listOf("titan", "bh_sgr_a", "wasp_76b", "wasp_76b", "kelt_9b").distinct().forEach { id ->
            val out = SpecialWeatherEngine.compute(base(id), Instant.parse("2026-12-24T00:00:00Z").toEpochMilli())
            val cur = out.extremeTemperatureK ?: 0.0
            assertTrue("$id high", (out.extremeHighK ?: 0.0) >= cur)
            assertTrue("$id low", (out.extremeLowK ?: 0.0) <= cur)
        }
    }

    @Test
    fun profile_periods_and_event_kinds_match_documented_values() {
        val ss433 = SpecialWeatherEngine.profileFor("bh_ss433")!!
        assertEquals(3897.6, ss433.periodHours, 0.01)
        assertEquals("PRECESSION", ss433.periodKind)
        assertEquals(313.92, ss433.orbitPeriodHours!!, 0.01)
        assertEquals(3897.6, ss433.precessionPeriodHours!!, 0.01)
        assertEquals(155.35, SpecialWeatherEngine.profileFor("bh_v404_cyg")!!.periodHours, 0.01)
        assertEquals(134.40, SpecialWeatherEngine.profileFor("bh_cyg_x1")!!.periodHours, 0.05)
        assertEquals(812.4, SpecialWeatherEngine.profileFor("bh_grs1915")!!.periodHours, 0.1)
        assertEquals(382.69, SpecialWeatherEngine.profileFor("titan")!!.periodHours, 0.01)
        assertEquals("SOLAR_DAY", SpecialWeatherEngine.profileFor("titan")!!.periodKind)
        assertEquals(42.46, SpecialWeatherEngine.profileFor("io")!!.periodHours, 0.01)
        assertEquals(35.547, SpecialWeatherEngine.profileFor("kelt_9b")!!.periodHours, 0.01)
        assertEquals(43.44, SpecialWeatherEngine.profileFor("wasp_76b")!!.periodHours, 0.01)
        assertEquals(17.68, SpecialWeatherEngine.profileFor("cancri_55_e")!!.periodHours, 0.01)
        assertEquals(6.728, SpecialWeatherEngine.profileFor("k2_141b")!!.periodHours, 0.01)
        assertEquals(2049.0, SpecialWeatherEngine.profileFor("k2_141b")!!.baseTempK, 0.01)
        assertEquals("ORBIT", SpecialWeatherEngine.profileFor("k2_141b")!!.periodKind)
        assertEquals("EVENT", SpecialWeatherEngine.profileFor("nova_t_coronae_borealis")!!.forecastKind)
        assertEquals("EVENT", SpecialWeatherEngine.profileFor("nova_rs_ophiuchi")!!.forecastKind)
        assertEquals("DETERMINISTIC", SpecialWeatherEngine.profileFor("bh_v404_cyg")!!.forecastKind)
        assertEquals("NONE", SpecialWeatherEngine.profileFor("bh_m87")!!.periodKind)
        assertEquals("WATCH", SpecialWeatherEngine.profileFor("bh_m87")!!.eventRate!!.mode)
        assertNull(SpecialWeatherEngine.profileFor("bh_cyg_x1")!!.eventRate)
    }

    @Test
    fun all_profiles_probability_flags_stay_consistent() {
        val ids = allProfileIds()
        val now = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        ids.forEach { id ->
            val profile = SpecialWeatherEngine.profileFor(id)!!
            val calibrated = profile.eventRate?.calibrated == true
            val out = SpecialWeatherEngine.compute(base(id), now)
            out.forecast15.forEach { day ->
                if (day.probability != null) {
                    assertTrue("$id day calibrated flag", day.probabilityCalibrated)
                }
                if (!calibrated) assertNull("$id day probability", day.probability)
            }
            out.hourly.forEach { hour ->
                if (hour.probability != null) {
                    assertTrue("$id hour calibrated flag", hour.probabilityCalibrated)
                }
                if (!calibrated) assertNull("$id hour probability", hour.probability)
            }
            if (calibrated) {
                val expectedDay = probabilityWindow(profile.eventRate, 24.0)
                assertNotNull("$id expected day probability", expectedDay)
                assertTrue("$id day probability matches window", out.forecast15.all { it.probability == expectedDay })
            }
        }
    }

    @Test
    fun watch_objects_never_emit_alert_words_or_fake_periods() {
        val watchIds = listOf(
            "bh_m87", "quasar_3c273", "sgr_1806_20", "sgr_j1935_2154", "nova_rs_ophiuchi",
            "nova_t_coronae_borealis", "sn1987a", "crab_nebula", "cas_a", "tycho_snr",
            "sn1006", "kepler_snr", "crab_pulsar", "milky_way", "vela_pulsar",
        )
        val alertWords = listOf("强耀发", "巨耀发警戒", "新星爆发")
        val baseTime = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        watchIds.forEach { id ->
            val profile = SpecialWeatherEngine.profileFor(id)!!
            assertEquals("$id mode", "WATCH", profile.eventRate?.mode)
            assertFalse("$id calibrated", profile.eventRate?.calibrated == true)
            assertEquals("$id periodKind", "NONE", profile.periodKind)
            assertEquals("$id swingK", 0.0, profile.swingK, 1e-9)
            val out = SpecialWeatherEngine.compute(base(id), baseTime)
            val conditions = listOf(out.condition) + out.forecast15.map { it.condition }
            alertWords.forEach { word ->
                assertTrue("$id must not contain $word", conditions.none { it.contains(word) })
            }
            assertTrue("$id hourly probability", out.hourly.all { it.probability == null })
            assertTrue("$id daily probability", out.forecast15.all { it.probability == null })
        }
    }

    @Test
    fun novae_never_fabricate_outburst_at_any_phase() {
        val start = Instant.parse("2026-01-01T00:00:00Z").toEpochMilli()
        listOf("nova_rs_ophiuchi", "nova_t_coronae_borealis").forEach { id ->
            for (step in 0 until 100) {
                val at = start + step * 3_600_000L * 37L
                val out = SpecialWeatherEngine.compute(base(id), at)
                val conditions = listOf(out.condition) + out.forecast15.map { it.condition }
                assertTrue("$id step $step", conditions.none { it.contains("新星爆发") })
                assertTrue("$id step $step low", conditions.all { it.contains("低态") || it.contains("宁静") })
            }
        }
    }

    @Test
    fun catalog_special_spec_matches_engine_profiles() {
        val file = findRepoFile("core/data/src/main/assets/offline/catalog_special_v11.json")
        val text = file.readText(Charsets.UTF_8)
        val bodyPattern = Regex("\\{\\s*\"bodyId\": \"([a-z0-9_]+)\"")
        val ids = bodyPattern.findAll(text).map { it.groupValues[1] }.toList()
        assertEquals(56, ids.size)
        ids.forEach { id ->
            val profile = SpecialWeatherEngine.profileFor(id) ?: error("缺少 profile $id")
            val block = text.substringAfter("\"bodyId\": \"$id\"")
            val periodKind = Regex("\"periodKind\": \"([A-Z_]+)\"").find(block)?.groupValues?.get(1)
            val periodHours = Regex("\"periodHours\": ([0-9.]+)").find(block)?.groupValues?.get(1)?.toDouble()
            val swingK = Regex("\"swingK\": ([0-9.eE+\\-]+)").find(block)?.groupValues?.get(1)?.toDouble()
            val baseK = Regex("\"baseTempK\": ([0-9.eE+\\-]+)").find(block)?.groupValues?.get(1)?.toDouble()
            assertEquals("$id periodKind", profile.periodKind, periodKind)
            assertEquals("$id periodHours", profile.periodHours, periodHours ?: Double.NaN, 1e-6)
            assertEquals("$id swingK", profile.swingK, swingK ?: Double.NaN, 1e-6)
            assertEquals("$id baseTempK", profile.baseTempK, baseK ?: Double.NaN, 1e-6)
            val hasPoisson = block.substringBefore("\"bodyId\"").contains("\"mode\": \"POISSON\"")
            assertEquals("$id calibrated mode", profile.eventRate?.mode == "POISSON", hasPoisson)
            if (profile.eventRate?.calibrated == true) {
                assertTrue("$id referenceUrl", profile.eventRate!!.referenceUrl.startsWith("https://"))
            }
        }
    }

    @Test
    fun tier1_expansion_bodies_cover_their_phases_and_bounds() {
        val baseTime = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        // 贝努 4.296h 循环应覆盖昼面热循环与夜面深寒
        val bennu = (0 until 12).map {
            SpecialWeatherEngine.compute(base("bennu"), baseTime + (it * 4.296 * 3_600_000.0 / 12.0).toLong())
        }
        assertTrue("贝努应出现昼面热循环", bennu.any { it.condition == "昼面 热循环" })
        assertTrue("贝努应出现夜面深寒", bennu.any { it.condition == "夜面 深寒" })
        assertTrue("贝努应出现颗粒弹射", bennu.any { it.condition == "颗粒弹射" })
        // JWST 温度极值应覆盖 40–300 K 区间
        val jwst = SpecialWeatherEngine.compute(base("jwst_l2"), baseTime)
        val jwstCur = jwst.extremeTemperatureK ?: 0.0
        assertTrue("JWST 温度应在 40–300 K 区间", jwstCur in 40.0..300.0)
        assertTrue((jwst.extremeHighK ?: 0.0) >= 295.0)
        assertTrue((jwst.extremeLowK ?: 0.0) <= 50.0)
        // 冥卫一互锁周期 153.29h
        assertEquals(153.29, SpecialWeatherEngine.profileFor("charon")!!.periodHours, 0.01)
        assertEquals("ORBIT", SpecialWeatherEngine.profileFor("charon")!!.periodKind)
        // 天狼星 B 稳态无摆动
        val siriusB = SpecialWeatherEngine.profileFor("star_sirius_b")!!
        assertEquals(0.0, siriusB.swingK, 1e-9)
        assertEquals("NONE", siriusB.periodKind)
    }

    @Test
    fun batch_c_exoplanets_cover_bare_rock_and_temperate_phases() {
        val baseTime = Instant.parse("2026-12-24T00:00:00Z").toEpochMilli()
        // TRAPPIST-1b 裸岩相位应覆盖昼面灼热与夜面冷阱
        val b = (0 until 12).map {
            SpecialWeatherEngine.compute(base("trappist_1b"), baseTime + (it * 36.26 * 3_600_000.0 / 12.0).toLong())
        }
        assertTrue("裸岩应出现昼面灼热", b.any { it.condition == "昼面 灼热" })
        assertTrue("裸岩应出现夜面冷阱", b.any { it.condition == "夜面 冷阱" })
        // LHS 3844b 昼侧应触及 ~770 K 极值
        val lhs = SpecialWeatherEngine.compute(base("lhs_3844b"), baseTime)
        assertTrue("LHS 3844b 极值应达裸岩口径", (lhs.extremeHighK ?: 0.0) >= 750.0)
        // 宜居带候选无概率伪造，条件应属温和世界
        val d = (0 until 12).map {
            SpecialWeatherEngine.compute(base("trappist_1d"), baseTime + (it * 97.19 * 3_600_000.0 / 12.0).toLong())
        }
        assertTrue("宜居带候选应出现晨昏风暴", d.any { it.condition == "晨昏 风暴" })
        assertTrue(d.all { it.hourly.all { h -> h.probability == null } })
        // WASP-121b 金属云相位
        val w = (0 until 12).map {
            SpecialWeatherEngine.compute(base("wasp_121b"), baseTime + (it * 30.59 * 3_600_000.0 / 12.0).toLong())
        }
        assertTrue("WASP-121b 应出现金属云傍晚", w.any { it.condition == "金属云 傍晚" })
    }

    private fun findRepoFile(relative: String): File {
        var dir: File? = File("").absoluteFile
        while (dir != null) {
            val candidate = File(dir, relative)
            if (candidate.isFile) return candidate
            dir = dir.parentFile
        }
        error("找不到仓库文件 $relative")
    }

    private fun allProfileIds(): List<String> = listOf(
        "bh_sgr_a", "bh_m87", "bh_cyg_x1", "bh_ss433", "quasar_3c273", "star_betelgeuse", "star_eta_carinae",
        "sn1987a", "crab_nebula", "cas_a", "tycho_snr", "sgr_1806_20", "sgr_j1935_2154", "titan", "io",
        "enceladus", "wasp_76b", "cancri_55_e", "k2_141b", "bh_grs1915", "bh_v404_cyg", "nova_rs_ophiuchi",
        "nova_t_coronae_borealis", "sn1006", "kepler_snr", "crab_pulsar", "triton", "europa", "ceres",
        "kelt_9b", "milky_way", "bennu", "comet_67p", "charon", "mimas", "miranda",
        "star_sirius_b", "star_luhman_16b", "vela_pulsar", "jwst_l2",
        "trappist_1b", "trappist_1c", "trappist_1d", "trappist_1f", "trappist_1g", "trappist_1h",
        "lhs_3844b", "kepler_10b", "wasp_121b", "kepler_16b", "toi_700_d", "ross_128b",
        "voyager_1", "voyager_2", "pioneer_10", "pioneer_11",
    )
}
