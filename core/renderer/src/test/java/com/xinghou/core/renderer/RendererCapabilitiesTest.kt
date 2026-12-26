package com.xinghou.core.renderer

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.scene.HeroPalette
import com.xinghou.core.scene.SceneQuality
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RendererCapabilitiesTest {

    private val gl20 = RendererCapabilities.encodeGlEsVersion(2, 0)

    @Test
    fun encodeMatchesActivityManagerVersionEncoding() {
        assertEquals(196609, RendererCapabilities.GLES_3_1)
        assertEquals(196608, RendererCapabilities.GLES_3_0)
        assertEquals(196609, RendererCapabilities.encodeGlEsVersion(3, 1))
        assertEquals(gl20, RendererCapabilities.encodeGlEsVersion(2, 0))
    }

    @Test
    fun gles31WithComputeSelectsGles31Backend() {
        assertEquals(
            RendererBackend.GLES31,
            RendererCapabilities.select(RendererCapabilities.GLES_3_1, hasCompute = true, sdkInt = 35),
        )
    }

    @Test
    fun gles31WithoutComputeFallsBackToGles30() {
        assertEquals(
            RendererBackend.GLES30,
            RendererCapabilities.select(RendererCapabilities.GLES_3_1, hasCompute = false, sdkInt = 35),
        )
    }

    @Test
    fun gles30SelectsGles30WithoutCompute() {
        assertEquals(
            RendererBackend.GLES30,
            RendererCapabilities.select(RendererCapabilities.GLES_3_0, hasCompute = false, sdkInt = 26),
        )
    }

    @Test
    fun preGles3FallsBackToAgsOnApi33AndStaticOnLegacy() {
        assertEquals(RendererBackend.AGSL, RendererCapabilities.select(gl20, hasCompute = false, sdkInt = 33))
        assertEquals(RendererBackend.AGSL, RendererCapabilities.select(0, hasCompute = false, sdkInt = 35))
        assertEquals(RendererBackend.STATIC, RendererCapabilities.select(gl20, hasCompute = false, sdkInt = 32))
    }

    @Test
    fun belowMinSdkAlwaysStaticEvenWithGles31() {
        assertEquals(
            RendererBackend.STATIC,
            RendererCapabilities.select(RendererCapabilities.GLES_3_1, hasCompute = true, sdkInt = 25),
        )
    }

    @Test
    fun backendFlagsExposeGlesOnlyForGlBackends() {
        assertTrue(RendererBackend.GLES31.isGles)
        assertTrue(RendererBackend.GLES30.isGles)
        assertFalse(RendererBackend.AGSL.isGles)
        assertFalse(RendererBackend.STATIC.isGles)
    }

    @Test
    fun runtimeSwitchDefaultsOffAndRoutesToLegacyPath() {
        val modern = RendererCapabilities(RendererCapabilities.GLES_3_1, hasCompute = true, sdkInt = 35)
        assertEquals(RendererBackend.AGSL, RendererRuntime.resolveBackend(modern, glesEnabled = false))
        assertEquals(RendererBackend.GLES31, RendererRuntime.resolveBackend(modern, glesEnabled = true))

        val legacy = RendererCapabilities(gl20, hasCompute = false, sdkInt = 30)
        assertEquals(RendererBackend.STATIC, RendererRuntime.resolveBackend(legacy, glesEnabled = true))
        assertFalse(RendererRuntime.glesEnabled)
    }

    @Test
    fun surfaceSizeScalesByQualityTierAndStaticHasNoGlSurface() {
        assertEquals(IntSize(1000, 500), glesSurfaceSize(1000, 500, SceneQuality.HIGH))
        assertEquals(IntSize(750, 375), glesSurfaceSize(1000, 500, SceneQuality.MEDIUM))
        assertEquals(IntSize(500, 250), glesSurfaceSize(1000, 500, SceneQuality.LOW))
        assertEquals(IntSize.Zero, glesSurfaceSize(1000, 500, SceneQuality.STATIC))
        assertEquals(IntSize.Zero, glesSurfaceSize(0, 500, SceneQuality.HIGH))
        assertEquals(IntSize.Zero, glesSurfaceSize(1000, 0, SceneQuality.LOW))
        assertEquals(IntSize(1, 1), glesSurfaceSize(1, 1, SceneQuality.LOW))
    }

    @Test
    fun specFromPaletteKeepsOpaqueArgbColors() {
        val palette = HeroPalette(
            top = Color(0xFF102030),
            mid = Color(0xFF405060),
            bottom = Color(0xFF708090),
            accentStart = Color.Red,
            accentMid = Color.Green,
            accentEnd = Color.Blue,
            dustLevel = 0f,
            contentTop = Color.Black,
            contentMid = Color.Black,
            contentBottom = Color.Black,
            cardTint = Color.Black,
            cardStroke = Color.Black,
            divider = Color.Black,
            textSecondary = Color.Black,
        )
        val spec = SceneRenderSpec.fromPalette(palette)
        assertEquals(0xFF102030.toInt(), spec.topArgb)
        assertEquals(0xFF405060.toInt(), spec.midArgb)
        assertEquals(0xFF708090.toInt(), spec.bottomArgb)
    }
}
