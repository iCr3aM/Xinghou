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
uniform vec3 uLightDir;
uniform float uExposure;
uniform float uSpin;
uniform float uDaylight;
uniform float uMoonPhase;
uniform float uEarthshine;
uniform float uTwilight;
uniform float uStarIntensity;
uniform float uHazeDensity;
uniform float uDust;
uniform float uMode;
uniform float uTerrainMode;
uniform float uRidgeStrength;
uniform float uHorizonY;
uniform float uParallax;
uniform float uSnowLine;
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
out vec4 fragColor;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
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

${TerrainShader.GLSL}

${CloudShader.GLSL}

${FogShader.GLSL}

${SunShader.GLSL}

void main() {
    vec2 uv = clamp(vUv, 0.0, 1.0);
    float y = 1.0 - uv.y;
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    if (uMode > 2.5) {
        vec3 sunCol = sunPhotosphere(uv, aspect, uPhase);
        sunCol += dither(gl_FragCoord.xy) / 255.0;
        fragColor = vec4(clamp(sunCol, 0.0, 1.0), 1.0);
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

    // 月盘：无大气场景按真实月相显示晨昏线与地照暗面
    if (uMode > 0.5 && uMode < 1.5) {
        vec2 md = vec2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
        float mdist = length(md);
        float theta = uMoonPhase * 6.2831853;
        vec3 moonL = vec3(sin(theta), 0.0, cos(theta));
        vec2 mn = md / max(mdist, 0.0001);
        float nz = sqrt(max(1.0 - (mdist * mdist) / (0.032 * 0.032), 0.0));
        float moonLit = clamp(dot(vec3(mn * (mdist / 0.032), nz), moonL), 0.0, 1.0);
        float moonDisc = smoothstep(0.034, 0.030, mdist);
        col = mix(col, mix(vec3(0.035, 0.045, 0.075), vec3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, moonLit)), moonDisc);
    }

    // 晨昏暖光
    col += vec3(1.0, 0.55, 0.28) * uTwilight * horizon * sunSide * 0.35 * atmosphere;

    // 夜空星点（有界哈希，随相位闪烁；位于地形之后、被地形遮挡）
    float starMask = 1.0 - smoothstep(0.42, 0.88, y);
    float stars = starfield(vec2(uv.x * aspect, y) * 150.0, uPhase, 0.988);
    float starBoost = atmosphere > 0.5 ? 0.55 : 0.9;
    col += vec3(0.82, 0.89, 1.0) * stars * uStarIntensity * starMask * starBoost;

    // 体积云、地形/山脊与气雾分层合成（深度：天空/星 → 体积云 → 地形 → 气雾）
    col = applyClouds(col, uv, aspect);
    col = applyTerrain(col, uv, aspect);
    col = applyFog(col, uv, aspect);

    // 4×4 有序抖动抑制渐变色带，并应用昼夜曝光
    col *= uExposure;
    col += dither(gl_FragCoord.xy) / 255.0;

    float fade = 1.0 - smoothstep(0.72, 1.0, y);
    fragColor = vec4(clamp(col, 0.0, 1.0) * fade, fade);
}
"""
}
