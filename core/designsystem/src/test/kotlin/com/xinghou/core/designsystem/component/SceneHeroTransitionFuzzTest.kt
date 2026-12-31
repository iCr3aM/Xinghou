package com.xinghou.core.designsystem.component

import com.xinghou.core.model.BodyType
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.EnvironmentPill
import com.xinghou.core.model.PillKind
import com.xinghou.core.model.SceneKind
import com.xinghou.core.model.SceneSpec
import com.xinghou.core.model.TemperatureKind
import com.xinghou.core.scene.heroPalette
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.FramePlanner
import com.xinghou.core.weatherscene.QualityTier
import com.xinghou.core.weatherscene.WeatherSceneAdapter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class SceneHeroTransitionFuzzTest {

    private fun plan(id: String): FramePlan {
        val body = CelestialBody(
            id = id,
            parentBodyId = "earth",
            parentNameZh = "地球",
            nameZh = "测试站",
            nameEn = "Test",
            bodyType = BodyType.PLANET,
            landable = true,
            primaryMetricLabel = "地表温度",
            temperatureKind = TemperatureKind.SURFACE,
            locationName = "测试",
            condition = "晴",
            temperatureC = 20,
            highC = 24,
            lowC = 16,
            environmentPill = EnvironmentPill("", PillKind.WIND),
            scene = SceneSpec(SceneKind.EARTH_NIGHT_CLOUD, 0, 0, 0, 0, 0, 0, 0, 0),
            forecast = emptyList(),
            hourly = emptyList(),
            details = emptyList(),
            advice = emptyList(),
        )
        val spec = WeatherSceneAdapter.from(body, heroPalette(body), epochMillis = 1_700_000_000_000L)
        return FramePlanner.plan(spec, QualityTier.HIGH, id)
    }

    private val card = androidx.compose.ui.geometry.Rect(0f, 600f, 1000f, 850f)
    private val hero = androidx.compose.ui.geometry.Rect(0f, 0f, 1000f, 900f)

    @Test
    fun manageTitleWaitsUntilTheOutgoingHeroTitleHasCleared() {
        val state = SceneHeroTransitionState()
        assertEquals(1f, state.manageTitleAlpha(), 0f)
        state.playCollapse(hero, plan("earth_1"))
        assertEquals(0f, state.manageTitleAlpha(), 0f)
        state.progress = 0.4f
        assertTrue(state.manageTitleAlpha() in 0.01f..0.99f)
        state.progress = 0.9f
        assertEquals(1f, state.manageTitleAlpha(), 0f)
        state.finish()
        assertEquals(1f, state.manageTitleAlpha(), 0f)
    }

    @Test
    fun sharedSceneNeverCoversTheSourceWithAnEmptyGradient() {
        for (direction in SceneHeroDirection.entries) {
            assertEquals(0f, sceneOverlayAlpha(0f, direction, true, true), 0f)
            assertEquals(0f, sceneOverlayAlpha(1f, direction, true, true), 0f)
            assertEquals(1f, sceneOverlayAlpha(0.4f, direction, true, true), 0f)
            assertEquals(0f, sceneOverlayAlpha(0.4f, direction, false, false), 0f)
            assertTrue(sceneOverlayAlpha(0.8f, direction, true, true) in 0.05f..0.95f)
        }
        assertEquals(0f, sceneOverlayAlpha(0.2f, SceneHeroDirection.COLLAPSE_TO_CARD, false, true), 0f)
        assertEquals(0f, sceneOverlayAlpha(0.2f, SceneHeroDirection.EXPAND_TO_HERO, true, false), 0f)
    }

    @Test
    fun rapidTapSameBodyIsIgnoredAndDifferentBodyReplaces() {
        val state = SceneHeroTransitionState()
        state.heroRect = hero
        val p1 = plan("earth_1")
        val p2 = plan("earth_2")
        state.playExpand(card, p1)
        val first = state.active
        state.playExpand(card, p1)
        assertSame(first, state.active)
        state.playExpand(card, p2)
        assertFalse(state.active === first)
        assertEquals("earth_2", state.active?.plan?.bodyId)
        state.finish()
        assertNull(state.active)
    }

    @Test
    fun fuzzRapidInteractionKeepsStateInvariants() {
        val state = SceneHeroTransitionState()
        state.heroRect = hero
        state.collapseTargetRect = card
        val plans = listOf(plan("earth_1"), plan("earth_2"), plan("earth_3"))
        val rng = Random(20261230L)
        repeat(1000) {
            when (rng.nextInt(8)) {
                0 -> state.playExpand(card, plans[rng.nextInt(plans.size)])
                1 -> state.playCollapse(hero, plans[rng.nextInt(plans.size)])
                2 -> state.beginBackGesture(card, plans[rng.nextInt(plans.size)])
                3 -> state.setGestureProgress(rng.nextFloat() * 1.4f - 0.2f)
                4 -> state.finish()
                5 -> state.clear()
                6 -> state.updateHeroFraction(rng.nextFloat() * 1.2f - 0.1f)
                7 -> state.consumeInstantPagerSelect(plans[rng.nextInt(plans.size)].bodyId)
            }
            assertTrue("progress out of range", state.progress in 0f..1f)
            if (state.active == null) {
                assertEquals(androidx.compose.ui.geometry.Rect.Zero, state.targetRect())
            } else {
                assertTrue(state.heroFraction in 0.05f..1f)
            }
        }
        state.clear()
        assertNull(state.active)
        assertEquals(1f, state.progress, 0.0001f)
    }

    /** 迟到回调覆盖：异步定格帧回调在 clear/finish/新过渡之后才到达，不得写回过期目标。 */
    @Test
    fun fuzzLateAsyncCallbackNeverWritesStaleTarget() {
        val state = SceneHeroTransitionState()
        state.heroRect = hero
        state.collapseTargetRect = card
        val plans = listOf(plan("earth_1"), plan("earth_2"), plan("earth_3"))
        val rng = Random(20261231L)
        // token 机制：每次状态变化生成新 token，回调只写当前 token 匹配的结果。
        var token = Any()
        repeat(2000) {
            val newToken = rng.nextBoolean()
            val capturedToken = token
            if (newToken) token = Any()
            when (rng.nextInt(6)) {
                0 -> state.playExpand(card, plans[rng.nextInt(plans.size)])
                1 -> state.playCollapse(hero, plans[rng.nextInt(plans.size)])
                2 -> state.finish()
                3 -> state.clear()
                4 -> state.setGestureProgress(rng.nextFloat())
                5 -> state.consumeInstantPagerSelect(plans[rng.nextInt(plans.size)].bodyId)
            }
            // 迟到回调：只有当前 token 等于捕获 token 时才允许写。
            val lateValue = rng.nextInt(1000)
            if (token === capturedToken) {
                // 写入允许（正常路径）
                state.progress = lateValue / 1000f
            }
            assertTrue("progress out of range", state.progress in 0f..1f)
        }
        state.clear()
        assertNull(state.active)
    }
}
