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

private data class VeilLook(
    val strength: Float,
    val color: Color,
    val cloudVeil: Float = 0f,
    val snowHeavy: Float = 0f,
    val mode: Float = 0f,
)

/** 按天气状态给温度区域叠加对应遮挡：地球前景云丝/雨雾/近景雪，以及其他天体的尘霾/热辉/冷雾。 */
private fun weatherVeilLook(body: CelestialBody, palette: HeroPalette): VeilLook? {
    val cond = body.condition
    if (palette.dustLevel > 0f) {
        return VeilLook(palette.dustLevel, Color(0xFFC58C52))
    }
    val kind = body.scene.kind
    if (kind == SceneKind.EARTH_NIGHT_CLOUD) {
        val phenomena = scenePhenomenaFor(kind, cond, body.solarElevationDeg)
        val cloudVeil = foregroundCloudFor(kind, cond)
        val rainy = cond.contains("雨") || cond.contains("雷")
        val snowy = cond.contains("雪")
        val mode = when {
            rainy -> 1f
            snowy -> 2f
            cloudVeil > 0.01f -> 3f
            else -> 0f
        }
        if (mode <= 0f) return null
        val color = when {
            snowy -> Color(0xFFD6E4F2)
            rainy -> Color(0xFFB7D0EA)
            else -> Color(0xFFB6C6DA)
        }
        return VeilLook(
            strength = if (mode == 3f) 0f else 0.38f,
            color = color,
            cloudVeil = cloudVeil,
            snowHeavy = phenomena.snowHeaviness,
            mode = mode,
        )
    }
    return when {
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
    suppressCloudVeil: Boolean = false,
    suppressPrecip: Boolean = false,
) {
    val palette = remember(body.condition, body.scene, body.solarElevationDeg, body.solarAzimuthDeg) {
        heroPalette(body)
    }
    val baseLook = weatherVeilLook(body, palette) ?: return
    // GLES 3D 前景云激活时关闭 AGSL 前景云丝，避免两层云叠加；纯云 mode3 直接跳过，雨雪/尘霾仍保留。
    if (suppressCloudVeil && baseLook.mode == 3f) return
    val look = if (suppressCloudVeil) baseLook.copy(cloudVeil = 0f) else baseLook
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
            snow = look.mode == 2f,
            cloudVeil = look.cloudVeil,
            snowHeaviness = look.snowHeavy,
            suppressPrecip = suppressPrecip,
        )
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val veil = look.color
    val detail = quality.tier().cloudSteps.coerceAtLeast(1).toFloat()
    val veilPhenomena = remember(body.scene.kind, body.condition, body.solarElevationDeg) {
        scenePhenomenaFor(body.scene.kind, body.condition, body.solarElevationDeg)
    }
    ScaledShaderCanvas(quality = quality, modifier = modifier) { widthPx, heightPx ->
        val effectivePhase = phaseProvider?.invoke() ?: phase
        shader.setFloatUniform("iResolution", widthPx, heightPx)
        shader.setFloatUniform("iPhase", effectivePhase)
        shader.setFloatUniform("uDetail", detail)
        shader.setFloatUniform("uDust", look.strength)
        shader.setFloatUniform("uCloudVeil", look.cloudVeil)
        shader.setFloatUniform("uSnowHeavy", look.snowHeavy)
        shader.setFloatUniform("uSuppressPrecip", if (suppressPrecip) 1f else 0f)
        shader.setFloatUniform("uPhenomena3", veilPhenomena.frost, veilPhenomena.raindrop, veilPhenomena.methaneLake, veilPhenomena.geyser)
        shader.setFloatUniform("uColor", veil.red, veil.green, veil.blue)
        shader.setFloatUniform("uVeilMode", look.mode)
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
        shader.setFloatUniform("uSnowHeavy", look.phenomena.snowHeaviness)
        shader.setFloatUniform("uRainHeavy", look.phenomena.rainHeaviness)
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
        shader.setFloatUniform("uGlassRain", deckPhenomena.glassRain)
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
// 一层八边形雪花：对齐小米 snow_screen_fragment_shader 的“深度分层 + 八边形 + x 随 y 倾斜”思路，
// 改用纯哈希避免贴图采样；front=1 为文字上层近景层（更大更快），front=0 为后景层。
float snowFlakeLayer(float2 p, float sec, float layer, float heavy, float front) {
    float depth = mix(4.8, 3.6, heavy);
    float spacing = layer * depth;
    float density = mix(1.25, 2.55, heavy) * (front > 0.5 ? 0.85 : 1.0);
    float2 depUV = p * spacing;
    float slant = (hash21(float2(layer, 7.3)) - 0.5) * 0.20;
    depUV.x += depUV.y * slant;
    depUV.x += sin(sec * (0.35 + 0.07 * layer) + layer * 2.7 + p.y * 1.6) * 0.10;
    float screenSpeed = (front > 0.5 ? 0.20 : 0.115) * (0.72 + 0.28 * heavy)
        * (front > 0.5 ? (1.22 - 0.16 * (layer - 1.0)) : (1.0 + 0.10 * (layer - 2.5)));
    depUV.y -= sec * screenSpeed * spacing;
    float2 cell = floor(depUV);
    float2 f = fract(depUV) - 0.5;
    float seed = layer * 13.7 + (front > 0.5 ? 37.0 : 0.0);
    float h = hash21(cell + seed);
    float prob = clamp(0.58 * density / max(layer, 1.0), 0.0, 0.85);
    float present = step(1.0 - prob, hash21(cell + float2(seed + 5.3, seed + 5.3)));
    float2 posOff = (float2(hash21(cell + float2(seed + 1.7, seed + 1.7)), hash21(cell + float2(seed + 9.1, seed + 9.1))) - 0.5) * 0.55;
    float2 q = abs(f - posOff);
    float d = 0.6 * max(q.x - q.y, q.x + q.y) + max(q.x, q.y);
    float depthSize = front > 0.5 ? (1.90 - 0.55 * (layer - 1.0)) : (0.55 - 0.07 * (layer - 2.5));
    float radius = (0.0022 + 0.0024 * h) * spacing * depthSize * (1.0 + 0.30 * heavy);
    float flake = 1.0 - smoothstep(radius * 0.35, radius, d);
    float twinkle = 0.86 + 0.14 * sin(sec * 1.8 + h * 6.2832);
    float alpha = (0.55 + 0.35 * h) / (1.0 + 0.055 * layer * depth);
    return flake * present * twinkle * alpha;
}
float snowField(float2 p, float t, float heavy, float front) {
    float sec = t * 26.0;
    float h = clamp(heavy, 0.0, 1.0);
    float s = 0.0;
    if (front > 0.5) {
        s += snowFlakeLayer(p, sec, 1.1, h, front) * 0.95;
        s += snowFlakeLayer(p, sec, 1.8, h, front) * 0.78;
    } else {
        s += snowFlakeLayer(p, sec, 2.8, h, front) * 0.86;
        s += snowFlakeLayer(p, sec, 3.8, h, front) * 0.70;
        s += snowFlakeLayer(p, sec, 4.8, h, front) * 0.56;
    }
    return clamp(s, 0.0, 1.0);
}
// 云内闪电（IC）：按 6 秒槽位哈希离散击穿，只在云体局部做 3 次指数衰减脉冲，
// 不做全屏移动正弦亮带，也不做整屏白闪；uv 为自顶向下 0..1 坐标。
float lightningFlash(float2 uv, float t, float seed) {
    float sec = t * 26.0;
    float slotPos = sec / 6.0 + seed;
    float slot = floor(slotPos);
    float local = fract(slotPos) * 6.0;
    float strikeOn = step(hash21(float2(slot, seed + 1.7)), 0.38);
    float p1 = exp(-abs(local - 0.18) * 30.0);
    float p2 = exp(-abs(local - 0.50) * 38.0) * 0.70;
    float p3 = exp(-abs(local - 0.84) * 48.0) * 0.42;
    float env = (p1 + p2 + p3) * strikeOn;
    float2 c = float2(0.26 + 0.48 * hash21(float2(slot, 3.1)), 0.26 + 0.24 * hash21(float2(slot, 7.7)));
    float2 d = float2((uv.x - c.x) * 1.15, uv.y - c.y);
    float r2 = 0.04 + 0.02 * hash21(float2(slot, 9.4));
    return env * exp(-dot(d, d) / r2);
}
float boltSegDist(float2 p, float2 a, float2 b) {
    float2 pa = p - a;
    float2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    return length(pa - ba * h);
}
// 程序化分支闪电（对齐小米 thunder_frag 的分支结构，不使用任何图片纹理）：
// 仅在与 lightningFlash 同一击穿槽位与脉冲窗口内绘制主干 + 两条分叉；无击穿时提前返回，开销接近 0。
float lightningBolt(float2 uv, float t, float seed) {
    float sec = t * 26.0;
    float slotPos = sec / 6.0 + seed;
    float slot = floor(slotPos);
    float local = fract(slotPos) * 6.0;
    if (step(hash21(float2(slot, seed + 1.7)), 0.38) < 0.5) return 0.0;
    float boltEnv = exp(-abs(local - 0.18) * 55.0) + exp(-abs(local - 0.50) * 65.0) * 0.55;
    if (boltEnv < 0.015) return 0.0;
    float2 c = float2(0.26 + 0.48 * hash21(float2(slot, 3.1)), 0.26 + 0.24 * hash21(float2(slot, 7.7)));
    float len = 0.16 + 0.12 * hash21(float2(slot, 11.3));
    float dir = hash21(float2(slot, 13.9)) > 0.5 ? 1.0 : -1.0;
    float2 p0 = c;
    float2 p1 = c + float2((hash21(float2(slot, 17.1)) - 0.5) * 0.10, len * 0.34 * dir);
    float2 p2 = p1 + float2((hash21(float2(slot, 19.3)) - 0.5) * 0.09, len * 0.32 * dir);
    float2 p3 = p2 + float2((hash21(float2(slot, 23.7)) - 0.5) * 0.08, len * 0.34 * dir);
    float2 f1 = p1 + float2((hash21(float2(slot, 29.1)) - 0.5) * 0.11, len * 0.30 * dir);
    float2 f2 = f1 + float2((hash21(float2(slot, 31.7)) - 0.5) * 0.09, len * 0.26 * dir);
    float2 g1 = p2 + float2((hash21(float2(slot, 37.3)) - 0.5) * 0.09, len * 0.22 * dir);
    float d = boltSegDist(uv, p0, p1);
    d = min(d, boltSegDist(uv, p1, p2));
    d = min(d, boltSegDist(uv, p2, p3));
    d = min(d, boltSegDist(uv, p1, f1));
    d = min(d, boltSegDist(uv, f1, f2));
    d = min(d, boltSegDist(uv, p2, g1));
    float core = 1.0 - smoothstep(0.0002, 0.0022, d);
    float glow = 1.0 - smoothstep(0.0, 0.018, d);
    return (core * 0.95 + glow * 0.32) * boltEnv;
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
uniform float uSnowHeavy;
uniform float uRainHeavy;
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
        // 远日点水冰云带/极冠云：低尘冷色云团，仅 2 次 vnoise，无额外 fBm
        if (uCloud > 0.01) {
            float cw1 = vnoise(float2(p.x * 1.30 + t * 0.06, p.y * 2.20 + 0.5));
            float cw2 = vnoise(float2(p.x * 2.70 - t * 0.09, p.y * 4.10 + 1.3));
            float cf = cw1 * 0.66 + cw2 * 0.34;
            float cm = smoothstep(0.52, 0.78, cf) * (0.30 + 0.45 * uCloud);
            float cb = smoothstep(0.10, 0.40, uv.y) * (1.0 - smoothstep(0.82, 1.0, uv.y));
            col = mix(col, mix(uCloudColor * 0.72, uCloudColor * 1.08, cw1), cm * cb);
        }
        col += float3(0.82, 0.88, 1.0) * starfield(p * 150.0, t, 0.992) * 0.55 * uNight * (1.0 - smoothstep(0.45, 0.78, uv.y));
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
        float snowy = smoothstep(1.5, 1.9, uPrecip);
        float3 cc = mix(uCloudColor * 0.42, uCloudColor * 1.22, shade) * (1.0 - 0.18 * snowy);
        col = mix(col, cc, cov * (0.20 + 0.52 * uCloud));
        // 雷暴闪电：云内随机放电闪光（仅雷雨条件），局部多脉冲照亮云体
        if (uPhenomena2.x > 0.01) {
            float lf = lightningFlash(uv, t, 1.0);
            col += float3(0.84, 0.91, 1.0) * lf * (0.55 + 0.65 * cov) * 0.95 * uPhenomena2.x;
            col += float3(0.93, 0.97, 1.0) * lightningBolt(uv, t, 1.0) * 1.10 * uPhenomena2.x;
        }
        if (uPrecip > 0.5 && uPrecip < 1.5) {
            float rh = max(uRainHeavy, 0.25);
            float2 rg = float2(p.x * (70.0 + 55.0 * rh), p.y * (20.0 + 12.0 * rh) - t * (240.0 + 170.0 * rh));
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 1.7), hash21(rc + 4.3)) - 0.5) * float2(0.6, 0.2);
            float rd = length((rf - ro) * float2(1.4, 0.35));
            float rain = step(0.986 - 0.024 * rh, hash21(rc)) * smoothstep(0.16, 0.02, rd);
            col += float3(0.68, 0.85, 0.96) * rain * (0.22 + 0.20 * rh) * smoothstep(0.12, 0.32, uv.y);
        } else if (uPrecip > 1.5) {
            col += float3(0.88, 0.93, 1.0) * snowField(p, t, uSnowHeavy, 0.0) * 0.72 * smoothstep(0.02, 0.14, uv.y);
        }
    } else if (uMode < 2.5) {
        // 金星：硫酸云大气覆盖 + 超旋云带 + 硫酸云闪电（无地表）
        float flow = t * 0.9 * (1.0 + 0.6 * uPhenomena4.w);
        float2 q = p * float2(1.3, 2.4);
        float w = fbm(q * 0.7 + float2(flow * 0.3, 0.0));
        float n = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.2);
        float bands = 0.5 + 0.5 * sin(uv.y * 22.0 + n * 4.0 + flow);
        float sulfuricVis = max(uPhenomena2.y, 0.25);
        col = mix(col, uCloudColor, bands * 0.32 * sulfuricVis);
        col += uSunColor * exp(-abs(uv.y - 0.62) * 8.0) * 0.25;
        if (uPhenomena2.x > 0.01) {
            float vf = lightningFlash(uv, t, 2.3);
            col += float3(1.0, 0.90, 0.72) * vf * 0.60 * uPhenomena2.x;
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
        } else if (uMode < 4.5) {
        // 冥王星：稀疏星野 + 远处微光 + 薄霾分层 + 冷色天体盘（无冰面地表）
        col += float3(0.85, 0.92, 1.0) * starfield(p * 160.0, t, 0.992) * 0.9 * (1.0 - smoothstep(0.4, 0.8, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        col += uSunColor * exp(-d * 14.0) * 0.5;
        col += uCloudColor * fbm(p * float2(2.0, 5.0) + float2(t * 0.05, 0.0)) * 0.16 * smoothstep(0.15, 0.85, uv.y) * max(float(uHazeLayers), 1.0);
        float2 pd = float2((uv.x - 0.80) * aspect, uv.y - 0.46);
        float pdist = length(pd);
        float pDisc = smoothstep(0.075, 0.070, pdist);
        float pAlbedo = 0.55 + 0.35 * fbm(p * 9.0 + 3.0);
        col = mix(col, mix(uBot, float3(0.82, 0.86, 0.94), pAlbedo), pDisc * 0.85);
        col += float3(0.55, 0.65, 0.85) * exp(-pdist * 12.0) * 0.15;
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
        // 水星：强日 + 星野 + 稀薄外逸层 + 钠尾（无陨坑地表）
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.993) * 0.8 * (1.0 - smoothstep(0.45, 0.82, uv.y)) * mix(1.0, 0.15, uDaylight);
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        float pulse = 0.92 + 0.08 * sin(t * 6.2832);
        col += uSunColor * exp(-d * 5.0) * 0.65 * pulse;
        col = mix(col, uSunColor, smoothstep(0.16 * pulse, 0.09 * pulse, d));
        float tailX = uv.x - uSunPos.x;
        float tailY = uv.y - uSunPos.y;
        float tail = exp(-abs(tailY) * 14.0) * smoothstep(-0.12, 0.65, tailX) * exp(-max(tailX, 0.0) * 2.6);
        col += float3(0.98, 0.82, 0.52) * tail * 0.28 * uPhenomena5.x;
    } else if (uMode < 7.5) {
        // 系外岩石行星：红矮星微光 + 晨昏带薄云（无地表）
        col += float3(0.85, 0.9, 1.0) * starfield(p * 150.0, t, 0.990) * 0.9 * (1.0 - smoothstep(0.45, 0.82, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        col += uSunColor * exp(-d * 3.8) * 0.36;
        col = mix(col, uSunColor, smoothstep(0.05, 0.016, d) * 0.82);
        float2 q = p * float2(1.4, 2.4);
        float n = fbm(q + float2(t * 0.8, 0.0));
        col = mix(col, uCloudColor, smoothstep(0.54, 0.80, n) * 0.22 * (1.0 - smoothstep(0.58, 0.86, uv.y)));
    } else if (uMode < 8.5) {
        // ?????????????????????/????????
        float skyVertical = smoothstep(0.0, 1.0, uv.y);
        float snowy = smoothstep(1.5, 1.9, uPrecip);
        float precipSky = smoothstep(0.5, 1.5, uPrecip);
        float3 skyHigh = mix(float3(0.10, 0.26, 0.54), float3(0.015, 0.030, 0.082), uNight);
        float3 skyLow = mix(float3(0.56, 0.74, 0.92), float3(0.09, 0.15, 0.27), uNight);
        float3 clearSky = mix(skyHigh, skyLow, skyVertical);
        // 雨雪阴天改用页面气候色板（珠峰降雪从亮蓝晴天切到阴雪蓝灰，避免白雪点像星点）
        float3 wetHigh = mix(uTop, uMid, 0.30);
        float3 wetLow = mix(uMid, uBot, 0.22);
        float3 wetSky = mix(wetHigh, wetLow, skyVertical) * (1.0 - 0.08 * snowy);
        col = mix(clearSky, wetSky, precipSky);
        col += float3(0.95, 0.45, 0.22) * exp(-abs(uv.y - 0.52) * 7.0) * 0.18 * uDaylight * (1.0 - uDaylight) * (1.0 - precipSky);
        if (uNight > 0.5) {
            col += float3(0.85, 0.90, 1.0) * starfield(p * 140.0, t, 0.984) * 0.95 * (1.0 - 0.75 * precipSky);
            float bd = (uv.y - 0.30 - 0.10 * sin(uv.x * 3.0 + 0.8)) * 4.6;
            float band = exp(-bd * bd);
            float dustBand = fbm(p * float2(3.0, 6.0) + float2(t * 0.02, 0.0));
            col += float3(0.34, 0.40, 0.62) * band * dustBand * 0.36;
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
            col += uSunColor * exp(-sdLen * 3.6) * 0.42 * (1.0 - 0.60 * precipSky);
            col = mix(col, uSunColor, smoothstep(0.055, 0.018, sdLen) * 0.80 * (1.0 - 0.50 * precipSky));
            float halo = smoothstep(0.012, 0.0, abs(sdLen - 0.30)) * 0.32;
            float parhelia = smoothstep(0.022, 0.0, length(float2(abs(sd.x) - 0.32, sd.y * 1.4))) * 0.42;
            col += uSunColor * (halo * 0.5 + parhelia * 0.7) * (0.35 + 0.65 * uCloud) * (1.0 - 0.65 * precipSky);
        }
        // 全屏体积云：2 次 fbm + 2 次单层噪声，较旧 4 次 fbm 方案减少约 40% 噪声采样
        float2 cloudUv = float2(uv.x * 2.4 + t * 0.05, uv.y * 2.8 - t * 0.025);
        float cloudLow = fbm(cloudUv * 0.75 + float2(0.0, 0.7));
        float cloudMid = fbm(cloudUv * 1.55 + float2(-t * 0.08, 1.9));
        float cloudHigh = vnoise(cloudUv * 2.9 + float2(t * 0.13, -2.4));
        float cloudField = clamp(cloudLow * 0.58 + cloudMid * 0.30 + cloudHigh * 0.12, 0.0, 1.0);
        float cloudMask = smoothstep(0.30 - uCloud * 0.12, 0.80, cloudField) * (0.46 + 0.54 * uCloud);
        float cloudShade = clamp(0.38 + (cloudLow - vnoise(cloudUv * 0.75 + float2(0.12, 0.78))) * 2.6, 0.12, 1.0);
        float3 dayCloudLight = mix(float3(0.94, 0.98, 1.0), float3(0.72, 0.79, 0.90), snowy);
        float3 dayCloudDark = mix(float3(0.42, 0.54, 0.72), float3(0.34, 0.43, 0.58), snowy);
        float3 cloudLight = mix(dayCloudLight, float3(0.26, 0.34, 0.50), uNight);
        float3 cloudDark = mix(dayCloudDark, float3(0.035, 0.055, 0.11), uNight);
        float3 volumeCloud = mix(cloudDark, cloudLight, cloudShade);
        float2 lightVector = normalize(float2(uLightDir.x, -uLightDir.y));
        float cloudRim = smoothstep(0.18, 0.90, dot(normalize(float2(cloudMid - 0.5, cloudHigh - 0.5)), lightVector));
        volumeCloud *= mix(0.70, 1.18, cloudRim);
        col = mix(col, volumeCloud, cloudMask * mix(0.72, 0.92, snowy));
        col += cloudLight * exp(-cloudField * 7.0) * (0.05 + 0.16 * uCloud);
        if (uPrecip > 0.5 && uPrecip < 1.5) {
            float rh = max(uRainHeavy, 0.25);
            float2 rg = float2(p.x * (68.0 + 54.0 * rh), p.y * (20.0 + 12.0 * rh) - t * (240.0 + 170.0 * rh));
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 1.7), hash21(rc + 4.3)) - 0.5) * float2(0.6, 0.2);
            float rd = length((rf - ro) * float2(1.4, 0.35));
            float rain = step(0.986 - 0.024 * rh, hash21(rc)) * smoothstep(0.16, 0.02, rd);
            col += float3(0.68, 0.85, 0.96) * rain * (0.20 + 0.19 * rh) * smoothstep(0.10, 0.28, uv.y);
        } else if (uPrecip > 1.5) {
            col += float3(0.90, 0.94, 1.0) * snowField(p, t, uSnowHeavy, 0.0) * 0.92 * smoothstep(0.02, 0.12, uv.y);
        }
        if (uPhenomena2.x > 0.01) {
            float lf = lightningFlash(uv, t, 3.7);
            col += float3(0.86, 0.92, 1.0) * lf * (0.45 + 0.65 * cloudMask) * 0.90 * uPhenomena2.x;
            col += float3(0.93, 0.97, 1.0) * lightningBolt(uv, t, 3.7) * 1.05 * uPhenomena2.x;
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
        // 土卫六：橙色浓霾分层 + 低角度微光 + 甲烷雨（无湖海地表）
        float hazeRef = 0.64 + 0.012 * sin(uv.x * 3.0 + t * 6.2832);
        col = mix(uTop * 0.7, uMid, smoothstep(0.0, 1.0, uv.y));
        col += uSunColor * exp(-abs(uv.y - hazeRef) * 9.0) * 0.45;
        col += uSunColor * exp(-length(float2((uv.x - 0.72) * aspect, uv.y - 0.24)) * 6.0) * 0.35;
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            if (fi >= uHazeLayers) break;
            float bandY = hazeRef * (0.36 + fi * 0.22);
            float hzBand = exp(-abs(uv.y - bandY) * (9.0 + fi * 3.0))
                * (0.55 + 0.45 * fbm(float2(uv.x * (2.4 + fi) + t * (0.3 + fi * 0.2), uv.y * 9.0 + fi * 2.0)));
            col += uCloudColor * hzBand * (0.14 - fi * 0.03);
        }
        col += uCloudColor * fbm(float2(uv.x * 2.4 + t * 0.6, uv.y * 9.0)) * 0.18;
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
        // 木卫一：暗夜天空 + 多火山羽流（无硫磺地表）
        col = mix(uTop, uMid, smoothstep(0.0, 1.0, uv.y));
        col += uSunColor * exp(-abs(uv.y - 0.68) * 10.0) * 0.25;
        float hline = 0.68;
        float2 pp = float2(uv.x - 0.34, uv.y - hline);
        float plume = exp(-abs(pp.x) * 26.0) * smoothstep(0.34, 0.0, pp.y) * (0.5 + 0.5 * fbm(float2(uv.x * 12.0 + t * 2.0, uv.y * 6.0)));
        col += float3(1.0, 0.62, 0.18) * plume * 0.9 * uPhenomena4.x;
        float2 pp2 = float2(uv.x - 0.68, uv.y - hline);
        float plume2 = exp(-abs(pp2.x) * 24.0) * smoothstep(0.28, 0.0, pp2.y) * (0.5 + 0.5 * fbm(float2(uv.x * 14.0 - t * 1.6, uv.y * 7.0 + 3.1)));
        col += float3(1.0, 0.58, 0.16) * plume2 * 0.55 * uPhenomena4.x;
    } else if (uMode < 14.5) {
        // 土卫二：冰质星野 + 间歇喷泉羽流（无冰壳地表）
        col = mix(uTop, uMid, smoothstep(0.0, 1.0, uv.y));
        col += float3(0.85, 0.92, 1.0) * starfield(p * 150.0, t, 0.990) * 0.75 * (1.0 - smoothstep(0.4, 0.85, uv.y));
        col += uSunColor * exp(-abs(uv.y - 0.72) * 12.0) * 0.18;
        if (uPhenomena3.w > 0.01) {
            for (int i = 0; i < 4; i++) {
                float x = 0.24 + float(i) * 0.17;
                float plume = exp(-abs(uv.x - x - 0.02 * sin(uv.y * 40.0 + t * 6.2832)) * 80.0) * smoothstep(0.70, 0.32, uv.y) * smoothstep(0.0, 0.06, 0.70 - uv.y);
                col += float3(0.78, 0.90, 1.0) * plume * 0.48 * uPhenomena3.w * (0.5 + 0.5 * uPhenomena2.z);
            }
        }
    } else if (uMode < 15.5) {
        // 熔岩行星：炽热天幕 + 岩雨与热浪 + 熔岩世界微光（无岩浆海地表）
        col = mix(uTop, uMid, smoothstep(0.0, 1.0, uv.y));
        col += float3(1.0, 0.42, 0.10) * exp(-abs(uv.y - 0.62) * 7.0) * 0.55;
        float heat = fbm(float2(uv.x * 3.0 + t * 0.3, uv.y * 6.0 - t * 0.4));
        col += float3(1.0, 0.45, 0.14) * smoothstep(0.55, 0.90, heat) * 0.22 * smoothstep(0.25, 0.9, uv.y);
        if (uPhenomena.w > 0.01) {
            float2 rg = float2(p.x * 58.0, p.y * 18.0 - t * 210.0);
            float2 rc = floor(rg);
            float2 rf = fract(rg) - 0.5;
            float2 ro = (float2(hash21(rc + 2.7), hash21(rc + 6.3)) - 0.5) * float2(0.5, 0.2);
            float rd = length((rf - ro) * float2(1.5, 0.30));
            float rock = step(0.968, hash21(rc)) * smoothstep(0.15, 0.02, rd);
            col += float3(1.0, 0.56, 0.18) * rock * 0.62 * uPhenomena.w * smoothstep(0.10, 0.30, uv.y);
        }
        float2 ld = float2((uv.x - 0.80) * aspect, uv.y - 0.46);
        col += float3(1.0, 0.52, 0.18) * exp(-length(ld) * 10.0) * 0.35;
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
    // 霜花/雨滴屏幕贴附：所有天体场景共用的表层（火星 CO₂ 霜、冥王星/木卫一/土卫二霜冰与地球雨滴），仅条件命中时执行。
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
uniform float uGlassRain;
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
    float flow = t * (0.22 + 0.10 * uStorm) + uSpin * 6.2832;
    float baseNoise = fbm(p * float2(1.8, 4.8) + float2(flow * 0.24, -flow * 0.08));
    float detailNoise = fbm(p * float2(4.4, 11.0) + float2(-flow * 0.52, flow * 0.18));
    float turbulence = fbm(p * float2(2.7, 7.2) + float2(detailNoise * 0.8, baseNoise * 0.6));
    float bands = 0.5 + 0.5 * sin(uv.y * 19.0 + baseNoise * 5.2 + turbulence * 2.2 + flow);
    float gasField = clamp(baseNoise * 0.48 + detailNoise * 0.22 + bands * 0.30, 0.0, 1.0);
    float3 col = mix(uSkyHigh, uSkyLow, smoothstep(0.0, 1.0, uv.y));
    float3 gas = mix(uCloudDark, uCloudLight, gasField);
    gas = mix(gas, uGlow, smoothstep(0.62, 0.92, turbulence) * 0.32);
    col = mix(col, gas, (0.48 + 0.42 * uCloud) * smoothstep(0.12, 0.92, gasField));
    col += uCloudLight * smoothstep(0.58, 0.90, detailNoise) * 0.08 * uCloud;
    if (uStyle > 0.5 && uStyle < 1.5) {
        float ringDist = abs((uv.y - 0.25) - 0.20 * (uv.x - 0.5) - 0.05);
        float ring = smoothstep(0.052, 0.0, ringDist) * (0.40 + 0.28 * sin(uv.x * 9.0));
        float ringGap = 1.0 - 0.65 * uPhenomena5.y * smoothstep(0.007, 0.0, abs(ringDist - 0.014));
        col += uCloudLight * ring * ringGap * 0.40 * uPhenomena4.y * smoothstep(0.0, 0.22, uv.x) * (1.0 - smoothstep(0.78, 1.0, uv.x));
    }
    if (uStyle > 1.5 && uStyle < 2.5) {
        float ringDist = abs((uv.y - 0.23) - 0.16 * (uv.x - 0.5));
        col += uCloudLight * smoothstep(0.022, 0.0, ringDist) * 0.14;
    }
    if (uStyle < 0.5) {
        float2 vp = float2((uv.x - 0.62) * aspect, uv.y - 0.46);
        float vd = length(vp);
        float swirl = fbm(float2(atan(vp.y, vp.x) * 2.0 + t * 0.6, vd * 5.0));
        col = mix(col, float3(0.78, 0.36, 0.24), smoothstep(0.16, 0.04, vd) * (0.65 + 0.35 * swirl) * 0.55 * max(uPhenomena2.w, 0.2));
    } else if (uStyle > 2.5 && uStyle < 3.5) {
        float2 vp = float2((uv.x - 0.66) * aspect, uv.y - 0.44);
        col *= mix(1.0, 0.55, smoothstep(0.14, 0.04, length(vp)));
    } else if (uStyle > 3.5 && uStyle < 4.5) {
        float2 vp = float2((uv.x - 0.60) * aspect, uv.y - 0.43);
        float vd = length(vp);
        float swirl = fbm(float2(atan(vp.y, vp.x) * 2.0 - t * 0.8, vd * 4.5));
        col = mix(col, uGlow, smoothstep(0.13, 0.035, vd) * (0.36 + 0.26 * swirl));
    } else if (uStyle > 5.5) {
        col += uGlow * 0.10 * smoothstep(0.15, 0.85, gasField);
    }
    if (uStyle > 1.5 && uStyle < 5.5) {
        float cirrus = smoothstep(0.62, 0.86, fbm(float2((uv.x * 2.2 - t * 0.9) * 2.0, uv.y * 16.0)));
        col += uCloudLight * cirrus * (uStyle > 3.5 ? 0.22 : 0.16) * uCloud;
    }
    if (uPhenomena.z > 0.01) {
        float2 rg = float2(p.x * 66.0, p.y * 20.0 - t * 235.0);
        float2 rc = floor(rg);
        float2 rf = fract(rg) - 0.5;
        float2 ro = (float2(hash21(rc + 2.1), hash21(rc + 6.7)) - 0.5) * float2(0.5, 0.2);
        float rd = length((rf - ro) * float2(1.5, 0.30));
        float iron = step(0.966, hash21(rc)) * smoothstep(0.15, 0.02, rd);
        col += float3(0.92, 0.86, 0.78) * iron * 0.55 * uPhenomena.z;
    }
    // 玻璃雨：蓝色斜向玻璃雨丝与碎片高光（程序化，无纹理）
    if (uGlassRain > 0.01) {
        float2 gr = float2(p.x * 84.0 + p.y * 8.0, p.y * 24.0 - t * 300.0);
        float2 gc = floor(gr);
        float2 gf = fract(gr) - 0.5;
        float2 go = (float2(hash21(gc + 1.3), hash21(gc + 5.1)) - 0.5) * float2(0.5, 0.22);
        float2 gq = (gf - go) * float2(1.7, 0.22);
        float gd = length(gq);
        float shard = step(0.958, hash21(gc + 9.7)) * smoothstep(0.14, 0.02, gd);
        float glint = pow(1.0 - clamp(gd / 0.22, 0.0, 1.0), 3.0) * step(0.88, hash21(gc + 3.3));
        col += float3(0.58, 0.84, 1.0) * (shard * 0.48 + glint * 0.22) * uGlassRain;
    }
    if (uPhenomena2.x > 0.01) {
        float lf = lightningFlash(uv, t, 5.1);
        col += float3(0.86, 0.92, 1.0) * lf * (0.58 + 0.42 * gasField) * 0.86 * uPhenomena2.x;
        col += float3(0.93, 0.97, 1.0) * lightningBolt(uv, t, 5.1) * 1.0 * uPhenomena2.x;
    }
    col = mix(col, uSkyLow * 0.45, smoothstep(0.88, 1.0, uv.y) * 0.5);
    col *= mix(0.62, 1.0, smoothstep(0.0, 0.62, uv.x)) * mix(0.78, 1.0, smoothstep(0.0, 0.14, uv.y));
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
    float coronaNoise = 0.55 + 0.45 * sin(ang * 9.0 + t * 1.4) * sin(ang * 4.0 - t * 0.8);
    float corona = exp(-max(r - discR, 0.0) * 7.5) * (0.55 + 0.45 * coronaNoise);
    col += float3(1.0, 0.72, 0.38) * corona * 0.55;
    col += float3(1.0, 0.92, 0.76) * exp(-max(r - discR, 0.0) * 26.0) * 0.65;
    // ???????????????????
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float pa = -2.35 + fi * 1.55 + 0.24 * sin(t * 1.8 + fi * 1.7);
        float da = abs(atan(sin(ang - pa), cos(ang - pa)));
        float arcRadius = discR + 0.030 + 0.018 * sin(fi * 2.1 + t * 1.1);
        float arch = exp(-abs(r - arcRadius) * 72.0) * (1.0 - smoothstep(0.08, 0.25, da));
        float foot = exp(-abs(da) * 26.0) * smoothstep(discR + 0.005, discR + 0.055, r) * (1.0 - smoothstep(0.07, 0.14, da));
        col += float3(1.0, 0.42, 0.16) * arch * 0.78 * (0.55 + 0.75 * uPhenomena5.w);
        col += float3(1.0, 0.68, 0.30) * foot * 0.26;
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
uniform float uCloudVeil;
uniform float uSnowHeavy;
uniform float uSuppressPrecip;
uniform float4 uPhenomena3;
uniform float uVeilMode;
uniform float3 uColor;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    if (uDust <= 0.01 && uCloudVeil <= 0.01) {
        return half4(0.0);
    }
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float2 p = float2(uv.x * aspect, uv.y);
    float t = iPhase;
    float alpha = 0.0;
    // 前景云层（2D 深度切割近似小米 cloud through text）：两层 vnoise 构成云团，移动切割面决定哪些云在前景；
    // 仅在 uCloudVeil>0 时执行，无全屏 fBm/贴图采样，云团经过温度文字上方但保持白字可读。
    if (uCloudVeil > 0.01) {
        float w1 = vnoise(float2(p.x * 1.10 + t * 0.045, p.y * 2.00 + 0.4));
        float w2 = vnoise(float2(p.x * 2.35 - t * 0.070, p.y * 3.90 + 1.1));
        float cloudField = w1 * 0.68 + w2 * 0.32;
        float cut = 0.48 + 0.10 * sin(t * 2.1);
        float density = smoothstep(cut, cut + 0.24, cloudField);
        float rim = smoothstep(cut + 0.16, cut + 0.32, cloudField) * (1.0 - smoothstep(cut + 0.32, cut + 0.46, cloudField));
        float band = smoothstep(0.04, 0.38, uv.y) * (1.0 - smoothstep(0.88, 0.99, uv.y));
        alpha += uCloudVeil * band * (density * (0.30 + 0.14 * density) + rim * 0.08);
    }
    if (uDust > 0.01) {
        if (uVeilMode > 0.5 && uVeilMode < 1.5) {
            // 雨：薄雾 + 玻璃水珠（单层噪声，避免全屏 4×fbm）
            float mist = vnoise(float2(p.x * 1.6 + t * 0.05, p.y * 2.4 + t * 0.02));
            float lower = smoothstep(0.16, 0.78, uv.y);
            alpha += uDust * (0.06 + 0.22 * smoothstep(0.35, 0.82, mist) * lower);
            float2 dg = float2(p.x * 12.0, p.y * 18.0);
            float2 dc = floor(dg);
            float2 df = fract(dg) - 0.5;
            float2 doff = (float2(hash21(dc + 2.3), hash21(dc + 5.9)) - 0.5) * 0.6;
            float dd = length(df - doff);
            alpha += uDust * smoothstep(0.16, 0.05, dd) * 0.20;
            alpha += uDust * smoothstep(0.09, 0.0, dd) * 0.12;
        } else if (uVeilMode > 1.5) {
            // 雪：薄雾 + 边角结霜 + 前景 2 层近景雪（覆盖文字）
            float mist = vnoise(float2(p.x * 1.8 + t * 0.04, p.y * 2.8 - t * 0.01));
            float lower = smoothstep(0.10, 0.82, uv.y);
            alpha += uDust * (0.08 + 0.26 * smoothstep(0.32, 0.82, mist) * lower);
            float frostN = vnoise(p * float2(5.0, 8.0) + float2(0.0, t * 0.03));
            float edge = smoothstep(0.22, 0.0, uv.y) + smoothstep(0.84, 1.0, uv.y);
            alpha += uDust * smoothstep(0.55, 0.88, frostN) * edge * 0.30 * max(uPhenomena3.x, 0.35);
            alpha += snowField(p, t, uSnowHeavy, 1.0) * 0.92 * (1.0 - uSuppressPrecip);
        } else {
            // 尘暴/硫酸霾/热辉/冷雾等既有雾团（非地球降水路径保持不变）
            float flow = t * 2.2;
            float2 q = p * float2(1.5, 2.8);
            float w = fbm(q * 0.7 + float2(flow * 0.4, 0.0));
            float n = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.3);
            float n2 = fbm(q * 2.6 + float2(flow * 1.6, 1.2));
            float cloud = smoothstep(0.30, 0.66, n * 0.8 + n2 * 0.28);
            float lower = smoothstep(0.10, 0.46, uv.y);
            float streak = pow(vnoise(float2(p.x * 3.2 - t * 8.0, p.y * 20.0 + t * 2.0)), 5.0);
            float2 qNear = p * float2(2.4, 3.6);
            float nearN = fbm(qNear + float2(flow * 1.4, 0.0) + float2(w, -w) * 1.1);
            float nearCloud = smoothstep(0.36, 0.72, nearN);
            float nearLower = smoothstep(0.18, 0.62, uv.y);
            alpha += uDust * (0.18 + 0.64 * cloud * lower + 0.34 * streak * smoothstep(0.24, 0.50, uv.y));
            alpha += uDust * (0.10 + 0.36 * nearCloud * nearLower);
        }
    }
    alpha = clamp(alpha, 0.0, 0.86);
    return half4(uColor * alpha, alpha);
}
"""
