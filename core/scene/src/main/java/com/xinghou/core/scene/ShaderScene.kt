package com.xinghou.core.scene

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind

private enum class ShaderKind(val label: String) {
    SKY("sky"),
    DECK("deck"),
    SUN("sun"),
}

private fun shaderKindFor(kind: SceneKind): ShaderKind = when (kind) {
    SceneKind.SUN_PHOTOSPHERE -> ShaderKind.SUN
    SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
    SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE,
    SceneKind.HOT_JUPITER -> ShaderKind.DECK
    else -> ShaderKind.SKY
}

private fun shaderSourceFor(shaderKind: ShaderKind): String = when (shaderKind) {
    ShaderKind.SKY -> SKY_AGSL
    ShaderKind.DECK -> DECK_AGSL
    ShaderKind.SUN -> SUN_AGSL
}

/**
 * 预热四份 AGSL 源码：在后台线程完成首次 SkSL 编译并通过实例池保留可用实例，
 * 首个组合实例直接复用预热结果；相邻页同时绘制时各自持有独立 RuntimeShader，避免可变 uniform 串色。
 */
private val warmedShaderPool = java.util.concurrent.ConcurrentHashMap<String, java.util.concurrent.ConcurrentLinkedQueue<RuntimeShader>>()

fun warmUpSceneShaders() {
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return
    listOf("sky" to SKY_AGSL, "deck" to DECK_AGSL, "sun" to SUN_AGSL, "veil" to VEIL_AGSL).forEach { (label, source) ->
        runCatching { RuntimeShader(source) }.getOrNull()?.let { shader ->
            warmedShaderPool.getOrPut(label) { java.util.concurrent.ConcurrentLinkedQueue() }.offer(shader)
        }
    }
}

private fun takeShader(label: String, source: String): RuntimeShader? {
    warmedShaderPool[label]?.poll()?.let { return it }
    return runCatching { RuntimeShader(source) }
        .onFailure { SceneDiagnostics.logShaderFailure(label, it) }
        .getOrNull()
}

/**
 * 写实风格 Hero 场景：API 33+ 且着色器可用时走 AGSL 程序化渲染；
 * API 26–32、AGSL 创建设备失败或 STATIC 档走 SceneFallback（参考底图 / 柔光程序化），
 * 不再出现折线山体或椭圆星球等低多边形回退。
 */
@Composable
fun HeroScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    quality: SceneQuality = SceneQuality.HIGH,
    paused: Boolean = false,
    phaseProvider: (() -> Float)? = null,
) {
    val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) {
        heroPalette(body)
    }
    val sdkInt = Build.VERSION.SDK_INT
    val shaderKind = remember(body.scene.kind) { shaderKindFor(body.scene.kind) }
    val shader = remember(shaderKind, sdkInt) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) null else takeShader(shaderKind.label, shaderSourceFor(shaderKind))
    }
    val path = resolveScenePath(quality, sdkInt, shader != null)
    remember(path, quality, paused, sdkInt, body.scene.kind, shaderKind) {
        SceneDiagnostics.logPath(path, quality, sdkInt, body.scene.kind, shaderKind.label)
    }
    val tier = quality.tier()
    val scenePhase = phase
    val scenePhaseProvider: (() -> Float)? = phaseProvider
    Box(modifier = modifier.fillMaxSize()) {
        if (path == ScenePath.AGSL && shader != null) {
            when (shaderKind) {
                ShaderKind.SUN -> SunShaderScene(
                    body, shader, scenePhase, Modifier.fillMaxSize(), quality, scenePhaseProvider,
                )
                ShaderKind.DECK -> CloudDeckShaderScene(
                    body, shader, scenePhase, Modifier.fillMaxSize(), quality, scenePhaseProvider,
                )
                ShaderKind.SKY -> SkyShaderScene(
                    body, palette, shader, scenePhase, Modifier.fillMaxSize(), quality, scenePhaseProvider,
                )
            }
        } else {
            SceneFallback(
                body = body,
                phase = scenePhase,
                modifier = Modifier.fillMaxSize(),
                layers = tier.layerCount,
                phaseProvider = scenePhaseProvider,
            )
        }
    }
}

/**
 * 按质量档的 resolutionScale 绘制 AGSL：HIGH 全分辨率；
 * MEDIUM/LOW 以较小布局尺寸渲染后由硬件图层放大，画风一致、片段数按平方下降。
 */
@Composable
private fun ScaledShaderCanvas(
    quality: SceneQuality,
    modifier: Modifier = Modifier,
    onDraw: DrawScope.(widthPx: Float, heightPx: Float) -> Unit,
) {
    val rawScale = quality.tier().resolutionScale
    // STATIC(resolutionScale=0) 不走 AGSL；这里再兜底一次，避免除零导致异常。
    val scale = if (rawScale <= 0f) 1f else rawScale
    if (scale >= 0.999f) {
        Canvas(modifier = modifier.fillMaxSize()) {
            onDraw(size.width, size.height)
        }
        return
    }
    Box(modifier = modifier.fillMaxSize().clipToBounds()) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val canvasWidth = maxWidth * scale
            val canvasHeight = maxHeight * scale
            Canvas(
                modifier = Modifier
                    .requiredSize(canvasWidth, canvasHeight)
                    .graphicsLayer {
                        scaleX = 1f / scale
                        scaleY = 1f / scale
                        transformOrigin = TransformOrigin(0f, 0f)
                        compositingStrategy = CompositingStrategy.Offscreen
                    },
            ) {
                onDraw(size.width, size.height)
            }
        }
    }
}

private data class VeilLook(val strength: Float, val color: Color)

/** 按天气状态给温度区域叠加对应遮挡：尘暴尘幕、雨雪雨雾、金星硫酸霾、太阳热辉、深海冷雾等。 */
private fun weatherVeilLook(body: CelestialBody, palette: HeroPalette): VeilLook? {
    val cond = body.condition
    if (palette.dustLevel > 0f) {
        return VeilLook(palette.dustLevel, Color(0xFFC58C52))
    }
    val kind = body.scene.kind
    return when {
        kind == SceneKind.EARTH_NIGHT_CLOUD && (cond.contains("雨") || cond.contains("雪") || cond.contains("雷")) ->
            VeilLook(0.38f, if (cond.contains("雪")) Color(0xFFD6E4F2) else Color(0xFFA9C8E6))
        kind == SceneKind.VENUS_CLOUD -> VeilLook(0.34f, Color(0xFFD49B55))
        kind == SceneKind.SUN_PHOTOSPHERE -> VeilLook(0.26f, Color(0xFFFFC46A))
        kind == SceneKind.DEEP_SEA -> VeilLook(0.30f, Color(0xFF7FB7DC))
        kind == SceneKind.JUPITER_BANDS || kind == SceneKind.SATURN_RINGS ||
            kind == SceneKind.URANUS_BANDS || kind == SceneKind.NEPTUNE_BANDS ||
            kind == SceneKind.EXO_HOT_JUPITER || kind == SceneKind.EXO_SUB_NEPTUNE ->
            VeilLook(0.22f, Color(0xFFE4D2AE))
        kind == SceneKind.PLUTO_ICE -> VeilLook(0.22f, Color(0xFFB9D8F0))
        kind == SceneKind.SUPERNOVA_REMNANT || kind == SceneKind.SUPERNOVA_PROGENITOR -> VeilLook(0.26f, Color(0xFFFFB066))
        kind == SceneKind.MAGNETAR -> VeilLook(0.24f, Color(0xFFB9E2FF))
        kind == SceneKind.BLACK_HOLE -> VeilLook(0.18f, Color(0xFFFFC98A))
        kind == SceneKind.TITAN -> VeilLook(0.30f, Color(0xFFE0A050))
        kind == SceneKind.IO -> VeilLook(0.22f, Color(0xFFFFC060))
        kind == SceneKind.ENCELADUS -> VeilLook(0.20f, Color(0xFFB9E4FF))
        kind == SceneKind.LAVA_PLANET -> VeilLook(0.26f, Color(0xFFFF8A3A))
        else -> null
    }
}

@Composable
fun WeatherVeil(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
    quality: SceneQuality = SceneQuality.HIGH,
    paused: Boolean = false,
    phaseProvider: (() -> Float)? = null,
) {
    val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) {
        heroPalette(body)
    }
    val look = weatherVeilLook(body, palette) ?: return
    val sdkInt = Build.VERSION.SDK_INT
    val shader = remember(sdkInt) {
        if (sdkInt < Build.VERSION_CODES.TIRAMISU) null else takeShader("veil", VEIL_AGSL)
    }
    val path = resolveScenePath(quality, sdkInt, shader != null)
    remember(path, quality, paused, sdkInt, body.scene.kind) {
        SceneDiagnostics.logPath(path, quality, sdkInt, body.scene.kind, "veil")
    }
    if (path != ScenePath.AGSL || shader == null) {
        SoftWeatherVeil(
            color = look.color,
            strength = look.strength,
            phase = phase,
            modifier = modifier,
            layers = quality.tier().layerCount.coerceAtLeast(1),
            phaseProvider = phaseProvider,
        )
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val veil = look.color
    val detail = quality.tier().cloudSteps.coerceAtLeast(1).toFloat()
    val veilMode = when {
        body.scene.kind == SceneKind.EARTH_NIGHT_CLOUD &&
            (body.condition.contains("雨") || body.condition.contains("雷")) -> 1f
        body.scene.kind == SceneKind.EARTH_NIGHT_CLOUD && body.condition.contains("雪") -> 2f
        else -> 0f
    }
    ScaledShaderCanvas(quality = quality, modifier = modifier) { widthPx, heightPx ->
        val effectivePhase = phaseProvider?.invoke() ?: phase
        shader.setFloatUniform("iResolution", widthPx, heightPx)
        shader.setFloatUniform("iPhase", effectivePhase)
        shader.setFloatUniform("uDetail", detail)
        shader.setFloatUniform("uDust", look.strength)
        val veilPhenomena = scenePhenomenaFor(body.scene.kind, body.condition, body.solarElevationDeg)
        shader.setFloatUniform("uPhenomena3", veilPhenomena.frost, veilPhenomena.raindrop, veilPhenomena.methaneLake, veilPhenomena.geyser)
        shader.setFloatUniform("uColor", veil.red, veil.green, veil.blue)
        shader.setFloatUniform("uVeilMode", veilMode)
        drawRect(brush = brush)
    }
}

@Composable
private fun SkyShaderScene(
    body: CelestialBody,
    palette: HeroPalette,
    shader: RuntimeShader,
    phase: Float,
    modifier: Modifier,
    quality: SceneQuality,
    phaseProvider: (() -> Float)? = null,
) {
    val brush = remember(shader) { ShaderBrush(shader) }
    val detail = quality.tier().cloudSteps.coerceAtLeast(1).toFloat()
    val moonPhase = remember(body.id, body.condition, body.solarElevationDeg, body.solarAzimuthDeg) {
        MoonPhasePolicy.phaseFor(SceneTime.nowMillis())
    }
    val earthshine = MoonPhasePolicy.earthshine(moonPhase)
    val spin = remember(body.scene.kind, body.solarElevationDeg, body.solarAzimuthDeg) {
        AstronomyLighting.rotationPhase(body.scene.kind, SceneTime.nowMillis())
    }
    val look = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg, palette, moonPhase) {
        sceneLookFor(body, palette, moonPhase, earthshine, spin)
    }
    ScaledShaderCanvas(quality = quality, modifier = modifier) { widthPx, heightPx ->
        val effectivePhase = phaseProvider?.invoke() ?: phase
        shader.setFloatUniform("iResolution", widthPx, heightPx)
        shader.setFloatUniform("iPhase", effectivePhase)
        shader.setFloatUniform("uDetail", detail)
        shader.setFloatUniform("uMode", look.mode)
        shader.setFloatUniform("uDust", look.dust)
        shader.setFloatUniform("uCloud", look.cloud)
        shader.setFloatUniform("uPrecip", look.precip)
        shader.setFloatUniform("uTop", look.top.red, look.top.green, look.top.blue)
        shader.setFloatUniform("uMid", look.mid.red, look.mid.green, look.mid.blue)
        shader.setFloatUniform("uBot", look.bottom.red, look.bottom.green, look.bottom.blue)
        shader.setFloatUniform("uCloudColor", look.cloudColor.red, look.cloudColor.green, look.cloudColor.blue)
        shader.setFloatUniform("uSunColor", look.sunColor.red, look.sunColor.green, look.sunColor.blue)
        shader.setFloatUniform("uSunPos", look.sunPos.x, look.sunPos.y)
        shader.setFloatUniform("uMoonPos", look.moonPos.x, look.moonPos.y)
        shader.setFloatUniform("uNight", look.night)
        shader.setFloatUniform("uDaylight", look.daylight)
        shader.setFloatUniform("uMoonPhase", look.moonPhase)
        shader.setFloatUniform("uEarthshine", look.earthshine)
        shader.setFloatUniform("uLightDir", look.lightX, look.lightY, look.lightZ)
        shader.setFloatUniform("uExposure", look.exposure)
        shader.setFloatUniform("uAmbient", look.ambient)
        shader.setFloatUniform(
            "uPhenomena",
            look.phenomena.blueSunset, look.phenomena.methaneRain, look.phenomena.ironRain, look.phenomena.rockRain,
        )
        shader.setFloatUniform(
            "uPhenomena2",
            look.phenomena.lightning, look.phenomena.sulfuric, look.phenomena.icePlain, look.phenomena.vortex,
        )
        shader.setFloatUniform("uHazeLayers", look.phenomena.hazeLayers.toFloat())
        shader.setFloatUniform(
            "uPhenomena3",
            look.phenomena.frost, look.phenomena.raindrop, look.phenomena.methaneLake, look.phenomena.geyser,
        )
        shader.setFloatUniform(
            "uPhenomena4",
            look.phenomena.plume, look.phenomena.ring, look.phenomena.dustGrading, look.phenomena.venusSuperRotation,
        )
        shader.setFloatUniform(
            "uPhenomena5",
            look.phenomena.mercurySodiumTail, look.phenomena.saturnRingGap, look.phenomena.plutoHeart, look.phenomena.solarActivity,
        )
        shader.setFloatUniform(
            "uPhenomena6",
            look.phenomena.blackHoleBeaming, look.phenomena.supernovaFilaments, look.phenomena.magnetarArcs, look.phenomena.galaxyArms,
        )
        shader.setFloatUniform("uDeepSeaSnow", look.phenomena.deepSeaSnow)
        drawRect(brush = brush)
    }
}

@Composable
private fun CloudDeckShaderScene(
    body: CelestialBody,
    shader: RuntimeShader,
    phase: Float,
    modifier: Modifier,
    quality: SceneQuality,
    phaseProvider: (() -> Float)? = null,
) {
    val brush = remember(shader) { ShaderBrush(shader) }
    val layers = remember(body.scene.kind, body.condition, quality) {
        sceneLayerConfig(body.scene.kind, body.condition, quality)
    }
    val detail = layers.cloudSteps.coerceAtLeast(1).toFloat()
    val deck = remember(body.scene.kind) { cloudDeckLook(body.scene.kind) ?: cloudDeckLook(SceneKind.JUPITER_BANDS)!! }
    val spin = remember(body.scene.kind, body.solarElevationDeg, body.solarAzimuthDeg) {
        AstronomyLighting.rotationPhase(body.scene.kind, SceneTime.nowMillis())
    }
    val lighting = remember(body.solarElevationDeg) {
        AstronomyLighting.sunLighting(body.scene.kind, body.solarElevationDeg, body.solarAzimuthDeg)
    }
    ScaledShaderCanvas(quality = quality, modifier = modifier) { widthPx, heightPx ->
        val effectivePhase = phaseProvider?.invoke() ?: phase
        shader.setFloatUniform("iResolution", widthPx, heightPx)
        shader.setFloatUniform("iPhase", effectivePhase)
        shader.setFloatUniform("uDetail", detail)
        shader.setFloatUniform("uStyle", deck.style)
        shader.setFloatUniform("uCloud", layers.cloudCover)
        shader.setFloatUniform("uStorm", layers.storm)
        shader.setFloatUniform("uSpin", spin)
        shader.setFloatUniform("uExposure", lighting.exposure)
        val deckPhenomena = scenePhenomenaFor(body.scene.kind, body.condition, body.solarElevationDeg)
        shader.setFloatUniform("uPhenomena", 0f, 0f, deckPhenomena.ironRain, 0f)
        shader.setFloatUniform("uPhenomena2", deckPhenomena.lightning, deckPhenomena.sulfuric, deckPhenomena.icePlain, deckPhenomena.vortex)
        shader.setFloatUniform(
            "uPhenomena4",
            deckPhenomena.plume, deckPhenomena.ring, deckPhenomena.dustGrading, deckPhenomena.venusSuperRotation,
        )
        shader.setFloatUniform(
            "uPhenomena5",
            deckPhenomena.mercurySodiumTail, deckPhenomena.saturnRingGap, deckPhenomena.plutoHeart, deckPhenomena.solarActivity,
        )
        shader.setFloatUniform("uSkyHigh", deck.skyHigh.red, deck.skyHigh.green, deck.skyHigh.blue)
        shader.setFloatUniform("uSkyLow", deck.skyLow.red, deck.skyLow.green, deck.skyLow.blue)
        shader.setFloatUniform("uCloudLight", deck.cloudLight.red, deck.cloudLight.green, deck.cloudLight.blue)
        shader.setFloatUniform("uCloudDark", deck.cloudDark.red, deck.cloudDark.green, deck.cloudDark.blue)
        shader.setFloatUniform("uGlow", deck.glow.red, deck.glow.green, deck.glow.blue)
        drawRect(brush = brush)
    }
}

@Composable
private fun SunShaderScene(
    body: CelestialBody,
    shader: RuntimeShader,
    phase: Float,
    modifier: Modifier,
    quality: SceneQuality,
    phaseProvider: (() -> Float)? = null,
) {
    val brush = remember(shader) { ShaderBrush(shader) }
    val detail = quality.tier().cloudSteps.coerceAtLeast(1).toFloat()
    ScaledShaderCanvas(quality = quality, modifier = modifier) { widthPx, heightPx ->
        val effectivePhase = phaseProvider?.invoke() ?: phase
        shader.setFloatUniform("iResolution", widthPx, heightPx)
        shader.setFloatUniform("iPhase", effectivePhase)
        shader.setFloatUniform("uDetail", detail)
        val sunPhenomena = scenePhenomenaFor(SceneKind.SUN_PHOTOSPHERE, body.condition, body.solarElevationDeg)
        shader.setFloatUniform("uPhenomena5", 0f, 0f, 0f, sunPhenomena.solarActivity)
        drawRect(brush = brush)
    }
}

private val NOISE_COMMON = """
float hash21(float2 p) {
    // 有界哈希：输入始终折回 [0,1)，避免高倍频坐标相乘后 float32 精度塌陷产生接缝与块状伪影。
    float3 p3 = fract(float3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}
float vnoise(float2 p) {
    float2 i = floor(p);
    float2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + float2(1.0, 0.0));
    float c = hash21(i + float2(0.0, 1.0));
    float d = hash21(i + float2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}
float2 warp(float2 p) {
    return float2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6);
}
float fbm(float2 p) {
    float total = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 5; i++) {
        if (float(i) >= uDetail) break;
        total += vnoise(p) * amp;
        norm += amp;
        p = warp(p);
        amp *= 0.5;
    }
    return total / max(norm, 0.0001) * 0.96875;
}
float starfield(float2 p, float t, float thresh) {
    float2 cell = floor(p);
    float2 f = fract(p) - 0.5;
    float h = hash21(cell);
    float on = step(thresh, h);
    float tw = 0.6 + 0.4 * sin(t * 6.2832 + h * 37.0);
    float d = smoothstep(0.36, 0.0, length(f));
    return on * tw * d;
}
float ridged(float2 p) {
    float total = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 4; i++) {
        if (float(i) >= uDetail) break;
        float r = 1.0 - abs(vnoise(p) * 2.0 - 1.0);
        total += r * r * amp;
        norm += amp;
        p = warp(p) * 1.04;
        amp *= 0.5;
    }
    return total / max(norm, 0.0001);
}
"""

private val SKY_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uDetail;
uniform float uMode;
uniform float uDust;
uniform float uCloud;
uniform float uPrecip;
uniform float3 uTop;
uniform float3 uMid;
uniform float3 uBot;
uniform float3 uCloudColor;
uniform float3 uSunColor;
uniform float2 uSunPos;
uniform float2 uMoonPos;
uniform float uNight;
uniform float uDaylight;
uniform float uMoonPhase;
uniform float uEarthshine;
uniform float3 uLightDir;
uniform float uExposure;
uniform float uAmbient;
uniform float4 uPhenomena;
uniform float4 uPhenomena2;
uniform float4 uPhenomena3;
uniform float4 uPhenomena4;
uniform float4 uPhenomena5;
uniform float4 uPhenomena6;
uniform float uDeepSeaSnow;
uniform float uHazeLayers;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float2 p = float2(uv.x * aspect, uv.y);
    float t = iPhase;
    float3 col = mix(uTop, uMid, smoothstep(0.0, 0.52, uv.y));
    col = mix(col, uBot, smoothstep(0.44, 0.94, uv.y));

    if (uMode < 0.5) {
        // 火星：尘暴分级 + fBm 尘幕 + 流沙 + 地平线
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float sd2 = length(sd);
        col += uSunColor * exp(-sd2 * 6.0) * (0.55 - 0.42 * uDust);
        col = mix(col, uSunColor, smoothstep(0.075, 0.015, sd2) * (1.0 - 0.88 * uDust));
        // 火星蓝调日落：太阳贴近地平线时细尘前向散射呈冷蓝
        col += float3(0.42, 0.60, 1.0) * exp(-sd2 * 4.5) * 0.38 * uPhenomena.x;
        col = mix(col, float3(0.70, 0.84, 1.0), smoothstep(0.075, 0.015, sd2) * 0.52 * uPhenomena.x);
        float flow = t * 2.4;
        float2 q = p * float2(1.7, 2.5);
        float w = fbm(q * 0.7 + float2(flow * 0.35, 0.0));
        float n1 = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.4);
        float n2 = fbm(q * 2.6 + float2(flow * 1.7, 1.7));
        float dustGrade = max(uDust, uPhenomena4.z * 0.45);
        float billow = smoothstep(0.34 - 0.16 * dustGrade, 0.78, n1 * 0.82 + n2 * 0.24);
        float band = smoothstep(0.24, 0.62, uv.y) * (1.0 - smoothstep(0.82, 1.0, uv.y));
        float shade = clamp(0.55 + 1.8 * (n1 - 0.5), 0.25, 1.0);
        col = mix(col, uCloudColor * shade, band * (0.10 + 0.50 * dustGrade) * billow);
        float streaks = pow(vnoise(float2(p.x * 3.4 - t * 8.0, p.y * 24.0 + t * 1.5)), 6.0);
        col += uCloudColor * streaks * 0.30 * uDust * smoothstep(0.34, 0.66, uv.y);
        col += float3(0.82, 0.88, 1.0) * starfield(p * 150.0, t, 0.992) * 0.55 * uNight * (1.0 - smoothstep(0.45, 0.78, uv.y));
        float2 groundUV = uv;
        float hline = 0.73 + (groundUV.y - uv.y) * 0.5 + 0.026 * sin(groundUV.x * 4.2 + 0.6) + 0.012 * sin(groundUV.x * 10.0 + 2.1);
        // 远山剪影 + 近景透视沙丘：用域扭曲 fBm 表现起伏，不再是一块平色地面
        float farRidge = hline - 0.028 - 0.052 * fbm(float2(groundUV.x * 4.4, 5.1));
        col = mix(col, uBot * mix(0.50, 0.66, uDaylight), smoothstep(farRidge, farRidge + 0.007, groundUV.y));
        float gDepth = max(groundUV.y - hline + 0.004, 0.0012);
        float gInv = min(1.0 / (gDepth * 3.0 + 0.02), 24.0);
        float2 gx = float2((groundUV.x - 0.5) * gInv * 0.85, gInv * 0.55);
        float gRelief = fbm(gx * 1.7);
        float gFine = fbm(gx * 4.4);
        float gRidge = ridged(gx * 2.2);
        float3 ground = uBot * (0.52 + 0.62 * gRelief + 0.24 * gFine + 0.22 * gRidge);
        ground += uCloudColor * 0.16 * smoothstep(0.52, 0.88, fbm(gx * 0.8 + float2(t * 0.10, 0.0))) * (0.28 + 0.72 * uDust);
        ground = mix(ground, uBot * 0.62, smoothstep(0.0, 0.05, gDepth) * 0.42);
        col = mix(col, ground, smoothstep(hline - 0.004, hline + 0.014, groundUV.y));
    } else if (uMode < 1.5) {
        // 地球夜间云层 + 月光 + 雨雪
        col += float3(0.80, 0.88, 1.0) * starfield(p * 150.0, t, 0.988) * 0.9 * (1.0 - smoothstep(0.4, 0.85, uv.y)) * uNight;
        float2 md = float2((uv.x - uMoonPos.x) * aspect, uv.y - uMoonPos.y);
        float md2 = length(md);
        col += uSunColor * exp(-md2 * 4.2) * mix(0.10, 0.55, uDaylight);
        col = mix(col, uSunColor, smoothstep(0.075, 0.022, md2) * mix(0.18, 0.52, uDaylight));
        col += float3(1.0, 0.72, 0.32) * uDaylight * exp(-md2 * 2.2) * 0.22;
        float flow = t * 1.8;
        float2 q = p * float2(1.6, 2.3);
        float c1 = fbm(q + float2(flow, 0.0));
        float c2 = fbm(q * 2.5 + float2(flow * 1.6, 0.8));
        float cov = smoothstep(0.54 - 0.16 * uCloud, 0.80, c1 * 0.76 + c2 * 0.32);
        float shade = clamp((c1 - fbm(q + float2(flow - 0.07, 0.06))) * 5.5 + 0.55, 0.18, 1.0);
        float3 cc = mix(uCloudColor * 0.42, uCloudColor * 1.22, shade);
        col = mix(col, cc, cov * (0.20 + 0.52 * uCloud));
        // 雷暴闪电：云内随机放电闪光（仅雷雨条件）
        if (uPhenomena2.x > 0.01) {
            float flash = pow(max(0.0, sin(uv.x * 14.0 + t * 6.2832 * 2.0)), 20.0)
                * smoothstep(0.38, 0.80, fbm(p * 6.0 + float2(t * 3.0, 0.0)));
            col += float3(0.86, 0.92, 1.0) * flash * 0.85 * uPhenomena2.x * smoothstep(0.16, 0.48, uv.y);
        }
        if (uPrecip > 0.5 && uPrecip < 1.5) {
            float2 rg = float2(p.x * 90.0, p.y * 26.0 - t * 290.0);
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 1.7), hash21(rc + 4.3)) - 0.5) * float2(0.6, 0.2);
            float rd = length((rf - ro) * float2(1.4, 0.35));
            float rain = step(0.972, hash21(rc)) * smoothstep(0.16, 0.02, rd);
            col += float3(0.68, 0.85, 0.96) * rain * 0.34 * smoothstep(0.12, 0.32, uv.y);
        } else if (uPrecip > 1.5) {
            float2 sg = p * 70.0;
            sg.y += t * 10.0;
            float2 sc = floor(sg);
            float2 sf = fract(sg) - 0.5;
            float2 so = (float2(hash21(sc + 2.1), hash21(sc + 6.3)) - 0.5) * 0.6;
            float sdist = length(sf - so);
            float flake = smoothstep(0.11, 0.02, sdist) * step(0.982, hash21(sc));
            float twinkle = 0.55 + 0.45 * sin(t * 3.1416 + hash21(sc + 9.1) * 6.28);
            col += float3(0.92, 0.95, 1.0) * flake * twinkle * 0.55 * smoothstep(0.14, 0.32, uv.y);
        }
        // 霜花/雨滴屏幕贴附（仅对应天气条件）
        if (uPhenomena3.x > 0.01) {
            float2 fg = p * 36.0;
            float2 fc = floor(fg);
            float2 ff = fract(fg) - 0.5;
            float fh = hash21(fc + 4.7);
            float edge = smoothstep(0.55, 1.0, uv.y) + smoothstep(0.35, 0.0, min(uv.x, 1.0 - uv.x));
            float crystal = smoothstep(0.30, 0.0, length(ff - (float2(hash21(fc + 1.1), hash21(fc + 8.3)) - 0.5) * 0.5)) * step(0.82, fh);
            col += float3(0.86, 0.94, 1.0) * crystal * edge * 0.30 * uPhenomena3.x;
        }
        if (uPhenomena3.y > 0.01) {
            float2 dg = p * 26.0;
            float2 dc = floor(dg);
            float2 df = fract(dg) - 0.5;
            float dh = hash21(dc + 3.3);
            float2 doff = (float2(hash21(dc + 1.9), hash21(dc + 6.1)) - 0.5) * 0.4;
            float drop = smoothstep(0.11, 0.03, length((df - doff) * float2(1.0, 1.25))) * step(0.72, dh);
            float trail = smoothstep(0.03, 0.0, abs((df.x - doff.x) * 2.4)) * smoothstep(0.36, 0.14, df.y - doff.y) * step(0.72, dh);
            col += float3(0.72, 0.86, 1.0) * (drop * 0.22 + trail * 0.12) * uPhenomena3.y;
        }
    } else if (uMode < 2.5) {
        // 金星：厚重琥珀色硫酸云盖下压暗的玄武岩平原
        float hline = 0.64 + 0.02 * sin(uv.x * 3.0 + 0.6);
        float skyT = smoothstep(0.0, hline, uv.y);
        col = mix(uTop * 0.55, uMid, pow(skyT, 1.4));
        float flow = t * 0.9 * (1.0 + 0.6 * uPhenomena4.w);
        float2 q = p * float2(1.3, 2.4);
        float w = fbm(q * 0.7 + float2(flow * 0.3, 0.0));
        float n = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.2);
        float bands = 0.5 + 0.5 * sin(uv.y * 22.0 + n * 4.0 + flow);
        float sulfuricVis = max(uPhenomena2.y, 0.25);
        col = mix(col, uCloudColor, bands * 0.24 * sulfuricVis * (1.0 - smoothstep(hline - 0.14, hline, uv.y)));
        col += uSunColor * exp(-abs(uv.y - hline) * 8.0) * 0.25;
        float groundN = fbm(p * float2(5.0, 8.0));
        col = mix(col, uBot * (0.70 + 0.42 * groundN), smoothstep(hline, hline + 0.085, uv.y));
        if (uPhenomena2.x > 0.01) {
            float vf = pow(max(0.0, sin(uv.x * 11.0 + t * 6.2832 * 2.0)), 16.0)
                * smoothstep(0.45, 0.82, fbm(p * 5.0 + float2(t * 2.5, 0.0)));
            col += float3(1.0, 0.92, 0.72) * vf * 0.7 * uPhenomena2.x * smoothstep(hline - 0.45, hline, uv.y);
        }
    } else if (uMode < 3.5) {
        // 月球：星野 + 银河淡带；月海/高地反照率分区、多尺度撞击坑（坑底/坑缘/溅射物）、无大气硬阴影、地照；月盘按真实月相显示晨昏线
        float starVis = mix(1.0, 0.10, uDaylight);
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.986) * 0.95 * (1.0 - smoothstep(0.45, 0.82, uv.y)) * starVis;
        float mw = (uv.y - 0.34 - 0.10 * sin(uv.x * 3.2 + 0.7)) * 4.0;
        float mwDust = fbm(p * float2(3.0, 6.0) + float2(t * 0.02, 0.0));
        col += float3(0.34, 0.42, 0.68) * exp(-mw * mw) * (0.22 + 0.34 * mwDust) * starVis * (1.0 - smoothstep(0.42, 0.78, uv.y));
        // 月盘：按朔望月真实月相计算晨昏线与地照
        float2 msd = float2((uv.x - 0.78) * aspect, uv.y - 0.20);
        float msdist = length(msd);
        float moonTheta = uMoonPhase * 6.2831853;
        float3 moonL = float3(sin(moonTheta), 0.0, cos(moonTheta));
        float2 mn = msd / max(msdist, 0.0001);
        float nz = sqrt(max(1.0 - (msdist * msdist) / (0.032 * 0.032), 0.0));
        float moonLit = clamp(dot(float3(mn * (msdist / 0.032), nz), moonL), 0.0, 1.0);
        float moonDisc = smoothstep(0.034, 0.030, msdist);
        col += float3(1.0, 0.96, 0.86) * exp(-msdist * 14.0) * 0.22 * (0.25 + 0.75 * moonLit);
        col = mix(col, mix(float3(0.035, 0.045, 0.075), float3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, moonLit)), moonDisc);
        // 月面：月海（暗玄武岩）与高地（亮斜长岩）反照率分区
        float2 groundUV = uv;
        float hline = 0.72 + 0.022 * sin(groundUV.x * 4.6 + 1.1) + 0.010 * sin(groundUV.x * 11.0 + 0.4);
        float depth = max(groundUV.y - hline + 0.004, 0.0010);
        float inv = min(1.0 / (depth * 3.2 + 0.02), 30.0);
        float2 gx = float2((groundUV.x - 0.5) * inv * 0.85, inv * 0.58);
        float2 q = gx * 1.15;
        float mariaField = fbm(q * 0.55 + float2(2.1, 0.7));
        float maria = 1.0 - smoothstep(0.42, 0.58, mariaField);
        float relief = fbm(q * 2.2 + float2(0.0, maria * 0.6));
        float fine = fbm(q * 7.5);
        float sunSide = sign(uSunPos.x - 0.5);
        float3 highland = mix(float3(0.58, 0.57, 0.55), float3(0.80, 0.79, 0.76), 0.35 + 0.65 * relief);
        float3 mare = mix(float3(0.24, 0.24, 0.26), float3(0.36, 0.36, 0.38), relief);
        float3 albedo = mix(highland, mare, maria * 0.82);
        albedo *= 0.88 + 0.24 * fine;
        // 多尺度撞击坑：坑底暗、坑缘亮、溅射物与硬阴影
        float3 craterCol = float3(0.0);
        for (int k = 0; k < 2; k++) {
            float fk = float(k);
            float scale = k == 0 ? 1.6 : 4.2;
            float2 cg = q * scale;
            float2 cell = floor(cg);
            float2 cf = fract(cg) - 0.5;
            float2 coff = (float2(hash21(cell + 1.3 + fk), hash21(cell + 5.7 + fk * 2.0)) - 0.5) * 0.26;
            float cr = (k == 0 ? 0.18 : 0.12) + 0.12 * hash21(cell + 8.1 + fk);
            float2 rel = (cf - coff) * float2(1.0, 0.86 + 0.24 * hash21(cell + 2.2 + fk));
            float cd = length(rel);
            float craterFloor = 1.0 - smoothstep(cr * 0.45, cr * 0.95, cd);
            float craterRim = smoothstep(cr * 0.95, cr * 1.12, cd) * (1.0 - smoothstep(cr * 1.12, cr * 1.45, cd));
            float ejecta = smoothstep(cr * 1.2, cr * 1.4, cd) * (1.0 - smoothstep(cr * 1.5, cr * 2.4, cd));
            float shadowSide = clamp(0.5 + 0.5 * dot(normalize(rel + float2(0.0001, 0.0)), float2(-sunSide, 0.35)), 0.0, 1.0);
            craterCol += albedo * (craterFloor * 0.35 + craterRim * (0.55 + 0.45 * shadowSide) + ejecta * 0.16 * (1.0 - 0.5 * maria));
        }
        // 硬阴影：坡面朝向太阳侧受光，背光侧直接压暗（无大气散射）
        float slopeLit = clamp(0.5 + 0.5 * sunSide * (relief - 0.5) * 2.4 + 0.28 * (fine - 0.5), 0.0, 1.0);
        float hardLit = smoothstep(0.16, 0.34, slopeLit);
        float3 ground = albedo * mix(0.16, 1.05, hardLit) + craterCol * 0.75;
        // 地照：暗面与坑底受地球反照冷色补光，随月相朔望变化
        ground += float3(0.10, 0.15, 0.26) * (uEarthshine * (1.0 - hardLit) * 0.55);
        ground += uSunColor * smoothstep(0.30, 0.86, relief) * uDaylight * 0.10;
        ground = mix(ground, uMid * 0.72, smoothstep(0.0, 0.06, depth) * 0.35);
        col = mix(col, ground, smoothstep(hline - 0.004, hline + 0.012, groundUV.y));
        col += float3(0.55, 0.62, 0.78) * exp(-abs(uv.y - hline) * 90.0) * 0.18;
        col += float3(0.08, 0.12, 0.20) * uEarthshine * smoothstep(hline, 1.0, uv.y) * 0.40;
    } else if (uMode < 4.5) {
        // 冥王星：稀疏星野 + 微光 + 冰面
        col += float3(0.85, 0.92, 1.0) * starfield(p * 160.0, t, 0.992) * 0.9 * (1.0 - smoothstep(0.4, 0.8, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        col += uSunColor * exp(-d * 14.0) * 0.5;
        float hline = 0.74 + 0.02 * sin(uv.x * 4.5 + 0.5);
        // 氮冰平原：亮冰原与暗冰脊分区 + 薄霾层
        float iceN = fbm(p * float2(4.0, 7.0) + float2(0.0, t * 0.03));
        float iceRidge = ridged(p * float2(6.0, 9.0) + float2(2.0, 1.0));
        float3 iceCol = mix(uBot, float3(0.82, 0.88, 0.96), smoothstep(0.32, 0.78, iceN));
        iceCol = mix(iceCol, float3(0.58, 0.64, 0.74), smoothstep(0.60, 0.90, iceRidge) * 0.55);
        // 心形氮冰原（汤博区）与薄霾分层
        float2 hp = float2((uv.x - 0.62) * aspect, (uv.y - 0.80) * 1.6);
        float heart = smoothstep(0.15, 0.04, length(hp - float2(0.0, 0.05)))
            + smoothstep(0.11, 0.03, length(hp - float2(-0.095, 0.0)))
            + smoothstep(0.11, 0.03, length(hp - float2(0.095, 0.0)));
        iceCol = mix(iceCol, float3(0.94, 0.96, 1.0), clamp(heart, 0.0, 1.0) * 0.55 * uPhenomena5.z);
        iceCol += uCloudColor * 0.10 * smoothstep(hline - 0.14, hline, uv.y) * uHazeLayers;
        col = mix(col, iceCol, smoothstep(hline, hline + 0.07, uv.y));
        col += uCloudColor * fbm(p * float2(2.0, 5.0) + float2(t * 0.05, 0.0)) * 0.10 * smoothstep(hline - 0.20, hline, uv.y) * uHazeLayers;
    } else if (uMode < 5.5) {
        // 超深渊：几乎无光，仅有极弱海雪与远处生物发光（圆形柔边，无方格）
        float3 abyss = mix(uTop * 0.42, uBot * 0.30, smoothstep(0.0, 0.95, uv.y));
        col = abyss;
        float2 g = float2(p.x * 26.0, p.y * 20.0 - t * 2.2);
        float2 cell = floor(g);
        float2 f = fract(g) - 0.5;
        float2 off = (float2(hash21(cell + 3.1), hash21(cell + 7.7)) - 0.5) * 0.62;
        float dist = length(f - off);
        float seed = hash21(cell + 11.3);
        float size = 0.018 + 0.030 * hash21(cell + 5.9);
        float snow = smoothstep(size, 0.0, dist);
        float drift = 0.45 + 0.55 * sin(t * 3.1416 + seed * 6.2832);
        col += uCloudColor * snow * step(0.70, seed) * (0.07 + 0.13 * drift) * (0.35 + 0.65 * uDeepSeaSnow);
        float sparkle = smoothstep(0.075, 0.0, dist) * step(0.992, seed);
        col += float3(0.30, 0.72, 0.80) * sparkle * (0.30 + 0.30 * sin(t * 2.0 + seed * 18.0));
        float haze = fbm(float2(p.x * 1.6 + t * 0.04, p.y * 2.4));
        col += uCloudColor * haze * 0.025;
        col *= mix(0.70, 1.0, smoothstep(0.0, 0.45, uv.y));
        col *= mix(0.65, 1.0, smoothstep(1.0, 0.52, uv.y));
    } else if (uMode < 6.5) {
        // 水星：强日 + 星野 + 暗地平线
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.993) * 0.8 * (1.0 - smoothstep(0.45, 0.82, uv.y)) * mix(1.0, 0.15, uDaylight);
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        float pulse = 0.92 + 0.08 * sin(t * 6.2832);
        col += uSunColor * exp(-d * 5.0) * 0.65 * pulse;
        col = mix(col, uSunColor, smoothstep(0.16 * pulse, 0.09 * pulse, d));
        float hline = 0.75 + 0.02 * sin(uv.x * 4.8 + 2.1);
        // 水星无大气陨坑地表：撞击坑（坑底/坑缘）+ 硬阴影 + 强日照高光，无月海与地照
        float depth = max(uv.y - hline + 0.004, 0.0012);
        float inv = min(1.0 / (depth * 3.2 + 0.02), 26.0);
        float2 mq = float2((uv.x - 0.5) * inv * 0.85, inv * 0.55) * 1.25;
        float mRelief = fbm(mq * 2.0 + float2(1.3, 0.7));
        float mFine = fbm(mq * 7.0);
        float3 mAlb = mix(float3(0.34, 0.32, 0.30), float3(0.68, 0.65, 0.60), 0.30 + 0.70 * mRelief) * (0.86 + 0.28 * mFine);
        float3 mCrater = float3(0.0);
        for (int k = 0; k < 2; k++) {
            float fk = float(k);
            float scale = k == 0 ? 1.5 : 4.0;
            float2 cell = floor(mq * scale);
            float2 cf = fract(mq * scale) - 0.5;
            float2 coff = (float2(hash21(cell + 1.3 + fk), hash21(cell + 5.7 + fk)) - 0.5) * 0.24;
            float cr = (k == 0 ? 0.18 : 0.12) + 0.10 * hash21(cell + 8.1 + fk);
            float2 rel = cf - coff;
            float cd = length(rel);
            float floorC = 1.0 - smoothstep(cr * 0.45, cr * 0.95, cd);
            float rimC = smoothstep(cr * 0.95, cr * 1.12, cd) * (1.0 - smoothstep(cr * 1.12, cr * 1.45, cd));
            float shadowC = clamp(0.5 + 0.5 * dot(normalize(rel + float2(0.0001, 0.0)), float2(-sign(uSunPos.x - 0.5), 0.30)), 0.0, 1.0);
            mCrater += mAlb * (floorC * 0.30 + rimC * (0.55 + 0.45 * shadowC));
        }
        float mSlope = clamp(0.5 + 0.5 * sign(uSunPos.x - 0.5) * (mRelief - 0.5) * 2.2, 0.0, 1.0);
        float mHard = smoothstep(0.20, 0.40, mSlope);
        float3 mGround = mAlb * mix(0.14, 1.10, mHard) + mCrater * 0.75;
        mGround += uSunColor * smoothstep(0.45, 0.90, mRelief) * uDaylight * 0.16;
        mGround = mix(mGround, uBot * 0.72, smoothstep(0.0, 0.05, depth) * 0.38);
        col = mix(col, mGround, smoothstep(hline, hline + 0.075, uv.y));
        // 钠尾：背向太阳的稀薄钠原子尾迹（晨昏更明显）
        float tailX = uv.x - uSunPos.x;
        float tailY = uv.y - uSunPos.y;
        float tail = exp(-abs(tailY) * 14.0) * smoothstep(-0.12, 0.65, tailX) * exp(-max(tailX, 0.0) * 2.6);
        col += float3(0.98, 0.82, 0.52) * tail * 0.28 * uPhenomena5.x;
    } else if (uMode < 7.5) {
        // 系外岩石行星：红矮星微光 + 晨昏带薄云
        col += float3(0.85, 0.9, 1.0) * starfield(p * 150.0, t, 0.990) * 0.9 * (1.0 - smoothstep(0.45, 0.82, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        col += uSunColor * exp(-d * 3.8) * 0.36;
        col = mix(col, uSunColor, smoothstep(0.05, 0.016, d) * 0.82);
        float2 q = p * float2(1.4, 2.4);
        float n = fbm(q + float2(t * 0.8, 0.0));
        col = mix(col, uCloudColor, smoothstep(0.54, 0.80, n) * 0.22 * (1.0 - smoothstep(0.58, 0.86, uv.y)));
        float hline = 0.72 + 0.026 * sin(uv.x * 4.6 + 0.8);
        col = mix(col, uBot * 0.85, smoothstep(hline, hline + 0.08, uv.y));
    } else if (uMode < 8.5) {
        // 高海拔第一视角：稀薄深蓝天空 + 日晕/幻日 + 云海 + 旗云/卷云 + 星空/月相/晨昏霞光（无山体地形）
        float night = uNight;
        float horizon = 0.60 + 0.012 * sin(uv.x * 2.6 + 0.4);
        float3 skyHigh = mix(float3(0.10, 0.26, 0.54), float3(0.015, 0.030, 0.082), night);
        float3 skyLow = mix(float3(0.56, 0.74, 0.92), float3(0.09, 0.15, 0.27), night);
        col = mix(skyHigh, skyLow, smoothstep(0.0, horizon, uv.y));
        // 晨昏霞光带
        col += float3(0.95, 0.45, 0.22) * exp(-abs(uv.y - horizon) * 12.0) * 0.35 * uDaylight * (1.0 - uDaylight);
        if (night > 0.5) {
            col += float3(0.85, 0.90, 1.0) * starfield(p * 140.0, t, 0.984) * 0.95 * (1.0 - smoothstep(0.34, 0.70, uv.y));
            float bd = (uv.y - 0.30 - 0.10 * sin(uv.x * 3.0 + 0.8)) * 4.6;
            float band = exp(-bd * bd);
            float dustBand = fbm(p * float2(3.0, 6.0) + float2(t * 0.02, 0.0));
            col += float3(0.34, 0.40, 0.62) * band * dustBand * 0.36;
            // 月球：真实月相 + 地球反照微光
            float2 md = float2((uv.x - 0.82) * aspect, uv.y - 0.46);
            float mdist = length(md);
            float3 mL = float3(sin(uMoonPhase * 6.2831853), 0.0, cos(uMoonPhase * 6.2831853));
            float2 mn = md / max(mdist, 0.0001);
            float mz = sqrt(max(1.0 - (mdist * mdist) / (0.032 * 0.032), 0.0));
            float mLit = clamp(dot(float3(mn * (mdist / 0.032), mz), mL), 0.0, 1.0);
            float mDisc = smoothstep(0.034, 0.030, mdist);
            col += float3(1.0, 0.96, 0.86) * exp(-mdist * 14.0) * 0.22 * (0.25 + 0.75 * mLit);
            col = mix(col, mix(float3(0.035, 0.045, 0.075), float3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, mLit)), mDisc);
            col += float3(0.10, 0.15, 0.26) * uEarthshine * exp(-mdist * 6.0) * 0.35;
        } else {
            float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
            float sdLen = length(sd);
            col += uSunColor * exp(-sdLen * 3.6) * 0.42;
            col = mix(col, uSunColor, smoothstep(0.055, 0.018, sdLen) * 0.80);
            // 22° 冰晶日晕与左右幻日（高海拔卷云冰晶折射）
            float halo = smoothstep(0.012, 0.0, abs(sdLen - 0.30)) * 0.32;
            float parhelia = smoothstep(0.022, 0.0, length(float2(abs(sd.x) - 0.32, sd.y * 1.4))) * 0.42;
            col += uSunColor * (halo * 0.5 + parhelia * 0.7) * (0.35 + 0.65 * uCloud);
        }
        // 高层卷云 / 荚状云丝
        float wisp = fbm(float2(uv.x * 2.4 + t * 0.04, uv.y * 9.0 + 2.0));
        float wispMask = smoothstep(0.56, 0.90, wisp) * smoothstep(horizon - 0.34, horizon - 0.08, uv.y)
            * (1.0 - smoothstep(horizon - 0.02, horizon + 0.06, uv.y));
        col += mix(float3(0.86, 0.91, 0.98), float3(0.20, 0.24, 0.34), night) * wispMask * 0.14 * (0.5 + 0.5 * uCloud);
        // 旗云：自右侧主峰方向拖出的长条对流云（高海拔强风标志性天气）
        float flagY = horizon - 0.16 + 0.035 * sin(uv.x * 5.0 + t * 0.8);
        float flagBand = exp(-abs(uv.y - flagY) * 26.0) * smoothstep(0.35, 0.95, uv.x) * (1.0 - smoothstep(0.92, 1.02, uv.x));
        float flagN = fbm(float2(uv.x * 6.0 - t * 0.35, uv.y * 12.0 + 1.7));
        col += mix(float3(0.88, 0.92, 0.98), float3(0.22, 0.26, 0.36), night) * flagBand * smoothstep(0.30, 0.72, flagN) * 0.34 * uCloud;
        // 荚状云：山地波形成的叠层透镜云带
        float lentY = horizon - 0.26 + 0.025 * sin(uv.x * 4.0 + t * 0.25);
        float lentBand = exp(-abs(uv.y - lentY) * 34.0) * smoothstep(0.08, 0.35, uv.x) * (1.0 - smoothstep(0.62, 0.92, uv.x));
        float lentN = fbm(float2(uv.x * 4.2 - t * 0.12, uv.y * 18.0));
        col += mix(float3(0.84, 0.90, 0.98), float3(0.22, 0.26, 0.36), night) * lentBand * smoothstep(0.34, 0.76, lentN) * 0.26 * uCloud;
        // 吹雪：强风斜向雪粒（仅降雪天气）
        if (uPrecip > 1.5) {
            float2 bg = float2(uv.x * 42.0 - t * 18.0, uv.y * 26.0 + t * 3.0);
            float2 bc = floor(bg);
            float2 bf = fract(bg) - 0.5;
            float bo = hash21(bc + 7.1);
            float bokeh = smoothstep(0.16, 0.02, length((bf - float2(bo * 0.4, hash21(bc + 2.3) * 0.3)) * float2(1.6, 0.5)));
            col += float3(0.92, 0.96, 1.0) * bokeh * step(0.74, hash21(bc + 5.7)) * 0.34 * smoothstep(horizon - 0.02, horizon + 0.30, uv.y);
        }
        // 云海：地平线以下俯视云顶，自阴影与云隙深度
        float below = uv.y - horizon;
        if (below > 0.0) {
            float z = 1.0 / (below + 0.05);
            float2 cq = float2((uv.x - 0.5) * z * 0.62 + t * 0.14, z * 0.34);
            float cn1 = fbm(cq * 0.9);
            float cn2 = fbm(cq * 0.55 + float2(t * 0.08, 2.7));
            float bands = 0.5 + 0.5 * sin(z * 0.85 + cn1 * 6.0 + cn2 * 2.4 + t * 0.42);
            float mixv = clamp(bands * 0.5 + cn1 * 0.46, 0.0, 1.0);
            float3 seaDark = mix(float3(0.46, 0.58, 0.76), float3(0.05, 0.08, 0.14), night);
            float3 seaLight = mix(float3(0.92, 0.96, 1.0), float3(0.22, 0.28, 0.42), night);
            float3 sea = mix(seaDark, seaLight, mixv);
            float lit = clamp(0.46 + (cn1 - fbm((cq + float2(0.14, 0.10)) * 0.9)) * 3.4 + dot(normalize(uLightDir), normalize(float3(-0.35, -0.55, 0.75))) * 0.18, 0.12, 1.15);
            sea *= mix(0.66, 1.12, lit);
            col = mix(col, sea, smoothstep(horizon - 0.02, horizon + 0.04, uv.y) * (0.35 + 0.65 * uCloud));
            // 冰雾贴附地平线
            col = mix(col, seaLight, exp(-abs(below) * 26.0) * 0.22 * (0.4 + 0.6 * uCloud));
        }
    } else if (uMode < 9.5) {
        // 黑洞：事件视界阴影、光子环、吸积盘透镜与轨道热斑
        col = mix(uTop, uBot, smoothstep(0.0, 1.0, uv.y));
        float2 c = float2(0.56, 0.42);
        float2 d = float2((uv.x - c.x) * aspect, uv.y - c.y);
        float dist = length(d);
        float ang = atan(d.y, d.x);
        float disk = smoothstep(0.34, 0.05, abs(d.y - 0.06 * sin(ang * 2.0)) / (0.18 + 0.06 * uv.x));
        float diskMask = smoothstep(0.07, 0.16, dist) * (1.0 - smoothstep(0.30, 0.42, dist));
        float beam = 1.0 + 0.45 * uPhenomena6.x * smoothstep(-0.4, 1.0, sin(ang));
        col = mix(col, mix(float3(1.0, 0.42, 0.12), float3(1.0, 0.86, 0.55), smoothstep(0.0, 0.4, dist)), clamp(disk * diskMask * (0.70 + 0.25 * sin(ang * 6.0 + t * 6.2832)) * beam, 0.0, 1.0));
        col += float3(1.0, 0.68, 0.32) * exp(-abs(dist - 0.105) * 42.0) * 0.95;
        col += float3(1.0, 0.45, 0.15) * exp(-dist * 7.0) * 0.42;
        col = mix(col, float3(0.008, 0.004, 0.006), smoothstep(0.115, 0.085, dist));
        float2 hp = float2(c.x + 0.20 * cos(t * 6.2832), c.y + 0.035 * sin(t * 6.2832));
        col += float3(1.0, 0.92, 0.72) * exp(-length(float2((uv.x - hp.x) * aspect, uv.y - hp.y)) * 52.0) * 1.2;
    } else if (uMode < 10.5) {
        // 超新星遗迹/前身星：膨胀壳层与丝状辐射
        float2 c = float2(0.5, 0.44);
        float2 d = float2((uv.x - c.x) * aspect, uv.y - c.y);
        float dist = length(d);
        float n = fbm(float2(atan(d.y, d.x) * 2.4, dist * 7.0 + t * 1.6));
        float shell = exp(-abs(dist - (0.20 + 0.02 * sin(t * 6.2832))) * 15.0) * (0.5 + 0.5 * n);
        float inner = exp(-dist * 9.0) * (0.35 + 0.35 * fbm(float2(uv.x * 5.0 + t, uv.y * 5.0)));
        col += mix(float3(1.0, 0.38, 0.12), float3(0.55, 0.78, 1.0), n) * shell * 1.05 * (0.45 + 0.55 * uPhenomena6.y);
        col += float3(1.0, 0.82, 0.55) * inner * 0.9 * (0.45 + 0.55 * uPhenomena6.y);
        col += float3(1.0, 0.55, 0.22) * exp(-abs(dist - 0.31) * 28.0) * 0.35 * (0.6 + 0.4 * n);
    } else if (uMode < 11.5) {
        // 磁星：强磁场弧与表面亮点
        col = mix(uTop, uMid, smoothstep(0.0, 0.8, uv.y));
        float2 c = float2(0.5, 0.44);
        float2 d = float2((uv.x - c.x) * aspect, uv.y - c.y);
        float dist = length(d);
        float ang = atan(d.y, d.x);
        for (int i = 0; i < 4; i++) {
            float rr = 0.12 + float(i) * 0.075;
            float arc = exp(-abs(dist - rr) * 34.0) * (0.55 + 0.45 * sin(ang * 3.0 + float(i) * 1.7 + t * 6.2832));
            col += float3(0.62, 0.86, 1.0) * arc * (0.65 - float(i) * 0.10) * (0.45 + 0.55 * uPhenomena6.z);
        }
        col += float3(0.85, 0.95, 1.0) * exp(-dist * 22.0) * 1.3;
        col += float3(0.6, 0.8, 1.0) * exp(-abs(dist - 0.085) * 60.0) * 0.9;
    } else if (uMode < 12.5) {
        // 土卫六：橙色浓霾、低角度微光与甲烷湖海地平线
        float2 titanPv = uv;
        float hline = 0.64 + (titanPv.y - uv.y) * 0.5 + 0.012 * sin(titanPv.x * 3.0 + t * 6.2832);
        col = mix(uTop * 0.7, uMid, smoothstep(0.0, hline, uv.y));
        col += uSunColor * exp(-abs(uv.y - hline) * 9.0) * 0.45;
        col += uSunColor * exp(-length(float2((uv.x - 0.72) * aspect, uv.y - 0.24)) * 6.0) * 0.35;
        // 分层浓霾：随高度抬升的橙色霾带（hazeLayers 控制层数）
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            if (fi >= uHazeLayers) break;
            float bandY = hline * (0.36 + fi * 0.22);
            float hzBand = exp(-abs(uv.y - bandY) * (9.0 + fi * 3.0))
                * (0.55 + 0.45 * fbm(float2(uv.x * (2.4 + fi) + t * (0.3 + fi * 0.2), uv.y * 9.0 + fi * 2.0)));
            col += uCloudColor * hzBand * (0.14 - fi * 0.03);
        }
        float hz = fbm(float2(uv.x * 2.4 + t * 0.6, uv.y * 9.0));
        col += uCloudColor * hz * 0.18 * smoothstep(0.0, hline, uv.y);
        float lake = smoothstep(0.03, 0.0, abs(uv.y - (hline + 0.035 + 0.02 * sin(uv.x * 7.0))));
        col = mix(col, float3(0.035, 0.03, 0.025), smoothstep(hline, hline + 0.04, uv.y));
        col += float3(0.55, 0.38, 0.18) * lake * 0.35 * (0.35 + 0.65 * uPhenomena3.z);
        // 甲烷雨：液态甲烷雨丝（仅甲烷雨条件）
        if (uPhenomena.y > 0.01) {
            float2 rg = float2(p.x * 76.0, p.y * 22.0 - t * 240.0);
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 1.7), hash21(rc + 4.3)) - 0.5) * float2(0.6, 0.2);
            float rd = length((rf - ro) * float2(1.4, 0.32));
            float rain = step(0.966, hash21(rc)) * smoothstep(0.16, 0.02, rd);
            col += float3(0.86, 0.72, 0.42) * rain * 0.34 * uPhenomena.y * smoothstep(0.10, 0.30, uv.y);
        }
    } else if (uMode < 13.5) {
        // 木卫一：硫磺平原与火山羽流
        float2 ioPv = uv;
        float hline = 0.68 + (ioPv.y - uv.y) * 0.5 + 0.02 * sin(ioPv.x * 4.0);
        col = mix(uTop, uMid, smoothstep(0.0, hline, uv.y));
        col += uSunColor * exp(-abs(uv.y - hline) * 10.0) * 0.25;
        float ground = fbm(float2(uv.x * 6.0, uv.y * 9.0));
        float3 g = mix(float3(0.38, 0.26, 0.07), float3(0.85, 0.58, 0.12), ground);
        col = mix(col, g, smoothstep(hline, hline + 0.05, uv.y));
        float2 pp = float2(uv.x - 0.34, uv.y - hline);
        float plume = exp(-abs(pp.x) * 26.0) * smoothstep(0.34, 0.0, pp.y) * (0.5 + 0.5 * fbm(float2(uv.x * 12.0 + t * 2.0, uv.y * 6.0)));
        col += float3(1.0, 0.62, 0.18) * plume * 0.9 * uPhenomena4.x;
        float2 pp2 = float2(uv.x - 0.68, uv.y - hline);
        float plume2 = exp(-abs(pp2.x) * 24.0) * smoothstep(0.28, 0.0, pp2.y) * (0.5 + 0.5 * fbm(float2(uv.x * 14.0 - t * 1.6, uv.y * 7.0 + 3.1)));
        col += float3(1.0, 0.58, 0.16) * plume2 * 0.55 * uPhenomena4.x;
    } else if (uMode < 14.5) {
        // 土卫二：冰壳与南极喷泉
        float2 enceladusPv = uv;
        float hline = 0.70 + (enceladusPv.y - uv.y) * 0.5 + 0.015 * sin(enceladusPv.x * 3.0);
        col = mix(uTop, uMid, smoothstep(0.0, hline, uv.y));
        float3 ice = mix(float3(0.55, 0.68, 0.78), float3(0.90, 0.95, 1.0), fbm(float2(uv.x * 7.0, uv.y * 8.0)));
        ice *= 0.55 + 0.45 * uPhenomena2.z;
        col = mix(col, ice, smoothstep(hline, hline + 0.03, uv.y));
        if (uPhenomena3.w > 0.01) {
            for (int i = 0; i < 4; i++) {
                float x = 0.24 + float(i) * 0.17;
                float plume = exp(-abs(uv.x - x - 0.02 * sin(uv.y * 40.0 + t * 6.2832)) * 80.0) * smoothstep(hline, hline - 0.38, uv.y) * smoothstep(0.0, 0.06, hline - uv.y);
                col += float3(0.78, 0.90, 1.0) * plume * 0.48 * uPhenomena3.w;
            }
        }
        // 虎纹裂隙（南极平行蓝冰裂隙）
        float stripes = smoothstep(0.62, 0.86, fbm(float2(uv.x * 14.0 + t * 0.4, uv.y * 22.0 - t * 0.5)))
            * smoothstep(hline, hline + 0.30, uv.y);
        col += float3(0.85, 0.93, 1.0) * stripes * 0.28 * uPhenomena2.z;
    } else if (uMode < 15.5) {
        // 熔岩行星：岩浆海与暗壳
        float2 lavaPv = uv;
        float hline = 0.60 + (lavaPv.y - uv.y) * 0.5 + 0.025 * sin(lavaPv.x * 3.5 + t * 6.2832);
        col = mix(uTop, uMid, smoothstep(0.0, hline, uv.y));
        col += float3(1.0, 0.42, 0.10) * exp(-abs(uv.y - hline) * 7.0) * 0.55;
        float m = fbm(float2((uv.x - 0.5) * 3.0 / (uv.y - hline + 0.06), (uv.y - hline) * 8.0) + t * 0.6);
        float3 lava = mix(float3(0.30, 0.05, 0.02), float3(1.0, 0.55, 0.14), smoothstep(0.35, 0.72, m));
        col = mix(col, lava, smoothstep(hline, hline + 0.03, uv.y));
        float crack = smoothstep(0.62, 0.78, fbm(float2(uv.x * 8.0, uv.y * 16.0 + t * 0.5)));
        col += float3(1.0, 0.78, 0.35) * crack * 0.22 * smoothstep(hline, hline + 0.04, uv.y);
        // 岩雨：炽热碎屑斜向坠落（仅熔岩/岩雨条件）
        if (uPhenomena.w > 0.01) {
            float2 rg = float2(p.x * 58.0, p.y * 18.0 - t * 210.0);
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 2.7), hash21(rc + 6.3)) - 0.5) * float2(0.5, 0.2);
            float rd = length((rf - ro) * float2(1.5, 0.30));
            float rock = step(0.968, hash21(rc)) * smoothstep(0.15, 0.02, rd);
            col += float3(1.0, 0.56, 0.18) * rock * 0.62 * uPhenomena.w * smoothstep(0.10, 0.30, uv.y);
        }
    } else if (uMode < 16.5) {
        // 银河系盘内第一人称：发光星系带横贯天幕，尘埃暗纹与双星野层
        float2 band = float2(uv.x - 0.5, uv.y - (0.42 + 0.20 * (uv.x - 0.5)));
        float bd = band.y * 3.6;
        float dust = fbm(float2(band.x * 4.0 + t * 0.04, band.y * 8.0));
        float lane = exp(-(bd * bd)) * (0.50 + 0.50 * dust);
        float3 bandCol = mix(float3(0.70, 0.78, 0.98), float3(1.0, 0.90, 0.70), 0.35 + 0.45 * dust);
        col += bandCol * lane * 0.42 * (0.45 + 0.55 * uPhenomena6.w);
        float laneOffset = abs(bd) - 0.30;
        float darkLane = exp(-laneOffset * laneOffset * 30.0) * (0.5 + 0.5 * dust);
        col = mix(col, col * 0.55, darkLane * 0.5 * (0.45 + 0.55 * uPhenomena6.w));
        col += float3(1.0, 0.95, 0.82) * exp(-bd * bd * 2.2) * 0.10 * smoothstep(0.30, 0.75, dust);
        float2 bulge = float2((uv.x - 0.60) * aspect, uv.y - 0.44);
        col += float3(1.0, 0.88, 0.66) * exp(-length(bulge) * 3.4) * 0.18;
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.988) * 0.85 * (1.0 - smoothstep(0.72, 1.0, uv.y));
        col += float3(1.0, 0.94, 0.84) * starfield(p * 92.0 + 31.7, t, 0.984) * 0.65 * (1.0 - smoothstep(0.70, 1.0, uv.y));
    }
    col *= mix(0.70, 1.0, smoothstep(0.0, 0.62, uv.x));
    col *= mix(0.80, 1.0, smoothstep(0.0, 0.10, uv.y));
    col *= uExposure;
    return half4(col, 1.0);
}
"""

private val DECK_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uDetail;
uniform float uStyle;
uniform float uCloud;
uniform float uStorm;
uniform float uSpin;
uniform float uExposure;
uniform float4 uPhenomena;
uniform float4 uPhenomena2;
uniform float4 uPhenomena4;
uniform float4 uPhenomena5;
uniform float3 uSkyHigh;
uniform float3 uSkyLow;
uniform float3 uCloudLight;
uniform float3 uCloudDark;
uniform float3 uGlow;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float2 p = float2(uv.x * aspect, uv.y);
    float t = iPhase;
    float horizon = 0.56 + 0.010 * sin(uv.x * 2.2 + t * 6.2832);
    float sunPosX = uStyle > 3.5 ? 0.68 : 0.76;
    float2 sunPos = float2(sunPosX, horizon - 0.06);
    float2 sd = float2((uv.x - sunPos.x) * aspect, uv.y - sunPos.y);
    float sdist = length(sd);
    // 1 bar 云层高度的天空：厚大气散射 + 临边霾 + 太阳辉光
    float skyT = 1.0 - smoothstep(0.0, horizon + 0.06, uv.y);
    float3 col = mix(uSkyLow, uSkyHigh, pow(clamp(skyT, 0.0, 1.0), 0.72));
    col += uGlow * exp(-abs(uv.y - horizon) * 10.0) * 0.26;
    col += uGlow * exp(-sdist * (uStyle > 3.5 ? 3.2 : 2.6)) * (uStyle > 3.5 ? 0.62 : 0.46);
    col = mix(col, uGlow * 1.08, smoothstep(0.075, 0.018, sdist) * (uStyle > 3.5 ? 0.55 : 0.40));
    // 高层薄云丝：随云量与天气扰动
    float skyWisp = fbm(float2(p.x * 2.2 + t * 0.20, p.y * 7.0 + 1.3));
    float wispMask = smoothstep(0.56, 0.86, skyWisp)
        * smoothstep(horizon + 0.02, horizon + 0.16, uv.y)
        * smoothstep(0.0, 0.10, uv.y - horizon);
    col += uCloudLight * wispMask * 0.14 * uCloud * (1.0 - skyT);
    // 土星：天空中淡淡的光环弧
    if (uStyle > 0.5 && uStyle < 1.5) {
        float ringDist = abs((uv.y - 0.25) - 0.20 * (uv.x - 0.5) - 0.05);
        float ring = smoothstep(0.052, 0.0, ringDist) * (0.40 + 0.28 * sin(uv.x * 9.0));
        float ringGap = 1.0 - 0.65 * uPhenomena5.y * smoothstep(0.007, 0.0, abs(ringDist - 0.014));
        float ringShadow = 1.0 - 0.28 * uPhenomena5.y * smoothstep(0.04, 0.0, abs(uv.y - (horizon + 0.10)));
        col += uCloudLight * ring * ringGap * ringShadow * 0.40 * uPhenomena4.y * smoothstep(0.0, 0.22, uv.x) * (1.0 - smoothstep(0.78, 1.0, uv.x));
    }
    // 天王星：极细暗环
    if (uStyle > 1.5 && uStyle < 2.5) {
        float ringDist = abs((uv.y - 0.23) - 0.16 * (uv.x - 0.5));
        col += uCloudLight * smoothstep(0.022, 0.0, ringDist) * 0.14;
    }
    // 云海：透视铺开的多层云顶、自阴影与云隙深度（随 uDetail 控制层数）
    if (uv.y > horizon - 0.03) {
        float2 cloudUV = uv;
        float below = max(uv.y - horizon + 0.03, 0.0008);
        float z = 1.0 / (below + 0.042);
        float stormWarp = uStorm * sin(z * 0.22 + t * 3.0) * 0.18;
        float2 q1 = float2((cloudUV.x - 0.5) * z * 0.55 + t * 0.15 + stormWarp + uSpin * 6.2832, z * 0.30);
        float n1 = fbm(q1 * 0.9);
        float w = fbm(q1 * 0.55 + float2(t * 0.08, 2.7));
        float bands = 0.5 + 0.5 * sin(z * 0.82 + n1 * 6.0 + w * 2.4 + t * 0.42);
        float baseMix = clamp(bands * 0.52 + n1 * 0.46, 0.0, 1.0);
        float3 cloud = mix(uCloudDark, uCloudLight, baseMix);
        float n1b = fbm((q1 + float2(0.14, 0.10)) * 0.9);
        float lit = clamp(0.46 + (n1 - n1b) * 3.4 + (1.0 - below) * 0.18, 0.14, 1.18);
        cloud *= mix(0.62, 1.12, lit);
        cloud = mix(cloud, uGlow, pow(lit, 3.0) * 0.18);
        float3 detailSum = float3(0.0);
        float detailWeight = 0.0;
        for (int i = 0; i < 3; i++) {
            if (float(i) >= uDetail) break;
            float fi = float(i);
            float2 stormShift = float2(sin(z * 0.17 + fi), cos(z * 0.13 - fi)) * uStorm * 0.12;
            float2 qi = float2(
                (cloudUV.x - 0.5) * z * (0.86 + fi * 0.42) + t * (0.14 + fi * 0.07) + stormShift.x,
                z * (0.38 + fi * 0.24) + fi * 5.3 + stormShift.y
            );
            float ni = fbm(qi * (1.2 + fi * 0.38));
            float niche = fbm(qi * 2.6 + float2(-t * 0.2, fi));
            float dens = smoothstep(0.34, 0.78, ni * 0.68 + niche * 0.36) * (0.48 + 0.52 * uCloud);
            float lightI = clamp(0.34 + (ni - niche) * 1.8 + (1.0 - fi / 3.0) * 0.24, 0.10, 1.18);
            float3 layerCol = mix(uCloudDark, uCloudLight, lightI);
            layerCol = mix(layerCol, uGlow, pow(lightI, 3.0) * 0.24);
            detailSum += layerCol * dens;
            detailWeight += dens;
        }
        cloud = mix(cloud, detailSum / max(detailWeight, 0.001), clamp(detailWeight * 0.48, 0.0, 0.82));
        cloud = mix(cloud, uSkyLow * 1.08, (1.0 - smoothstep(0.0, 0.10, below)) * 0.72);
        cloud *= 0.70 + 0.30 * smoothstep(0.0, 0.22, below);
        float deckMask = smoothstep(horizon - 0.028, horizon + 0.016, uv.y);
        col = mix(col, cloud, deckMask);
        // 木星大红斑 / 海王星暗斑 / 热木星高温亮区
        if (uStyle < 0.5) {
            float2 vp = float2((uv.x - 0.62) * aspect, (uv.y - (horizon + 0.13)) * 2.4);
            float vd = length(vp);
            float swirl = fbm(float2(atan(vp.y, vp.x) * 2.0 + t * 0.6, vd * 5.0));
            float vortex = smoothstep(0.16, 0.04, vd) * (0.65 + 0.35 * swirl);
            col = mix(col, float3(0.78, 0.36, 0.24), vortex * 0.55 * max(uPhenomena2.w, 0.2));
        } else if (uStyle > 2.5 && uStyle < 3.5) {
            float2 vp = float2((uv.x - 0.66) * aspect, (uv.y - (horizon + 0.12)) * 2.2);
            col *= mix(1.0, 0.55, smoothstep(0.14, 0.04, length(vp)));
        } else if (uStyle > 3.5 && uStyle < 4.5) {
            float2 vp = float2((uv.x - 0.60) * aspect, (uv.y - (horizon + 0.12)) * 2.4);
            float vd = length(vp);
            float swirl = fbm(float2(atan(vp.y, vp.x) * 2.0 - t * 0.8, vd * 4.5));
            col = mix(col, uGlow, smoothstep(0.13, 0.035, vd) * (0.36 + 0.26 * swirl));
        }
        // 冰巨星与亚海王星：快速卷云带（style 6 热木星为高温岩云，不加冰晶卷云）
        if (uStyle > 1.5 && uStyle < 5.5) {
            float streak = fbm(float2((uv.x * 2.2 - t * 0.9) * 2.0, (uv.y - horizon) * 16.0));
            float cirrus = smoothstep(0.62, 0.86, streak)
                * (1.0 - smoothstep(horizon + 0.02, horizon + 0.25, uv.y))
                * smoothstep(0.0, 0.04, uv.y - horizon);
            col += uCloudLight * cirrus * (uStyle > 3.5 ? 0.22 : 0.16) * (0.4 + 0.6 * uPhenomena2.z + 0.6 * uPhenomena2.w);
        }
        // 热木星高温深层辉光
        if (uStyle > 5.5) {
            col += uGlow * 0.10 * (1.0 - smoothstep(horizon, horizon + 0.36, uv.y));
        }
        // 铁雨：热木星硅酸盐/铁质雨滴斜向坠落（仅铁雨条件）
        if (uPhenomena.z > 0.01) {
            float2 rg = float2(p.x * 66.0, p.y * 20.0 - t * 235.0);
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 2.1), hash21(rc + 6.7)) - 0.5) * float2(0.5, 0.2);
            float rd = length((rf - ro) * float2(1.5, 0.30));
            float iron = step(0.966, hash21(rc)) * smoothstep(0.15, 0.02, rd);
            col += float3(0.92, 0.86, 0.78) * iron * 0.55 * uPhenomena.z * smoothstep(horizon, horizon + 0.36, uv.y);
        }
        // 木星与热木星：深云层闪电闪烁
        if (uStyle < 0.5 || (uStyle > 3.5 && uStyle < 4.5) || uStorm > 0.72) {
            float flash = pow(max(0.0, sin(uv.x * 17.0 + t * 6.2832 * 3.0)), 18.0)
                * smoothstep(0.42, 0.85, fbm(float2(uv.x * 9.0 + t * 2.0, uv.y * 7.0)));
            float flick = smoothstep(0.86, 1.0, sin(t * 6.2832 * 7.0 + uv.x * 12.0));
            col += float3(0.86, 0.92, 1.0) * flash * flick * 0.78 * smoothstep(horizon, horizon + 0.30, uv.y);
        }
    }
    col = mix(col, uSkyLow * 0.45, smoothstep(0.88, 1.0, uv.y) * 0.5);
    col *= mix(0.62, 1.0, smoothstep(0.0, 0.62, uv.x));
    col *= mix(0.78, 1.0, smoothstep(0.0, 0.14, uv.y));
    col *= uExposure;
    return half4(col, 1.0);
}
"""

private val SUN_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uDetail;
uniform float4 uPhenomena5;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5);
    float t = iPhase;
    float r = length(p);
    float discR = 0.40;
    float inDisc = smoothstep(discR, discR - 0.006, r);
    // 深空底 + 日冕流带
    float3 col = float3(0.012, 0.006, 0.004);
    float ang = atan(p.y, p.x);
    float streamer = 0.55 + 0.45 * sin(ang * 9.0 + t * 1.4) * sin(ang * 4.0 - t * 0.8);
    float corona = exp(-max(r - discR, 0.0) * 7.5) * (0.55 + 0.45 * streamer);
    col += float3(1.0, 0.72, 0.38) * corona * 0.55;
    col += float3(1.0, 0.92, 0.76) * exp(-max(r - discR, 0.0) * 26.0) * 0.65;
    // 日珥 prominence：沿临边拱起的磁环
    for (int i = 0; i < 4; i++) {
        float fi = float(i);
        float pa = -2.4 + fi * 1.25 + 0.35 * sin(t * 2.0 + fi * 1.7);
        float arcR = discR + 0.035 + 0.025 * sin(fi * 2.3 + t * 1.1);
        float da = abs(atan(sin(ang - pa), cos(ang - pa)));
        float promRing = exp(-abs(r - arcR) * 90.0) * (1.0 - smoothstep(0.10, 0.24, da));
        col += float3(1.0, 0.42, 0.16) * promRing * 0.85 * (0.55 + 0.75 * uPhenomena5.w);
        col += float3(1.0, 0.68, 0.30) * exp(-abs(r - arcR) * 34.0) * (1.0 - smoothstep(0.12, 0.30, da)) * 0.22;
    }
    if (inDisc > 0.001) {
        float2 sp = p / discR;
        float rn = length(sp);
        float mu = sqrt(max(1.0 - rn * rn, 0.0));
        // 米粒组织 granule：两级蜂窝状对流颗粒，亮颗粒中心 + 暗间纹（频率与质量档无关）
        float2 gq = sp * 8.0;
        float g1 = fbm(gq + float2(t * 0.05, 0.0));
        float g2 = fbm(gq * 2.3 + float2(1.7, 0.6) - float2(0.0, t * 0.04));
        float granule = smoothstep(0.34, 0.66, g1 * 0.62 + g2 * 0.38);
        float lanes = smoothstep(0.18, 0.44, g1 * 0.62 + g2 * 0.38);
        // 5772 K 光球色温：中心近白黄，临边转橙红
        float3 plasma = mix(float3(1.0, 0.46, 0.16), float3(1.0, 0.78, 0.40), lanes);
        plasma = mix(plasma, float3(1.0, 0.97, 0.88), granule * 0.72);
        // 黑子：本影 umbra（约 3700–3800 K）+ 半影 penumbra
        float spotField = fbm(sp * 2.1 + float2(4.3, 1.1));
        float2 s1 = float2(0.30, -0.16);
        float2 s2 = float2(-0.34, 0.28);
        float d1 = length((sp - s1) * float2(1.0, 0.86));
        float d2 = length((sp - s2) * float2(1.0, 0.92));
        float penumbra = max(1.0 - smoothstep(0.10, 0.17, d1), 1.0 - smoothstep(0.07, 0.12, d2));
        float umbra = max(1.0 - smoothstep(0.045, 0.075, d1), 1.0 - smoothstep(0.03, 0.055, d2));
        plasma *= mix(1.0, 0.58, penumbra);
        plasma *= mix(1.0, 0.24, umbra);
        // 活动区光斑：靠近临边更亮
        float facula = smoothstep(0.58, 0.82, spotField) * smoothstep(0.35, 0.92, rn) * 0.35;
        plasma += float3(1.0, 0.90, 0.68) * facula;
        // 临边昏暗 limbDarkening：I(mu) 近似 1 - u2*(1-mu)，u2≈0.7
        float limbDarkening = 0.36 + 0.64 * mu;
        plasma *= limbDarkening;
        plasma += float3(1.0, 0.55, 0.20) * pow(1.0 - mu, 3.0) * 0.35;
        col = mix(col, plasma, inDisc);
    }
    col *= mix(0.86, 1.0, smoothstep(0.0, 0.18, uv.y));
    return half4(col, 1.0);
}
"""

private val VEIL_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uDetail;
uniform float uDust;
uniform float4 uPhenomena3;
uniform float uVeilMode;
uniform float3 uColor;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    if (uDust <= 0.01) {
        return half4(0.0);
    }
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float2 p = float2(uv.x * aspect, uv.y);
    float t = iPhase;
    float flow = t * 2.2;
    float2 q = p * float2(1.5, 2.8);
    float w = fbm(q * 0.7 + float2(flow * 0.4, 0.0));
    float n = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.3);
    float n2 = fbm(q * 2.6 + float2(flow * 1.6, 1.2));
    float cloud = smoothstep(0.30, 0.66, n * 0.8 + n2 * 0.28);
    float lower = smoothstep(0.10, 0.46, uv.y);
    float streak = pow(vnoise(float2(p.x * 3.2 - t * 8.0, p.y * 20.0 + t * 2.0)), 5.0);
    // 第二层更近的雾团：视差更强，随天气强度抬升，形成"近景遮蔽 + 远景透出"的层次
    float2 qNear = p * float2(2.4, 3.6);
    float nearN = fbm(qNear + float2(flow * 1.4, 0.0) + float2(w, -w) * 1.1);
    float nearCloud = smoothstep(0.36, 0.72, nearN);
    float nearLower = smoothstep(0.18, 0.62, uv.y);
    float alpha = uDust * (0.18 + 0.64 * cloud * lower + 0.34 * streak * smoothstep(0.24, 0.50, uv.y));
    alpha += uDust * (0.10 + 0.36 * nearCloud * nearLower);
    // 屏幕贴附增强：雨滴（玻璃水珠）与低温结霜（仅对应天气条件）
    if (uVeilMode > 0.5 && uVeilMode < 1.5) {
        float2 dg = float2(p.x * 12.0, p.y * 18.0);
        float2 dc = floor(dg);
        float2 df = fract(dg) - 0.5;
        float2 doff = (float2(hash21(dc + 2.3), hash21(dc + 5.9)) - 0.5) * 0.6;
        float dd = length(df - doff);
        alpha += uDust * smoothstep(0.16, 0.05, dd) * 0.32;
        alpha += uDust * smoothstep(0.09, 0.0, dd) * 0.22;
    } else if (uVeilMode > 1.5) {
        float frostN = fbm(p * float2(7.0, 11.0) + float2(0.0, t * 0.05));
        float edge = smoothstep(0.22, 0.0, uv.y) + smoothstep(0.84, 1.0, uv.y);
        alpha += uDust * smoothstep(0.52, 0.86, frostN) * edge * 0.55 * max(uPhenomena3.x, 0.35);
    }
    alpha = clamp(alpha, 0.0, 0.86);
    return half4(uColor * alpha, alpha);
}
"""
