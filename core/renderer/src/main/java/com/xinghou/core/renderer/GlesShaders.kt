package com.xinghou.core.renderer

/** GLSL ES 3.00 场景着色器：透射率 LUT 采样 + 体积云 + 地形/山脊 + 气雾 + 星空/太阳 + 4×4 有序抖动。 */
internal object GlesShaders {
    const val VERTEX_SKY: String = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val FRAGMENT_SKY: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform vec2 uResolution;
uniform float uPhase;
uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBottom;
uniform vec3 uSunColor;
uniform vec3 uHazeColor;
uniform vec2 uSunPos;
uniform vec2 uMoonPos;
uniform vec3 uLightDir;
uniform float uExposure;
uniform float uSpin;
uniform vec4 uPhenomena;
uniform vec4 uPhenomena2;
uniform vec4 uPhenomena3;
uniform vec4 uPhenomena4;
uniform vec4 uPhenomena5;
uniform vec4 uPhenomena6;
uniform float uDeepSeaSnow;
uniform float uDeckStyle;
uniform float uHazeLayers;
uniform float uDaylight;
uniform float uMoonPhase;
uniform float uEarthshine;
uniform float uTwilight;
uniform float uStarIntensity;
uniform float uHazeDensity;
uniform float uDust;
uniform float uMode;
uniform float uDetail;
uniform float uFogDensity;
uniform float uFogMie;
uniform float uFogDrift;
uniform sampler2D uTransmittanceLut;
uniform highp sampler3D uCloudNoise;
uniform highp sampler3D uCloudDetail;
uniform float uCloudType;
uniform float uCloudCoverage;
uniform float uCloudDensity;
uniform float uCloudAltitude;
uniform float uCloudThickness;
uniform float uCloudSteps;
uniform float uCloudShadowSteps;
uniform float uCloudWind;
uniform float uCloudCut;
uniform float uHorizonY;
uniform float uGlassRain;
uniform vec3 uCloudColor;
out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float tNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float tFbm(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    for (int i = 0; i < 4; i++) {
        v += tNoise(p) * amp;
        p = p * 2.03 + vec2(17.1, 3.7);
        amp *= 0.5;
    }
    return v;
}

vec2 tWarp(vec2 p) {
    return p + vec2(tNoise(p + vec2(1.7, 9.2)), tNoise(p + vec2(8.3, 2.8))) - 0.5;
}

float starfield(vec2 p, float t, float thresh) {
    vec2 cell = floor(p);
    vec2 f = fract(p) - 0.5;
    float h = hash21(cell);
    float on = step(thresh, h);
    float tw = 0.6 + 0.4 * sin(t * 6.2832 + h * 37.0);
    float d = smoothstep(0.36, 0.0, length(f));
    return on * tw * d;
}

vec3 transmittance(float cosZenith, float altitude01) {
    vec2 uv = vec2(clamp(cosZenith * 0.5 + 0.5, 0.0, 1.0), clamp(altitude01, 0.0, 1.0));
    return texture(uTransmittanceLut, uv).rgb;
}

float dither(vec2 fragCoord) {
    vec2 p = mod(floor(fragCoord), 4.0);
    return (mod(p.x * 2.0 + p.y * 3.0, 4.0) + 0.5) / 4.0 - 0.5;
}

// 与 AGSL lightningFlash 同式：6 秒槽位离散击穿 + 局部云内 3 次指数衰减脉冲，不做全屏亮带。
float lightningFlashG(vec2 uvTop, float phase, float seed) {
    float sec = phase * 26.0;
    float slotPos = sec / 6.0 + seed;
    float slot = floor(slotPos);
    float local = fract(slotPos) * 6.0;
    float strikeOn = step(hash21(vec2(slot, seed + 1.7)), 0.38);
    float p1 = exp(-abs(local - 0.18) * 30.0);
    float p2 = exp(-abs(local - 0.50) * 38.0) * 0.70;
    float p3 = exp(-abs(local - 0.84) * 48.0) * 0.42;
    float env = (p1 + p2 + p3) * strikeOn;
    vec2 c = vec2(0.26 + 0.48 * hash21(vec2(slot, 3.1)), 0.26 + 0.24 * hash21(vec2(slot, 7.7)));
    vec2 d = vec2((uvTop.x - c.x) * 1.15, uvTop.y - c.y);
    float r2 = 0.04 + 0.02 * hash21(vec2(slot, 9.4));
    return env * exp(-dot(d, d) / r2);
}

float boltSegDistG(vec2 p, vec2 a, vec2 b) {
    vec2 pa = p - a;
    vec2 ba = b - a;
    float h = clamp(dot(pa, ba) / max(dot(ba, ba), 0.0001), 0.0, 1.0);
    return length(pa - ba * h);
}

float lightningBoltG(vec2 uvTop, float phase, float seed) {
    float sec = phase * 26.0;
    float slotPos = sec / 6.0 + seed;
    float slot = floor(slotPos);
    float local = fract(slotPos) * 6.0;
    if (step(hash21(vec2(slot, seed + 1.7)), 0.38) < 0.5) return 0.0;
    float boltEnv = exp(-abs(local - 0.18) * 55.0) + exp(-abs(local - 0.50) * 65.0) * 0.55;
    if (boltEnv < 0.015) return 0.0;
    vec2 c = vec2(0.26 + 0.48 * hash21(vec2(slot, 3.1)), 0.26 + 0.24 * hash21(vec2(slot, 7.7)));
    float len = 0.16 + 0.12 * hash21(vec2(slot, 11.3));
    float dir = hash21(vec2(slot, 13.9)) > 0.5 ? 1.0 : -1.0;
    vec2 p0 = c;
    vec2 p1 = c + vec2((hash21(vec2(slot, 17.1)) - 0.5) * 0.10, len * 0.34 * dir);
    vec2 p2 = p1 + vec2((hash21(vec2(slot, 19.3)) - 0.5) * 0.09, len * 0.32 * dir);
    vec2 p3 = p2 + vec2((hash21(vec2(slot, 23.7)) - 0.5) * 0.08, len * 0.34 * dir);
    vec2 f1 = p1 + vec2((hash21(vec2(slot, 29.1)) - 0.5) * 0.11, len * 0.30 * dir);
    vec2 f2 = f1 + vec2((hash21(vec2(slot, 31.7)) - 0.5) * 0.09, len * 0.26 * dir);
    vec2 g1 = p2 + vec2((hash21(vec2(slot, 37.3)) - 0.5) * 0.09, len * 0.22 * dir);
    float d = boltSegDistG(uvTop, p0, p1);
    d = min(d, boltSegDistG(uvTop, p1, p2));
    d = min(d, boltSegDistG(uvTop, p2, p3));
    d = min(d, boltSegDistG(uvTop, p1, f1));
    d = min(d, boltSegDistG(uvTop, f1, f2));
    d = min(d, boltSegDistG(uvTop, p2, g1));
    float core = 1.0 - smoothstep(0.0002, 0.0022, d);
    float glow = 1.0 - smoothstep(0.0, 0.018, d);
    return (core * 0.95 + glow * 0.32) * boltEnv;
}

${CloudShader.GLSL}
${PrecipShader.GLSL}

${FogShader.GLSL}

${SunShader.GLSL}

${DeepSpaceShader.GLSL}

void main() {
    vec2 uv = clamp(vUv, 0.0, 1.0);
    float y = 1.0 - uv.y;
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    if (uMode > 2.5 && uMode < 3.5) {
        vec3 sunCol = sunPhotosphere(uv, aspect, uPhase);
        sunCol += dither(gl_FragCoord.xy) / 255.0;
        fragColor = vec4(clamp(sunCol, 0.0, 1.0), 1.0);
        return;
    }
    if (uMode > 3.5) {
        // 深空/深海专属模式（黑洞/超新星/磁星/银河/超深渊），与 AGSL 同构图
        vec3 dsCol = deepSpaceScene(vec2(uv.x, y), aspect, uPhase, uMode);
        dsCol *= uExposure;
        dsCol += dither(gl_FragCoord.xy) / 255.0;
        fragColor = vec4(clamp(dsCol, 0.0, 1.0), 1.0);
        return;
    }
    vec3 col = y < 0.52 ? mix(uTop, uMid, y / 0.52) : mix(uMid, uBottom, (y - 0.52) / 0.48);

    float atmosphere = uMode < 0.5 ? 1.0 : 0.0;
    float elev = mix(-0.08, 1.15, 1.0 - y);
    vec3 trans = transmittance(sin(elev), 0.02);
    float scatter = clamp(1.0 - trans.g, 0.0, 1.0);
    float horizon = pow(1.0 - clamp(y, 0.0, 1.0), 2.4);
    float sunSide = exp(-abs((uv.x - uSunPos.x) * aspect) * 2.4);

    // 大气模式：透射率调制 + 前向散射地平辉光 + 空气透视雾带
    col = mix(col, col * (0.82 + 0.24 * trans), atmosphere * 0.85);
    col += uHazeColor * scatter * horizon * atmosphere * (0.08 + 0.26 * uHazeDensity) * (0.45 + 0.55 * sunSide);
    col = mix(col, uHazeColor, horizon * atmosphere * (0.05 + 0.16 * uHazeDensity) * (0.4 + 0.6 * sunSide));
    float hazeBand = smoothstep(0.34, 0.86, y) * (1.0 - smoothstep(0.92, 1.0, y));
    col = mix(col, uHazeColor, hazeBand * (0.04 + 0.22 * uDust) * atmosphere);

    // 太阳/月亮：日晕 + 光斑（收紧半径避免冲淡 Hero 文字对比度）
    vec2 sd = vec2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
    float sd2 = dot(sd, sd);
    float sunVis = mix(0.45, 1.0, uDaylight) * (1.0 - 0.55 * uDust);
    float halo = min(exp(-sd2 * 26.0) * 0.40 + exp(-sd2 * 7.0) * 0.11, 0.58);
    col += uSunColor * halo * sunVis * mix(0.35, 1.0, atmosphere);
    col = mix(col, uSunColor, smoothstep(0.0055, 0.0012, sd2) * sunVis * (1.0 - 0.5 * uDust) * 0.88);

    // 火星蓝调日落：太阳贴近地平线时细尘前向散射呈冷蓝
    if (uPhenomena.x > 0.01) {
        col += vec3(0.42, 0.60, 1.0) * exp(-sd2 * 18.0) * 0.38 * uPhenomena.x * atmosphere;
        col = mix(col, vec3(0.70, 0.84, 1.0), smoothstep(0.020, 0.004, sd2) * 0.52 * uPhenomena.x * atmosphere);
    }
    // 雷暴闪电：局部云内多脉冲闪光（仅真实雷暴/金星云内放电条件；金星与 AGSL 一致只闪不画主干）
    if (uPhenomena2.x > 0.01) {
        vec2 uvTop = vec2(uv.x, 1.0 - uv.y);
        float sulfuricMask = step(0.5, uPhenomena2.y);
        float flashK = mix(0.95, 0.60, sulfuricMask);
        float boltK = 1.10 * (1.0 - sulfuricMask);
        float lf = lightningFlashG(uvTop, uPhase, 1.0);
        col += vec3(0.84, 0.91, 1.0) * lf * flashK * uPhenomena2.x;
        col += vec3(0.93, 0.97, 1.0) * lightningBoltG(uvTop, uPhase, 1.0) * boltK * uPhenomena2.x;
    }
    // 土星环 / 气态涡旋（大红斑 / 海王星暗斑 / 热斑）
    if (uMode > 1.5 && uMode < 2.5) {
        if (uDeckStyle == 1.0) {
            float ringDist = abs((y - 0.25) - 0.20 * (uv.x - 0.5) - 0.05);
            float ring = smoothstep(0.052, 0.0, ringDist) * (0.40 + 0.28 * sin(uv.x * 9.0));
            col += uSunColor * ring * 0.40 * smoothstep(0.0, 0.22, uv.x) * (1.0 - smoothstep(0.78, 1.0, uv.x));
        } else if (uDeckStyle == 0.0) {
            vec2 vp = vec2((uv.x - 0.62) * aspect, (y - 0.70) * 2.4);
            float vd = length(vp);
            float swirl = tFbm(vec2(atan(vp.y, vp.x) * 2.0 + uPhase * 0.6, vd * 5.0));
            col = mix(col, vec3(0.78, 0.36, 0.24), smoothstep(0.16, 0.04, vd) * (0.65 + 0.35 * swirl) * 0.55);
        } else if (uDeckStyle == 3.0) {
            vec2 vp = vec2((uv.x - 0.66) * aspect, (y - 0.68) * 2.2);
            col *= mix(1.0, 0.55, smoothstep(0.14, 0.04, length(vp)));
        } else if (uDeckStyle == 4.0 || uDeckStyle == 6.0) {
            vec2 vp = vec2((uv.x - 0.60) * aspect, (y - 0.68) * 2.4);
            float vd = length(vp);
            float swirl = tFbm(vec2(atan(vp.y, vp.x) * 2.0 - uPhase * 0.8, vd * 4.5));
            col = mix(col, uSunColor, smoothstep(0.13, 0.035, vd) * (0.36 + 0.26 * swirl));
        }
    }

    // 月盘：无大气场景按真实月相显示晨昏线与地照暗面
    if (uMode > 0.5 && uMode < 1.5) {
        vec2 md = vec2((uv.x - uMoonPos.x) * aspect, uv.y - uMoonPos.y);
        float mdist = length(md);
        float theta = uMoonPhase * 6.2831853;
        vec3 moonL = vec3(sin(theta), 0.0, cos(theta));
        vec2 mn = md / max(mdist, 0.0001);
        float nz = sqrt(max(1.0 - (mdist * mdist) / (0.032 * 0.032), 0.0));
        float moonLit = clamp(dot(vec3(mn * (mdist / 0.032), nz), moonL), 0.0, 1.0);
        float moonDisc = smoothstep(0.034, 0.030, mdist);
        col = mix(col, mix(vec3(0.035, 0.045, 0.075), vec3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, moonLit)), moonDisc);
    }

    // 霜花/雨滴屏幕贴附（地球天气）
    if (uPhenomena3.x > 0.01) {
        vec2 fg = vec2(uv.x * aspect, y) * 36.0;
        vec2 fc = floor(fg);
        vec2 ff = fract(fg) - 0.5;
        float fh = hash21(fc + 4.7);
        float edge = smoothstep(0.55, 1.0, y) + smoothstep(0.35, 0.0, min(uv.x, 1.0 - uv.x));
        float crystal = smoothstep(0.30, 0.0, length(ff - (vec2(hash21(fc + 1.1), hash21(fc + 8.3)) - 0.5) * 0.5)) * step(0.82, fh);
        col += vec3(0.86, 0.94, 1.0) * crystal * edge * 0.30 * uPhenomena3.x;
    }
    if (uPhenomena3.y > 0.01) {
        vec2 dg = vec2(uv.x * aspect, y) * 26.0;
        vec2 dc = floor(dg);
        vec2 df = fract(dg) - 0.5;
        float dh = hash21(dc + 3.3);
        vec2 doff = (vec2(hash21(dc + 1.9), hash21(dc + 6.1)) - 0.5) * 0.4;
        float drop = smoothstep(0.11, 0.03, length((df - doff) * vec2(1.0, 1.25))) * step(0.72, dh);
        col += vec3(0.72, 0.86, 1.0) * drop * 0.22 * uPhenomena3.y;
    }
    // 天体标志现象：金星超旋/硫酸云、火星尘暴分级、土卫六/土卫二/木卫一、冥王星心形冰原、水星钠尾、土星环缝/环影
    col *= 1.0 + 0.08 * uPhenomena4.w * smoothstep(0.55, 0.95, y) * (0.5 + 0.5 * sin(uv.x * 18.0 + uPhase * 4.0));
    col += vec3(0.98, 0.82, 0.52) * uPhenomena5.x * 0.10 * exp(-abs((uv.x - uSunPos.x) * aspect) * 1.4) * smoothstep(0.35, 0.9, y);
    col = mix(col, vec3(0.94, 0.96, 1.0), uPhenomena5.z * 0.14 * smoothstep(0.42, 0.05, length(vec2((uv.x - 0.62) * aspect, (y - 0.78) * 1.6))));
    col *= 1.0 - 0.18 * uPhenomena5.y * smoothstep(0.04, 0.0, abs(y - 0.35));
    col *= mix(1.0, 0.86, uPhenomena2.y * smoothstep(0.30, 0.70, y));
    col *= mix(1.0, 0.78, uPhenomena2.z * smoothstep(0.55, 0.95, y));
    col *= 1.0 + 0.10 * uPhenomena2.w * smoothstep(0.5, 0.9, y);
    col += vec3(0.78, 0.90, 1.0) * uPhenomena3.w * 0.12 * exp(-abs(uv.x - 0.5) * 18.0) * smoothstep(0.75, 0.35, y);
    col += vec3(1.0, 0.62, 0.18) * uPhenomena4.x * 0.10 * exp(-abs(uv.x - 0.34) * 24.0) * smoothstep(0.55, 0.25, y);
    col += vec3(0.55, 0.38, 0.18) * uPhenomena3.z * 0.10 * smoothstep(0.60, 0.72, y);
    col *= 0.88 + 0.12 * uDeepSeaSnow;
    col += vec3(0.36, 0.62, 0.95) * uPhenomena6.y * 0.10 * smoothstep(0.35, 0.85, y);
    col += vec3(0.55, 0.78, 1.0) * uPhenomena6.z * 0.10 * smoothstep(0.55, 0.20, y);
    col *= 1.0 + 0.08 * uPhenomena6.w * smoothstep(0.4, 0.9, y);
    col *= 1.0 + 0.10 * uPhenomena6.x * smoothstep(0.2, 0.8, uv.x);
    col *= 1.0 + 0.06 * uPhenomena4.z * smoothstep(0.25, 0.7, y);
    col += vec3(1.0, 0.72, 0.38) * 0.08 * uPhenomena5.w * smoothstep(0.55, 0.25, y);
    col *= 1.0 - 0.04 * uHazeLayers * smoothstep(0.35, 0.10, y);

    // 晨昏暖光
    col += vec3(1.0, 0.55, 0.28) * uTwilight * horizon * sunSide * 0.35 * atmosphere;

    // 夜空星点（有界哈希，随相位闪烁；位于地形之后、被地形遮挡）
    float starMask = 1.0 - smoothstep(0.42, 0.88, y);
    float stars = starfield(vec2(uv.x * aspect, y) * 150.0, uPhase, 0.988);
    float starBoost = atmosphere > 0.5 ? 0.55 : 0.9;
    col += vec3(0.82, 0.89, 1.0) * stars * uStarIntensity * starMask * starBoost;

    // 体积云、地形/山脊与气雾分层合成（深度：天空/星 → 体积云 → 地形 → 气雾）
    col = applyClouds(col, uv, aspect);
    // 程序化分层雨雪：主场景只画远层（文字下方），近层由文字上方前景云 Surface 绘制。
    vec4 precip = applyPrecipField(uv, aspect);
    col = col * (1.0 - precip.a) + precip.rgb * 1.12;
    // 甲烷雨 / 铁雨 / 岩雨：条件驱动的斜向雨丝（仅对应天体条件）
    if (uPhenomena.y > 0.01 || uPhenomena.z > 0.01 || uPhenomena.w > 0.01) {
        vec2 rg = vec2(uv.x * aspect * 70.0, y * 22.0 - uPhase * 240.0);
        vec2 rc = floor(rg);
        vec2 rf = fract(rg) - 0.5;
        vec2 ro = (vec2(hash21(rc + 2.1), hash21(rc + 6.7)) - 0.5) * vec2(0.6, 0.2);
        float rd = length((rf - ro) * vec2(1.4, 0.32));
        float rain = step(0.966, hash21(rc)) * smoothstep(0.16, 0.02, rd);
        vec3 rainCol = uPhenomena.y > 0.01 ? vec3(0.86, 0.72, 0.42)
            : (uPhenomena.z > 0.01 ? vec3(0.92, 0.86, 0.78) : vec3(1.0, 0.56, 0.18));
        float rainAmt = max(max(uPhenomena.y, uPhenomena.z), uPhenomena.w);
        col += rainCol * rain * 0.45 * rainAmt * smoothstep(0.12, 0.32, y);
    }
    // 玻璃雨：蓝色斜向玻璃雨丝与碎片高光（与 AGSL DECK / 软件回退同式）
    if (uGlassRain > 0.01) {
        vec2 gr = vec2(uv.x * aspect * 84.0 + y * 8.0, y * 24.0 - uPhase * 300.0);
        vec2 gc = floor(gr);
        vec2 gf = fract(gr) - 0.5;
        vec2 go = (vec2(hash21(gc + 1.3), hash21(gc + 5.1)) - 0.5) * vec2(0.5, 0.22);
        float gd = length((gf - go) * vec2(1.7, 0.22));
        float shard = step(0.958, hash21(gc + 9.7)) * smoothstep(0.14, 0.02, gd);
        float glint = pow(1.0 - clamp(gd / 0.22, 0.0, 1.0), 3.0) * step(0.88, hash21(gc + 3.3));
        col += vec3(0.58, 0.84, 1.0) * (shard * 0.48 + glint * 0.22) * uGlassRain;
    }
    col = applyFog(col, uv, aspect);

    // 4×4 有序抖动抑制渐变色带，并应用昼夜曝光
    col *= uExposure;
    col += dither(gl_FragCoord.xy) / 255.0;

    float fade = 1.0 - smoothstep(0.72, 1.0, y);
    fragColor = vec4(clamp(col, 0.0, 1.0) * fade, fade);
}
"""
}
