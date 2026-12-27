package com.xinghou.core.weatherscene.gl

/**
 * 新气候展示引擎单通道 GLSL ES 3.00 着色器：
 * 天空/天体 → 预烘焙云切片 billboard → 气雾 → 屏幕空间八边形雪/竖轨道雨 → 特殊现象 → 淡出/抖动。
 * 无实时 3D 步进、无额外后处理、无第二 Surface；所有档位共用同一着色器，仅以层数与档位参数裁剪。
 */
internal object SceneShaders {
    const val VERTEX: String = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val FRAGMENT: String = """#version 300 es
precision highp float;
in vec2 vUv;
out vec4 fragColor;

uniform vec2 uResolution;
uniform float uTime;
uniform float uAspect;
uniform float uParallax;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uLite;

uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBottom;
uniform vec3 uSunColor;
uniform vec3 uHazeColor;
uniform vec3 uCloudLight;
uniform vec3 uCloudDark;
uniform vec3 uCloudColor;
uniform vec2 uSunPos;
uniform vec2 uMoonPos;
uniform float uMode;
uniform float uDeckStyle;
uniform float uDaylight;
uniform float uTwilight;
uniform float uNight;
uniform float uExposure;
uniform float uSpin;
uniform float uMoonPhase;
uniform float uEarthshine;
uniform float uStarIntensity;
uniform float uHazeDensity;
uniform float uDust;

uniform int uFogSteps;
uniform float uCloudCover;

uniform vec4 uPhenA;
uniform vec4 uPhenB;
uniform vec4 uPhenC;
uniform vec4 uPhenD;
uniform vec4 uPhenE;
uniform float uLightning;
uniform vec4 uPrecip;
uniform vec3 uPrecipColor;

uniform sampler2D uCloudBank;
uniform sampler2D uNoiseLut;
uniform sampler2D uSnowTex;
uniform sampler2D uRainTex;

float hash21(vec2 p) {
    vec3 p3 = fract(vec3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float vnoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = hash21(i);
    float b = hash21(i + vec2(1.0, 0.0));
    float c = hash21(i + vec2(0.0, 1.0));
    float d = hash21(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

float fbm2(vec2 p) {
    float v = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 4; i++) {
        v += vnoise(p) * amp;
        norm += amp;
        p = p * 2.03 + vec2(17.1, 3.7);
        amp *= 0.5;
    }
    return v / max(norm, 0.0001);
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

float dither8(vec2 fc) {
    vec2 p = mod(floor(fc), 4.0);
    return (mod(p.x * 2.0 + p.y * 3.0, 4.0) + 0.5) / 4.0 - 0.5;
}

// ---------- 太阳光球 ----------
vec3 sunPhotosphere(vec2 uv, float aspect, float t) {
    vec2 p = vec2((uv.x - 0.5) * aspect, uv.y - 0.5);
    float r = length(p);
    float discR = 0.40;
    float inDisc = smoothstep(discR, discR - 0.006, r);
    vec3 col = vec3(0.012, 0.006, 0.004);
    float ang = atan(p.y, p.x);
    float coronaNoise = 0.55 + 0.45 * sin(ang * 9.0 + t * 1.4) * sin(ang * 4.0 - t * 0.8);
    float corona = exp(-max(r - discR, 0.0) * 7.5) * (0.55 + 0.45 * coronaNoise);
    col += vec3(1.0, 0.72, 0.38) * corona * 0.55;
    col += vec3(1.0, 0.92, 0.76) * exp(-max(r - discR, 0.0) * 26.0) * 0.65;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float pa = -2.35 + fi * 1.55 + 0.24 * sin(t * 1.8 + fi * 1.7);
        float da = abs(atan(sin(ang - pa), cos(ang - pa)));
        float arcRadius = discR + 0.030 + 0.018 * sin(fi * 2.1 + t * 1.1);
        float arch = exp(-abs(r - arcRadius) * 72.0) * (1.0 - smoothstep(0.08, 0.25, da));
        float foot = exp(-abs(da) * 26.0) * smoothstep(discR + 0.005, discR + 0.055, r) * (1.0 - smoothstep(0.07, 0.14, da));
        col += vec3(1.0, 0.42, 0.16) * arch * 0.78;
        col += vec3(1.0, 0.68, 0.30) * foot * 0.26;
    }
    if (inDisc > 0.001) {
        vec2 sp = p / discR;
        float rn = length(sp);
        float mu = sqrt(max(1.0 - rn * rn, 0.0));
        float g1 = fbm2(sp * vec2(8.0, 8.0) + vec2(t * 0.05, 0.0));
        float g2 = fbm2(sp * vec2(18.4, 18.4) + vec2(1.7, 0.6) - vec2(0.0, t * 0.04));
        float granule = smoothstep(0.34, 0.66, g1 * 0.62 + g2 * 0.38);
        float lanes = smoothstep(0.18, 0.44, g1 * 0.62 + g2 * 0.38);
        vec3 plasma = mix(vec3(1.0, 0.46, 0.16), vec3(1.0, 0.78, 0.40), lanes);
        plasma = mix(plasma, vec3(1.0, 0.97, 0.88), granule * 0.72);
        vec2 s1 = vec2(0.30, -0.16);
        vec2 s2 = vec2(-0.34, 0.28);
        float d1 = length((sp - s1) * vec2(1.0, 0.86));
        float d2 = length((sp - s2) * vec2(1.0, 0.92));
        float penumbra = max(1.0 - smoothstep(0.10, 0.17, d1), 1.0 - smoothstep(0.07, 0.12, d2));
        float umbra = max(1.0 - smoothstep(0.045, 0.075, d1), 1.0 - smoothstep(0.03, 0.055, d2));
        plasma *= mix(1.0, 0.58, penumbra);
        plasma *= mix(1.0, 0.24, umbra);
        float facula = smoothstep(0.58, 0.82, fbm2(sp * vec2(4.2, 4.2) + vec2(4.3, 1.1))) * smoothstep(0.35, 0.92, rn) * 0.35;
        plasma += vec3(1.0, 0.90, 0.68) * facula;
        plasma *= 0.36 + 0.64 * mu;
        plasma += vec3(1.0, 0.55, 0.20) * pow(1.0 - mu, 3.0) * 0.35;
        col = mix(col, plasma, inDisc);
    }
    col *= mix(0.86, 1.0, smoothstep(0.0, 0.18, uv.y));
    return col;
}

// ---------- 深空/深海专属模式 ----------
vec3 deepSpaceScene(vec2 uv, float aspect, float t, float mode) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    if (mode > 7.5) {
        vec3 col = mix(uTop * 0.42, uBottom * 0.30, smoothstep(0.0, 0.95, uv.y));
        vec2 g = vec2(p.x * 26.0, p.y * 20.0 - t * 2.2);
        vec2 cell = floor(g);
        vec2 f = fract(g) - 0.5;
        vec2 off = (vec2(hash21(cell + 3.1), hash21(cell + 7.7)) - 0.5) * 0.62;
        float dist = length(f - off);
        float seed = hash21(cell + 11.3);
        float size = 0.018 + 0.030 * hash21(cell + 5.9);
        float snow = smoothstep(size, 0.0, dist);
        float drift = 0.45 + 0.55 * sin(t * 3.1416 + seed * 6.2832);
        col += uCloudColor * snow * step(0.70, seed) * (0.07 + 0.13 * drift);
        float sparkle = smoothstep(0.075, 0.0, dist) * step(0.992, seed);
        col += vec3(0.30, 0.72, 0.80) * sparkle * (0.30 + 0.30 * sin(t * 2.0 + seed * 18.0));
        col += uCloudColor * fbm2(vec2(p.x * 1.6 + t * 0.04, p.y * 2.4)) * 0.025;
        col *= mix(0.70, 1.0, smoothstep(0.0, 0.45, uv.y));
        col *= mix(0.65, 1.0, smoothstep(1.0, 0.52, uv.y));
        return col;
    }
    if (mode > 6.5) {
        vec3 col = mix(uTop, uBottom, smoothstep(0.0, 1.0, uv.y));
        float bx = uv.x - 0.5;
        float by = uv.y - (0.42 + 0.20 * (uv.x - 0.5));
        float bd = by * 3.6;
        float dust = fbm2(vec2(bx * 4.0 + t * 0.04, by * 8.0));
        float lane = exp(-(bd * bd)) * (0.50 + 0.50 * dust);
        vec3 bandCol = mix(vec3(0.70, 0.78, 0.98), vec3(1.0, 0.90, 0.70), 0.35 + 0.45 * dust);
        col += bandCol * lane * 0.42;
        float laneOffset = abs(bd) - 0.30;
        float darkLane = exp(-laneOffset * laneOffset * 30.0) * (0.5 + 0.5 * dust);
        col = mix(col, col * 0.55, darkLane * 0.5);
        col += vec3(1.0, 0.95, 0.82) * exp(-bd * bd * 2.2) * 0.10 * smoothstep(0.30, 0.75, dust);
        vec2 bulge = vec2((uv.x - 0.60) * aspect, uv.y - 0.44);
        col += vec3(1.0, 0.88, 0.66) * exp(-length(bulge) * 3.4) * 0.18;
        col += vec3(0.82, 0.89, 1.0) * starfield(p * 150.0, t, 0.988) * 0.85 * (1.0 - smoothstep(0.72, 1.0, uv.y));
        col += vec3(1.0, 0.94, 0.84) * starfield(p * 92.0 + 31.7, t, 0.984) * 0.65 * (1.0 - smoothstep(0.70, 1.0, uv.y));
        return col;
    }
    if (mode > 5.5) {
        vec3 col = mix(uTop, uMid, smoothstep(0.0, 0.8, uv.y));
        vec2 d = vec2((uv.x - 0.5) * aspect, uv.y - 0.44);
        float dist = length(d);
        float ang = atan(d.y, d.x);
        for (int i = 0; i < 4; i++) {
            float fi = float(i);
            float rr = 0.12 + fi * 0.075;
            float arc = exp(-abs(dist - rr) * 34.0) * (0.55 + 0.45 * sin(ang * 3.0 + fi * 1.7 + t * 6.2832));
            col += vec3(0.62, 0.86, 1.0) * arc * (0.65 - fi * 0.10);
        }
        col += vec3(0.85, 0.95, 1.0) * exp(-dist * 22.0) * 1.3;
        col += vec3(0.6, 0.8, 1.0) * exp(-abs(dist - 0.085) * 60.0) * 0.9;
        return col;
    }
    if (mode > 4.5) {
        vec3 col = mix(uTop, uBottom, smoothstep(0.0, 1.0, uv.y));
        vec2 d = vec2((uv.x - 0.5) * aspect, uv.y - 0.44);
        float dist = length(d);
        float n = fbm2(vec2(atan(d.y, d.x) * 2.4, dist * 7.0 + t * 1.6));
        float shell = exp(-abs(dist - (0.20 + 0.02 * sin(t * 6.2832))) * 15.0) * (0.5 + 0.5 * n);
        float inner = exp(-dist * 9.0) * (0.35 + 0.35 * fbm2(vec2(uv.x * 5.0 + t, uv.y * 5.0)));
        col += mix(vec3(1.0, 0.38, 0.12), vec3(0.55, 0.78, 1.0), n) * shell * 1.05;
        col += vec3(1.0, 0.82, 0.55) * inner * 0.9;
        col += vec3(1.0, 0.55, 0.22) * exp(-abs(dist - 0.31) * 28.0) * 0.35 * (0.6 + 0.4 * n);
        return col;
    }
    vec3 col = mix(uTop, uBottom, smoothstep(0.0, 1.0, uv.y));
    vec2 c = vec2(0.56, 0.42);
    vec2 d = vec2((uv.x - c.x) * aspect, uv.y - c.y);
    float dist = length(d);
    float ang = atan(d.y, d.x);
    float disk = smoothstep(0.34, 0.05, abs(d.y - 0.06 * sin(ang * 2.0)) / (0.18 + 0.06 * uv.x));
    float diskMask = smoothstep(0.07, 0.16, dist) * (1.0 - smoothstep(0.30, 0.42, dist));
    col = mix(col, mix(vec3(1.0, 0.42, 0.12), vec3(1.0, 0.86, 0.55), smoothstep(0.0, 0.4, dist)),
        disk * diskMask * (0.70 + 0.25 * sin(ang * 6.0 + t * 6.2832)));
    col += vec3(1.0, 0.68, 0.32) * exp(-abs(dist - 0.105) * 42.0) * 0.95;
    col += vec3(1.0, 0.45, 0.15) * exp(-dist * 7.0) * 0.42;
    col = mix(col, vec3(0.008, 0.004, 0.006), smoothstep(0.115, 0.085, dist));
    vec2 hp = vec2(c.x + 0.20 * cos(t * 6.2832), c.y + 0.035 * sin(t * 6.2832));
    col += vec3(1.0, 0.92, 0.72) * exp(-length(vec2((uv.x - hp.x) * aspect, uv.y - hp.y)) * 52.0) * 1.2;
    return col;
}

// ---------- 极简真实云层：单张手绘感自研云图按覆盖度分层染色平铺 ----------
vec3 applyCloudBank(vec3 col, vec2 uv, float aspect) {
    if (uCloudCover <= 0.02) return col;
    float bankAspect = 1.7116;
    float drift = uTime * 0.0032;
    vec2 p = vec2(uv.x * aspect, uv.y);
    vec3 c = col;
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        float layerOn = (i == 0) ? 1.0 : ((i == 1) ? step(0.32, uCloudCover) : step(0.70, uCloudCover));
        if (layerOn < 0.5) continue;
        float wScale = (i == 0) ? 1.18 : ((i == 1) ? 1.62 : 2.08);
        float yTop = (i == 0) ? -0.02 : ((i == 1) ? 0.06 : 0.15);
        float layerAlpha = (i == 0) ? 0.94 : ((i == 1) ? 0.62 : 0.48);
        float phase = (i == 0) ? 0.50 : ((i == 1) ? 0.46 : 0.55);
        float breathe = sin(uTime * 0.055 * drift * 600.0 + float(i) * 1.7) * 0.010;
        float bw = wScale * aspect;
        float bh = bw / bankAspect;
        vec2 buv = vec2(p.x / bw + phase + breathe, (p.y - yTop) / bh);
        if (buv.x < 0.0 || buv.x > 1.0) continue;
        float inV = step(0.0, buv.y) * step(buv.y, 1.0);
        if (inV < 0.5) continue;
        vec4 tex = texture(uCloudBank, buv);
        float a = tex.a * layerAlpha * clamp(0.42 + 0.58 * uCloudCover, 0.0, 1.0);
        if (a <= 0.004) continue;
        float lum = clamp(tex.r * (1.0 - 0.14 * fi), 0.0, 1.0);
        vec3 cc = mix(uCloudDark, uCloudLight, lum);
        c = mix(c, cc, clamp(a, 0.0, 0.88));
    }
    return c;
}

// ---------- 闪电 ----------
float lightningFlashG(vec2 uvTop, float phase, float seed) {
    float sec = phase;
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
    float sec = phase;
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

// ---------- 极简真实雪花：柔和雪团贴图粒子，数量与参考实现同量级（轻/中/重 ≈ 30/100/200） ----------
vec4 snowLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    float speed = mix(0.09, 0.23, layerF) * (0.55 + 0.65 * intensity);
    p.y += uTime * speed;
    p.x += p.y * windSlope * (0.45 + 0.60 * layerF);
    float scale = mix(26.0, 12.0, layerF);
    float cellsTotal = max(aspect * scale * scale, 1.0);
    float target = mix(7.0, 24.0, layerF) * (0.35 + 1.55 * intensity);
    float density = clamp(target / cellsTotal, 0.004, 0.42);
    vec2 grid = p * scale;
    vec2 cell = floor(grid);
    vec2 f = fract(grid) - 0.5;
    vec4 n1 = texture(uNoiseLut, cell * 0.091 + vec2(layerF * 0.37, 0.11));
    if (n1.z > density) return vec4(0.0);
    vec4 n2 = texture(uNoiseLut, cell * 0.057 + vec2(0.23, layerF * 0.53));
    float sz = mix(0.24, 0.36, layerF) * (0.72 + 0.45 * n2.x) * (0.82 + 0.35 * intensity);
    float lim = max(0.0, 1.0 - sz) * 0.5;
    vec2 center = vec2(
        clamp((n1.x - 0.5) * (1.0 - sz) + sin(uTime * 0.75 + n2.y * 6.2832 + cell.y * 0.41) * 0.07, -lim, lim),
        clamp((n1.y - 0.5) * (1.0 - sz), -lim, lim)
    );
    vec2 q = (f - center) / sz + 0.5;
    if (q.x < 0.0 || q.x > 1.0 || q.y < 0.0 || q.y > 1.0) return vec4(0.0);
    float texA = texture(uSnowTex, q).a;
    float alpha = texA * mix(0.74, 0.46, layerF) * (0.55 + 0.45 * intensity) * (0.72 + 0.28 * n2.z);
    if (alpha <= 0.002) return vec4(0.0);
    return vec4(uPrecipColor, alpha);
}

// ---------- 屏幕空间竖轨道雨丝 ----------
vec4 rainLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    vec2 p = vec2(uv.x + (uv.y - 0.5) * windSlope * (0.6 + 0.5 * layerF), uv.y);
    float cols = 18.0;
    float gx = p.x * cols;
    float column = floor(gx);
    float fx = fract(gx) - 0.5;
    vec4 rnd = texture(uNoiseLut, vec2((column + layerF * 31.0) / 64.0, 0.37 + layerF * 0.21));
    vec4 rnd2 = texture(uNoiseLut, vec2((column + layerF * 47.0) / 64.0, 0.71 + layerF * 0.17));
    float rows = 1.6 + floor(layerF * 2.4);
    float speed = mix(0.65, 1.25, layerF) * (0.68 + 0.50 * intensity);
    float sy = fract(p.y * rows - uTime * speed * rows + rnd.x * 3.0);
    float len = mix(0.040, 0.072, layerF) * (0.72 + 0.48 * intensity);
    float syLen = clamp(len * rows, 0.04, 0.86);
    if (sy > syLen) return vec4(0.0);
    float dropOn = step(rnd.w, 0.52 + 0.34 * intensity);
    if (dropOn < 0.5) return vec4(0.0);
    float qy = sy / syLen;
    float xoff = (rnd.y - 0.5) * 0.42;
    float halfW = mix(0.0035, 0.0065, layerF) * (0.70 + 0.40 * intensity);
    float qx = (fx - xoff) / (halfW * 2.0 * cols) + 0.5;
    if (qx < 0.0 || qx > 1.0) return vec4(0.0);
    float texA = texture(uRainTex, vec2(qx, qy)).a;
    float alpha = texA * mix(0.55, 0.38, layerF) * (0.60 + 0.40 * intensity) * (0.70 + 0.30 * rnd2.z);
    if (alpha <= 0.002) return vec4(0.0);
    return vec4(uPrecipColor, alpha);
}

// 特殊天体降水（甲烷/铁/岩/玻璃雨）：统一斜向条纹与碎片高光，不新增第二位图。
vec4 exoticPrecip(vec2 uv, float aspect, float intensity, float windSlope, vec2 scaleSeed) {
    float layers = max(uPrecip.z, 1.0);
    vec2 acc = vec2(0.0);
    for (int i = 0; i < 3; i++) {
        float fi = float(i);
        if (fi >= layers) break;
        float lf = fi / max(1.0, layers - 1.0);
        vec2 p = vec2(uv.x * aspect + uv.y * windSlope, uv.y);
        vec2 g = vec2(p.x * mix(28.0, 12.0, lf), p.y * mix(16.0, 9.0, lf) - uTime * mix(0.7, 1.4, lf));
        vec2 cell = floor(g);
        vec2 f = fract(g) - 0.5;
        vec4 r = texture(uNoiseLut, cell * 0.083 + scaleSeed + vec2(lf * 0.27, 0.0));
        f -= (r.xy - 0.5) * vec2(0.7, 0.3);
        float d = length(f * vec2(1.45, 0.34));
        float streak = (1.0 - smoothstep(0.06, 0.24, d)) * step(r.z, 0.35 + 0.45 * intensity);
        float glint = pow(max(0.0, 1.0 - d / 0.30), 3.0) * step(r.w, 0.28);
        float a = (streak * 0.42 + glint * 0.35) * (0.55 + 0.45 * intensity) * mix(0.85, 0.50, lf);
        acc += vec2(a, streak * a);
    }
    return vec4(uPrecipColor * (0.85 + 0.15 * acc.y), clamp(acc.x, 0.0, 0.80));
}

vec4 applyPrecip(vec2 uv, float aspect) {
    float kind = uPrecip.x;
    if (kind < 0.5 || uPrecip.y <= 0.001) return vec4(0.0);
    float intensity = clamp(uPrecip.y, 0.0, 1.0);
    float layers = clamp(uPrecip.z, 0.0, 5.0);
    if (layers < 0.5) return vec4(0.0);
    vec3 rgb = vec3(0.0);
    float alpha = 0.0;
    if (kind < 1.5) {
        for (int i = 0; i < 4; i++) {
            float fi = float(i);
            if (fi >= layers) break;
            float lf = layers > 1.5 ? fi / (layers - 1.0) : 0.35;
            vec4 s = rainLayer(uv, aspect, lf, intensity, uPrecip.w);
            rgb = rgb * (1.0 - s.a) + s.rgb * s.a;
            alpha = alpha + s.a * (1.0 - alpha);
        }
    } else if (kind < 2.5) {
        for (int i = 0; i < 5; i++) {
            float fi = float(i);
            if (fi >= layers) break;
            float lf = layers > 1.5 ? fi / (layers - 1.0) : 0.35;
            vec4 s = snowLayer(uv, aspect, lf, intensity, uPrecip.w);
            rgb = rgb * (1.0 - s.a) + s.rgb * s.a;
            alpha = alpha + s.a * (1.0 - alpha);
        }
    } else {
        vec4 s = exoticPrecip(uv, aspect, intensity, uPrecip.w, vec2(0.11, 0.57));
        rgb = s.rgb * s.a;
        alpha = s.a;
    }
    if (alpha <= 0.001) return vec4(0.0);
    // 返回预乘颜色，与主流程 col*(1-a)+rgb 直接合成
    return vec4(rgb, clamp(alpha, 0.0, 0.92));
}

vec3 applyFog(vec3 col, vec2 uv, float aspect) {
    if (uFogSteps <= 0 || uHazeDensity <= 0.002) return col;
    float y = uv.y;
    float horizon = pow(1.0 - clamp(y, 0.0, 1.0), 2.2);
    float band = 0.0;
    float weight = 0.5;
    float norm = 0.0;
    vec2 fp = vec2(uv.x * aspect * 2.4 + uTime * 0.012, y * 4.2);
    for (int i = 0; i < 6; i++) {
        if (i >= uFogSteps) break;
        band += texture(uNoiseLut, fp).r * weight;
        norm += weight;
        fp = fp * 1.73 + vec2(0.13, 0.29);
        weight *= 0.55;
    }
    band /= max(norm, 0.0001);
    float heightFog = smoothstep(0.30, 0.95, y) * (0.55 + 0.45 * band);
    float mie = exp(-abs((uv.x - uSunPos.x) * aspect) * 2.0) * (0.35 + 0.65 * horizon);
    vec3 fogCol = mix(uHazeColor, uSunColor, 0.25 * mie);
    float amt = clamp(heightFog * uHazeDensity * 0.55, 0.0, 0.86);
    col = mix(col, fogCol, amt);
    col += uHazeColor * mie * uHazeDensity * 0.20 * horizon;
    return col;
}

void main() {
    vec2 raw = clamp(vUv, 0.0, 1.0);
    vec2 uv = vec2(raw.x, 1.0 - raw.y);
    float aspect = uAspect;
    float y = uv.y;

    // 滚动视差：仅小幅偏移场景采样坐标，不重建 Surface。
    vec2 sceneUv = vec2(uv.x, clamp(uv.y - uParallax, 0.0, 1.0));
    vec3 col;

    if (uMode > 2.5 && uMode < 3.5) {
        col = sunPhotosphere(sceneUv, aspect, uTime);
    } else if (uMode > 3.5) {
        col = deepSpaceScene(sceneUv, aspect, uTime, uMode);
    } else {
        float sy = sceneUv.y;
        col = sy < 0.52 ? mix(uTop, uMid, sy / 0.52) : mix(uMid, uBottom, (sy - 0.52) / 0.48);
        float atmosphere = uMode < 0.5 ? 1.0 : 0.0;
        float horizon = pow(1.0 - clamp(sy, 0.0, 1.0), 2.4);
        float sunSide = exp(-abs((sceneUv.x - uSunPos.x) * aspect) * 2.4);
        // 大气前向散射与空气透视
        col += uHazeColor * horizon * atmosphere * (0.05 + 0.22 * uHazeDensity) * (0.45 + 0.55 * sunSide);
        col = mix(col, uHazeColor, horizon * atmosphere * (0.03 + 0.12 * uHazeDensity) * (0.4 + 0.6 * sunSide));
        float hazeBand = smoothstep(0.34, 0.86, sy) * (1.0 - smoothstep(0.92, 1.0, sy));
        col = mix(col, uHazeColor, hazeBand * (0.04 + 0.22 * uDust) * atmosphere);

        // 气态行星云带与涡旋/环系（配置驱动，无体积步进）
        if (uMode > 1.5 && uMode < 2.5) {
            float bandNoise = fbm2(vec2(sceneUv.x * aspect * 1.8 + uSpin * 6.0, sy * 3.4));
            float bands = sin(sy * 30.0 + bandNoise * 7.0);
            float deckAmt = smoothstep(0.74, 0.08, sy);
            vec3 deckCol = mix(uCloudDark, uCloudLight, clamp(0.50 + 0.40 * bands + 0.24 * (bandNoise - 0.5), 0.0, 1.0));
            col = mix(col, deckCol, 0.58 * deckAmt);
            if (uDeckStyle == 1.0) {
                float ringDist = abs((sy - 0.25) - 0.20 * (sceneUv.x - 0.5) - 0.05);
                float ring = smoothstep(0.052, 0.0, ringDist) * (0.40 + 0.28 * sin(sceneUv.x * 9.0));
                col += uSunColor * ring * 0.40 * smoothstep(0.0, 0.22, sceneUv.x) * (1.0 - smoothstep(0.78, 1.0, sceneUv.x));
            } else if (uDeckStyle == 0.0) {
                vec2 vp = vec2((sceneUv.x - 0.62) * aspect, (sy - 0.70) * 2.4);
                float vd = length(vp);
                float swirl = fbm2(vec2(atan(vp.y, vp.x) * 2.0 + uTime * 0.2, vd * 5.0));
                col = mix(col, vec3(0.78, 0.36, 0.24), smoothstep(0.16, 0.04, vd) * (0.65 + 0.35 * swirl) * 0.55);
            } else if (uDeckStyle == 3.0) {
                vec2 vp = vec2((sceneUv.x - 0.66) * aspect, (sy - 0.68) * 2.2);
                col *= mix(1.0, 0.55, smoothstep(0.14, 0.04, length(vp)));
            } else if (uDeckStyle == 4.0 || uDeckStyle == 6.0) {
                vec2 vp = vec2((sceneUv.x - 0.60) * aspect, (sy - 0.68) * 2.4);
                float vd = length(vp);
                float swirl = fbm2(vec2(atan(vp.y, vp.x) * 2.0 - uTime * 0.25, vd * 4.5));
                col = mix(col, uSunColor, smoothstep(0.13, 0.035, vd) * (0.36 + 0.26 * swirl));
            }
        }

        // 太阳/月亮光晕与月盘
        vec2 sd = vec2((sceneUv.x - uSunPos.x) * aspect, sy - uSunPos.y);
        float sd2 = dot(sd, sd);
        float sunVis = mix(0.45, 1.0, uDaylight) * (1.0 - 0.55 * uDust);
        float halo = min(exp(-sd2 * 26.0) * 0.34 + exp(-sd2 * 7.0) * 0.10, 0.50);
        col += uSunColor * halo * sunVis * mix(0.35, 1.0, atmosphere);
        col = mix(col, uSunColor, smoothstep(0.0055, 0.0012, sd2) * sunVis * (1.0 - 0.5 * uDust) * 0.82);
        if (uMode > 0.5 && uMode < 1.5) {
            vec2 md = vec2((sceneUv.x - uMoonPos.x) * aspect, sy - uMoonPos.y);
            float mdist = length(md);
            float theta = uMoonPhase * 6.2831853;
            vec3 moonL = vec3(sin(theta), 0.0, cos(theta));
            vec2 mn = md / max(mdist, 0.0001);
            float nz = sqrt(max(1.0 - (mdist * mdist) / (0.032 * 0.032), 0.0));
            float moonLit = clamp(dot(vec3(mn * (mdist / 0.032), nz), moonL), 0.0, 1.0);
            float moonDisc = smoothstep(0.034, 0.030, mdist);
            col = mix(col, mix(vec3(0.035, 0.045, 0.075), vec3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, moonLit)), moonDisc);
        }
        // 火星蓝调日落
        if (uPhenA.x > 0.01) {
            float bd2 = dot(vec2((sceneUv.x - uSunPos.x) * aspect, sy - uSunPos.y), vec2((sceneUv.x - uSunPos.x) * aspect, sy - uSunPos.y));
            col += vec3(0.42, 0.60, 1.0) * exp(-bd2 * 18.0) * 0.38 * uPhenA.x * atmosphere;
            col = mix(col, vec3(0.70, 0.84, 1.0), smoothstep(0.020, 0.004, bd2) * 0.52 * uPhenA.x * atmosphere);
        }
        // 雷暴闪电（金星放电只闪不画主干；LITE 档关闭）
        if (uLightning > 0.01) {
            float sulfuricMask = step(0.5, uPhenB.z);
            float flashK = mix(0.95, 0.60, sulfuricMask);
            float boltK = 1.10 * (1.0 - sulfuricMask);
            col += vec3(0.84, 0.91, 1.0) * lightningFlashG(sceneUv, uTime, 1.0) * flashK * uLightning;
            col += vec3(0.93, 0.97, 1.0) * lightningBoltG(sceneUv, uTime, 1.0) * boltK * uLightning;
        }
        // 霜花/雨滴屏幕贴附
        if (uPhenC.x > 0.01) {
            vec2 fg = vec2(sceneUv.x * aspect, sy) * 36.0;
            vec2 fc = floor(fg);
            vec2 ff = fract(fg) - 0.5;
            float fh = hash21(fc + 4.7);
            float edge = smoothstep(0.55, 1.0, sy) + smoothstep(0.35, 0.0, min(sceneUv.x, 1.0 - sceneUv.x));
            float crystal = smoothstep(0.30, 0.0, length(ff - (vec2(hash21(fc + 1.1), hash21(fc + 8.3)) - 0.5) * 0.5)) * step(0.82, fh);
            col += vec3(0.86, 0.94, 1.0) * crystal * edge * 0.26 * uPhenC.x;
        }
        if (uPhenC.y > 0.01) {
            vec2 dg = vec2(sceneUv.x * aspect, sy) * 26.0;
            vec2 dc = floor(dg);
            vec2 df = fract(dg) - 0.5;
            float dh = hash21(dc + 3.3);
            vec2 doff = (vec2(hash21(dc + 1.9), hash21(dc + 6.1)) - 0.5) * 0.4;
            float drop = smoothstep(0.11, 0.03, length((df - doff) * vec2(1.0, 1.25))) * step(0.72, dh);
            col += vec3(0.72, 0.86, 1.0) * drop * 0.20 * uPhenC.y;
        }

        // 天体标志现象（压缩为参数化调制，无专属分支爆炸）
        col *= 1.0 + 0.07 * uPhenD.x * smoothstep(0.55, 0.95, sy) * (0.5 + 0.5 * sin(sceneUv.x * 18.0 + uTime * 0.15));
        col += vec3(0.98, 0.82, 0.52) * uPhenC.z * 0.10 * exp(-abs((sceneUv.x - uSunPos.x) * aspect) * 1.4) * smoothstep(0.35, 0.9, sy);
        col = mix(col, vec3(0.94, 0.96, 1.0), uPhenC.w * 0.14 * smoothstep(0.42, 0.05, length(vec2((sceneUv.x - 0.62) * aspect, (sy - 0.78) * 1.6))));
        col *= 1.0 - 0.18 * uPhenD.y * smoothstep(0.04, 0.0, abs(sy - 0.35));
        col *= mix(1.0, 0.86, uPhenB.z * smoothstep(0.30, 0.70, sy));
        col *= mix(1.0, 0.80, uPhenB.w * smoothstep(0.55, 0.95, sy));
        col *= 1.0 + 0.10 * uPhenD.z * smoothstep(0.5, 0.9, sy);
        col *= mix(0.86, 1.0, uPhenA.x * 0.0 + 1.0);
        col *= 0.88 + 0.12 * uPhenE.y;
        col += vec3(0.36, 0.62, 0.95) * uPhenA.y * 0.06 * smoothstep(0.35, 0.85, sy);
        col += vec3(0.55, 0.78, 1.0) * uPhenE.x * 0.05 * smoothstep(0.55, 0.20, sy);
        col *= 1.0 + 0.06 * uPhenE.z * 0.0;

        // 晨昏暖光与星点
        col += vec3(1.0, 0.55, 0.28) * uTwilight * horizon * sunSide * 0.30 * atmosphere;
        float starMask = 1.0 - smoothstep(0.42, 0.88, sy);
        float stars = starfield(vec2(sceneUv.x * aspect, sy) * 150.0, uTime, 0.988);
        float starBoost = atmosphere > 0.5 ? 0.55 : 0.9;
        col += vec3(0.82, 0.89, 1.0) * stars * uStarIntensity * starMask * starBoost;

        // 极简真实云幕（仅地球/类地等大气模式；气态行星由上方云带参数化，无独立云团）
        if (uMode < 0.5) {
            col = applyCloudBank(col, sceneUv, aspect);
        }
    }

    // 降水（所有档位共用同一着色器，仅层数裁剪；始终位于文字下方）
    vec4 precip = applyPrecip(sceneUv, aspect);
    col = col * (1.0 - precip.a) + precip.rgb;

    // 气雾
    col = applyFog(col, sceneUv, aspect);

    // 曝光、抖动与底部淡出
    col *= uExposure;
    col += dither8(gl_FragCoord.xy) / 255.0;
    float fade = 1.0 - smoothstep(uFadeStart, max(uFadeEnd, uFadeStart + 0.0001), y);
    if (uFadeEnd <= 0.001) fade = 0.0;
    fragColor = vec4(clamp(col, 0.0, 1.0) * fade, fade);
}
"""
}
