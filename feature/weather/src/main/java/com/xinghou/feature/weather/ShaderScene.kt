package com.xinghou.feature.weather

import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ShaderBrush
import com.xinghou.core.designsystem.theme.HeroPalette
import com.xinghou.core.designsystem.theme.heroPalette
import com.xinghou.core.model.CelestialBody
import com.xinghou.core.model.SceneKind

/**
 * 写实风格 Hero 场景：Android 13（API 33）及以上使用 AGSL RuntimeShader 渲染
 * 多层 fBm 噪声云/尘/日面/气态条带与光照；低版本自动回退到 LegacyHeroScene。
 */
@Composable
fun HeroScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    when (body.scene.kind) {
        SceneKind.SUN_PHOTOSPHERE -> SunShaderScene(body, phase, modifier)
        SceneKind.JUPITER_BANDS, SceneKind.SATURN_RINGS, SceneKind.URANUS_BANDS,
        SceneKind.NEPTUNE_BANDS, SceneKind.EXO_HOT_JUPITER, SceneKind.EXO_SUB_NEPTUNE ->
            PlanetShaderScene(body, phase, modifier)
        else -> SkyShaderScene(body, palette, phase, modifier)
    }
}

@Composable
fun WeatherVeil(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier = Modifier,
) {
    val palette = remember(body.condition, body.scene) { heroPalette(body) }
    if (palette.dustLevel <= 0f) return
    if (Build.VERSION.SDK_INT < 33) {
        LegacyWeatherVeil(body = body, phase = phase, modifier = modifier)
        return
    }
    val shader = remember { runCatching { RuntimeShader(VEIL_AGSL) }.getOrNull() }
    if (shader == null) {
        LegacyWeatherVeil(body = body, phase = phase, modifier = modifier)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val dust = palette.dustLevel
    val veil = Color(0xFFC58C52)
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iPhase", phase)
        shader.setFloatUniform("uDust", dust)
        shader.setFloatUniform("uColor", veil.red, veil.green, veil.blue)
        drawRect(brush = brush)
    }
}

@Composable
private fun SkyShaderScene(
    body: CelestialBody,
    palette: HeroPalette,
    phase: Float,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT < 33) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val shader = remember { runCatching { RuntimeShader(SKY_AGSL) }.getOrNull() }
    if (shader == null) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val cond = body.condition
    val kind = body.scene.kind
    val mode: Float
    val cloud: Float
    val precip: Float
    val cloudColor: Color
    val sunColor: Color
    val sunPos: Offset
    when (kind) {
        SceneKind.MARS_TWILIGHT -> {
            mode = 0f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFD2A066); sunColor = Color(0xFFF4C98E); sunPos = Offset(0.80f, 0.26f)
        }
        SceneKind.EARTH_NIGHT_CLOUD -> {
            mode = 1f
            cloud = if (cond == "晴" || cond.startsWith("晴 ")) 0.32f else 0.72f
            precip = when {
                cond.contains("雨") || cond.contains("雷") -> 1f
                cond.contains("雪") -> 2f
                else -> 0f
            }
            cloudColor = if (precip > 1.5f) Color(0xFFC4D0E8) else Color(0xFF7C8DB8)
            sunColor = Color(0xFFB7C6E2); sunPos = Offset(0.78f, 0.16f)
        }
        SceneKind.VENUS_CLOUD -> {
            mode = 2f; cloud = 0.85f; precip = 0f
            cloudColor = Color(0xFFE8B368); sunColor = Color(0xFFF2D6A0); sunPos = Offset(0.68f, 0.16f)
        }
        SceneKind.MOON_NIGHT -> {
            mode = 3f; cloud = 0f; precip = 0f
            cloudColor = Color.White; sunColor = Color(0xFFFFF5E0); sunPos = Offset(0.82f, 0.26f)
        }
        SceneKind.PLUTO_ICE -> {
            mode = 4f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFB9D8F0); sunColor = Color(0xFFF8D692); sunPos = Offset(0.80f, 0.22f)
        }
        SceneKind.DEEP_SEA -> {
            mode = 5f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFF8FC4E8); sunColor = Color(0xFF8FC4E8); sunPos = Offset(0.5f, 0.0f)
        }
        SceneKind.MERCURY_SOLAR -> {
            mode = 6f; cloud = 0f; precip = 0f
            cloudColor = Color(0xFFFFF1D0); sunColor = Color(0xFFFFF5E0); sunPos = Offset(0.72f, 0.28f)
        }
        SceneKind.EXO_ROCKY -> {
            mode = 7f; cloud = 0.35f; precip = 0f
            cloudColor = palette.accentStart; sunColor = Color(0xFFF0965E); sunPos = Offset(0.16f, 0.30f)
        }
        else -> {
            mode = 3f; cloud = 0f; precip = 0f
            cloudColor = Color.White; sunColor = Color.White; sunPos = Offset(0.8f, 0.25f)
        }
    }
    val top = palette.top
    val mid = palette.mid
    val bottom = palette.bottom
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iPhase", phase)
        shader.setFloatUniform("uMode", mode)
        shader.setFloatUniform("uDust", palette.dustLevel)
        shader.setFloatUniform("uCloud", cloud)
        shader.setFloatUniform("uPrecip", precip)
        shader.setFloatUniform("uTop", top.red, top.green, top.blue)
        shader.setFloatUniform("uMid", mid.red, mid.green, mid.blue)
        shader.setFloatUniform("uBot", bottom.red, bottom.green, bottom.blue)
        shader.setFloatUniform("uCloudColor", cloudColor.red, cloudColor.green, cloudColor.blue)
        shader.setFloatUniform("uSunColor", sunColor.red, sunColor.green, sunColor.blue)
        shader.setFloatUniform("uSunPos", sunPos.x, sunPos.y)
        drawRect(brush = brush)
    }
}

@Composable
private fun PlanetShaderScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT < 33) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val shader = remember { runCatching { RuntimeShader(PLANET_AGSL) }.getOrNull() }
    if (shader == null) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    val style = when (body.scene.kind) {
        SceneKind.JUPITER_BANDS -> 0f
        SceneKind.SATURN_RINGS -> 1f
        SceneKind.URANUS_BANDS -> 2f
        SceneKind.NEPTUNE_BANDS -> 3f
        SceneKind.EXO_HOT_JUPITER -> 4f
        SceneKind.EXO_SUB_NEPTUNE -> 5f
        else -> 0f
    }
    val scene = body.scene
    val c1 = Color(scene.accentStartColor)
    val c2 = Color(scene.accentMidColor)
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iPhase", phase)
        shader.setFloatUniform("uStyle", style)
        shader.setFloatUniform("uC1", c1.red, c1.green, c1.blue)
        shader.setFloatUniform("uC2", c2.red, c2.green, c2.blue)
        drawRect(brush = brush)
    }
}

@Composable
private fun SunShaderScene(
    body: CelestialBody,
    phase: Float,
    modifier: Modifier,
) {
    if (Build.VERSION.SDK_INT < 33) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val shader = remember { runCatching { RuntimeShader(SUN_AGSL) }.getOrNull() }
    if (shader == null) {
        LegacyHeroScene(body = body, phase = phase, modifier = modifier)
        return
    }
    val brush = remember(shader) { ShaderBrush(shader) }
    Canvas(modifier = modifier.fillMaxSize()) {
        shader.setFloatUniform("iResolution", size.width, size.height)
        shader.setFloatUniform("iPhase", phase)
        drawRect(brush = brush)
    }
}

private val NOISE_COMMON = """
float hash21(float2 p) {
    p = fract(p * float2(123.34, 345.45));
    p += dot(p, p + 34.345);
    return fract(p.x * p.y);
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
    for (int i = 0; i < 5; i++) {
        total += vnoise(p) * amp;
        p = warp(p);
        amp *= 0.5;
    }
    return total;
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
"""

private val SKY_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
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
        float flow = t * 2.4;
        float2 q = p * float2(1.7, 2.5);
        float w = fbm(q * 0.7 + float2(flow * 0.35, 0.0));
        float n1 = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.4);
        float n2 = fbm(q * 2.6 + float2(flow * 1.7, 1.7));
        float billow = smoothstep(0.34 - 0.16 * uDust, 0.78, n1 * 0.82 + n2 * 0.24);
        float band = smoothstep(0.24, 0.62, uv.y) * (1.0 - smoothstep(0.82, 1.0, uv.y));
        float shade = clamp(0.55 + 1.8 * (n1 - 0.5), 0.25, 1.0);
        col = mix(col, uCloudColor * shade, band * (0.10 + 0.50 * uDust) * billow);
        float streaks = pow(vnoise(float2(p.x * 3.4 - t * 8.0, p.y * 24.0 + t * 1.5)), 6.0);
        col += uCloudColor * streaks * 0.30 * uDust * smoothstep(0.34, 0.66, uv.y);
        float hline = 0.73 + 0.028 * sin(uv.x * 4.2 + 0.6);
        col = mix(col, uBot * 0.55, smoothstep(hline, hline + 0.15, uv.y));
    } else if (uMode < 1.5) {
        // 地球夜间云层 + 月光 + 雨雪
        col += float3(0.80, 0.88, 1.0) * starfield(p * 150.0, t, 0.988) * 0.9 * (1.0 - smoothstep(0.4, 0.85, uv.y));
        float2 md = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float md2 = length(md);
        col += uSunColor * exp(-md2 * 4.2) * 0.34;
        col = mix(col, uSunColor, smoothstep(0.055, 0.02, md2) * 0.30);
        float flow = t * 1.8;
        float2 q = p * float2(1.6, 2.3);
        float c1 = fbm(q + float2(flow, 0.0));
        float c2 = fbm(q * 2.5 + float2(flow * 1.6, 0.8));
        float cov = smoothstep(0.54 - 0.16 * uCloud, 0.80, c1 * 0.76 + c2 * 0.32);
        float shade = clamp((c1 - fbm(q + float2(flow - 0.07, 0.06))) * 5.5 + 0.55, 0.18, 1.0);
        float3 cc = mix(uCloudColor * 0.42, uCloudColor * 1.22, shade);
        col = mix(col, cc, cov * (0.20 + 0.52 * uCloud));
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
    } else if (uMode < 2.5) {
        // 金星：硫酸云带缓慢翻转
        float flow = t * 1.1;
        float2 q = p * float2(1.2, 2.0);
        float w = fbm(q * 0.8 + float2(flow * 0.3, 0.0));
        float n = fbm(q + float2(flow, 0.0) + float2(w, -w) * 1.6);
        float n2 = fbm(q * 2.5 + float2(flow * 1.4, 2.0));
        float swirl = smoothstep(0.28, 0.86, n + n2 * 0.24);
        float bandMask = smoothstep(0.06, 0.42, uv.y) * (1.0 - smoothstep(0.74, 0.98, uv.y));
        col = mix(col, uCloudColor, 0.12 + 0.55 * swirl * bandMask);
        col = mix(col, uBot, smoothstep(0.74, 0.98, uv.y) * 0.75);
    } else if (uMode < 3.5) {
        // 月球：星野 + 地平线
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.986) * 0.95 * (1.0 - smoothstep(0.45, 0.82, uv.y));
        float hline = 0.73 + 0.024 * sin(uv.x * 5.0 + 1.3);
        float groundNoise = fbm(p * float2(4.5, 7.0));
        float3 ground = uBot * (0.82 + 0.30 * groundNoise);
        col = mix(col, ground, smoothstep(hline, hline + 0.085, uv.y));
        col += float3(0.55, 0.62, 0.78) * exp(-abs(uv.y - hline) * 90.0) * 0.25;
    } else if (uMode < 4.5) {
        // 冥王星：稀疏星野 + 微光 + 冰面
        col += float3(0.85, 0.92, 1.0) * starfield(p * 160.0, t, 0.992) * 0.9 * (1.0 - smoothstep(0.4, 0.8, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        col += uSunColor * exp(-d * 14.0) * 0.5;
        float hline = 0.74 + 0.02 * sin(uv.x * 4.5 + 0.5);
        col = mix(col, uBot, smoothstep(hline, hline + 0.10, uv.y));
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
        col += uCloudColor * snow * step(0.70, seed) * (0.07 + 0.13 * drift);
        float sparkle = smoothstep(0.075, 0.0, dist) * step(0.992, seed);
        col += float3(0.30, 0.72, 0.80) * sparkle * (0.30 + 0.30 * sin(t * 2.0 + seed * 18.0));
        float haze = fbm(float2(p.x * 1.6 + t * 0.04, p.y * 2.4));
        col += uCloudColor * haze * 0.025;
        col *= mix(0.70, 1.0, smoothstep(0.0, 0.45, uv.y));
        col *= mix(0.65, 1.0, smoothstep(1.0, 0.52, uv.y));
    } else if (uMode < 6.5) {
        // 水星：强日 + 星野 + 暗地平线
        col += float3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.993) * 0.8 * (1.0 - smoothstep(0.45, 0.82, uv.y));
        float2 sd = float2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float d = length(sd);
        float pulse = 0.92 + 0.08 * sin(t * 6.2832);
        col += uSunColor * exp(-d * 5.0) * 0.65 * pulse;
        col = mix(col, uSunColor, smoothstep(0.16 * pulse, 0.09 * pulse, d));
        float hline = 0.75 + 0.02 * sin(uv.x * 4.8 + 2.1);
        col = mix(col, uBot * 0.75, smoothstep(hline, hline + 0.075, uv.y));
    } else {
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
    }
    col *= mix(0.70, 1.0, smoothstep(0.0, 0.62, uv.x));
    col *= mix(0.80, 1.0, smoothstep(0.0, 0.10, uv.y));
    return half4(col, 1.0);
}
"""

private val PLANET_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uStyle;
uniform float3 uC1;
uniform float3 uC2;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float t = iPhase;
    float3 col = float3(0.018, 0.024, 0.058);

    col += float3(0.85, 0.9, 1.0) * starfield(float2(uv.x * aspect, uv.y) * 150.0, t, 0.988) * 0.9;

    float2 center = float2(0.78 + 0.012 * sin(t * 6.2832), 0.54);
    float R = 0.46;
    float2 d = float2((uv.x - center.x) * aspect, uv.y - center.y) / R;
    float r = length(d);

    if (r < 1.0) {
        float z = sqrt(max(0.0, 1.0 - r * r));
        float3 n = float3(d.x, d.y, z);
        float lat = asin(clamp(n.y, -1.0, 1.0));
        float lon = atan(n.x, z) + t * 0.35;
        float bands = 0.0;
        if (uStyle < 0.5) {
            float turb = fbm(float2(lon * 1.8, lat * 5.0)) * 0.8 + fbm(float2(lon * 4.0 + 3.0, lat * 12.0)) * 0.3;
            bands = 0.5 + 0.5 * sin(lat * 11.0 + turb * 3.2);
        } else if (uStyle < 1.5) {
            float turb = fbm(float2(lon * 1.4, lat * 6.0)) * 0.6;
            bands = 0.5 + 0.5 * sin(lat * 16.0 + turb * 2.0);
        } else if (uStyle < 2.5) {
            bands = 0.5 + 0.5 * sin(lat * 7.0 + fbm(float2(lon, lat * 3.0)) * 0.8);
        } else if (uStyle < 3.5) {
            float turb = fbm(float2(lon * 1.5, lat * 7.0)) * 0.8;
            bands = 0.5 + 0.5 * sin(lat * 9.0 + turb * 2.5);
        } else if (uStyle < 4.5) {
            float turb = fbm(float2(lon * 2.2, lat * 6.0 + t * 0.7));
            bands = 0.5 + 0.5 * sin(lat * 9.0 + turb * 3.5);
        } else {
            bands = 0.35 + 0.25 * fbm(float2(lon * 1.3, lat * 5.0));
        }
        float3 base = mix(uC2 * 0.55, uC1, bands);
        float3 L = normalize(float3(-0.45, -0.35, 0.82));
        float diff = clamp(dot(n, L), 0.0, 1.0);
        float3 lit = base * (0.26 + 0.86 * diff);
        if (uStyle > 3.5) {
            float glow = pow(1.0 - z, 2.2);
            lit += mix(uC1, uC2, 0.5) * glow * (uStyle > 4.5 ? 0.55 : 0.65);
        } else {
            lit += uC1 * pow(1.0 - z, 3.2) * 0.32;
        }
        if (uStyle < 0.5) {
            float2 sp = float2(d.x - 0.28, d.y - 0.22);
            float spot = smoothstep(0.17, 0.05, length(float2(sp.x, sp.y * 1.7)));
            lit = mix(lit, float3(0.78, 0.34, 0.22), spot * 0.72);
        }
        if (uStyle > 2.5 && uStyle < 3.5) {
            float2 sp = float2(d.x + 0.25, d.y - 0.12);
            float spot = smoothstep(0.16, 0.04, length(float2(sp.x, sp.y * 1.8)));
            lit *= mix(1.0, 0.4, spot);
        }
        col = lit;
    } else if (uStyle < 1.5 || uStyle > 3.5) {
        float halo = exp(-(r - 1.0) * 22.0) * (uStyle > 4.5 ? 0.55 : 0.30);
        col += uC1 * halo;
    }

    if (uStyle > 0.5 && uStyle < 1.5) {
        float2 rd = float2((uv.x - center.x) * aspect, uv.y - center.y) / R;
        float tilt = -0.42;
        float2 rr = float2(rd.x * cos(tilt) - rd.y * sin(tilt), (rd.x * sin(tilt) + rd.y * cos(tilt)) * 3.2);
        float rl = length(rr);
        if (rl > 1.15 && rl < 1.95) {
            float ringBand = 0.5 + 0.5 * sin((rl - 1.15) * 28.0);
            float alpha = smoothstep(1.15, 1.25, rl) * (1.0 - smoothstep(1.80, 1.95, rl)) * (0.22 + 0.34 * ringBand);
            if (r >= 1.0 || rd.y > 0.15) {
                col = mix(col, uC2, alpha);
            }
        }
    }
    if (uStyle > 1.5 && uStyle < 2.5) {
        float2 rd = float2((uv.x - center.x) * aspect, uv.y - center.y) / R;
        float ring = smoothstep(0.035, 0.0, abs(length(float2(rd.x, rd.y * 7.0)) - 1.55));
        col = mix(col, uC2, ring * 0.35);
    }
    col *= mix(0.60, 1.0, smoothstep(0.0, 0.62, uv.x));
    col *= mix(0.78, 1.0, smoothstep(0.0, 0.10, uv.y));
    return half4(col, 1.0);
}
"""

private val SUN_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
$NOISE_COMMON
half4 main(float2 fragCoord) {
    float aspect = iResolution.x / iResolution.y;
    float2 uv = fragCoord / iResolution;
    float t = iPhase;
    float3 col = float3(0.075, 0.032, 0.012);
    float2 sun = float2(0.76, 0.34);
    float2 d = float2((uv.x - sun.x) * aspect, uv.y - sun.y);
    float dist = length(d);
    col += float3(1.0, 0.60, 0.20) * exp(-dist * 3.6) * 0.55;
    col += float3(1.0, 0.78, 0.45) * exp(-dist * 9.0) * 0.45;
    float R = 0.24;
    if (dist < R) {
        float r = dist / R;
        float2 q = d / R * 3.2;
        float flow = t * 0.9;
        float g1 = fbm(q + float2(flow, 0.0));
        float g2 = fbm(q * 2.3 + float2(-flow * 1.2, 1.5));
        float gran = g1 * 0.65 + g2 * 0.35;
        float3 base = mix(float3(0.72, 0.26, 0.05), float3(1.0, 0.86, 0.52), smoothstep(0.34, 0.72, gran));
        float limb = pow(1.0 - r, 0.55);
        col = base * (0.52 + 0.78 * limb);
    } else {
        float ang = atan(d.y, d.x);
        float rays = pow(max(0.0, sin(ang * 14.0 + t * 6.2832 + sin(ang * 5.0))), 6.0);
        col += float3(1.0, 0.60, 0.25) * rays * exp(-(dist - R) * 6.0) * 0.35;
    }
    col = mix(col, float3(0.05, 0.03, 0.02), smoothstep(0.80, 0.98, uv.y));
    col *= mix(0.68, 1.0, smoothstep(0.0, 0.62, uv.x));
    col *= mix(0.80, 1.0, smoothstep(0.0, 0.10, uv.y));
    return half4(col, 1.0);
}
"""

private val VEIL_AGSL = """
uniform float2 iResolution;
uniform float iPhase;
uniform float uDust;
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
    float alpha = uDust * (0.11 + 0.42 * cloud * lower + 0.22 * streak * smoothstep(0.26, 0.52, uv.y));
    alpha = clamp(alpha, 0.0, 0.55);
    return half4(uColor * alpha, alpha);
}
"""
