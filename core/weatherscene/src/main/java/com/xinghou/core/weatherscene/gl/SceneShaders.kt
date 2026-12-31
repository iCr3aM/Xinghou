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
uniform float uSwipeOffset;
uniform float uAspect;
uniform float uParallax;
uniform float uFadeStart;
uniform float uFadeEnd;
uniform float uFullBleed;
uniform float uLite;

uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBottom;
uniform vec3 uContentTop;
uniform vec3 uContentMid;
uniform vec3 uContentBottom;
uniform vec3 uSunColor;
uniform vec3 uHazeColor;
uniform vec3 uCloudLight;
uniform vec3 uCloudDark;
uniform vec3 uCloudColor;
uniform vec2 uSunPos;
uniform float uSunAngularDeg;
uniform float uIllumHalo;
uniform float uIllumIntensity;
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
uniform float uCloudMorph;
uniform float uSkyVisibility;
uniform float uShowMoon;
uniform float uSunVisible;
uniform int uCloudLayerCount;
uniform vec4 uCloudLayerA[3];
uniform vec4 uCloudLayerB[3];

uniform vec4 uPhenA;
uniform vec4 uPhenB;
uniform vec4 uPhenC;
uniform vec4 uPhenD;
uniform vec4 uPhenE;
uniform float uLightning;
uniform vec4 uPrecip;
uniform vec3 uPrecipColor;

uniform sampler2D uCloudOvercast;
uniform sampler2D uCloudCumulo;
uniform sampler2D uCloudThin;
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

// 两页中的日月可能恰好投影在同一点。让清晰圆盘先退后入，不把新太阳叠进旧月亮。
float discPresence() {
    return 1.0 - smoothstep(0.18, 0.52, abs(uSwipeOffset));
}

// 现实太阳：按天体轨道距离换算视直径（垂直视场约 75°），边缘清晰、带临边昏暗与极窄日冕
vec3 addSunDisc(vec3 col, vec2 uv, float aspect, float soft, float discStrength, float glowStrength, float sunVis) {
    // 直径来自 StarCatalog 的真实角直径压缩值：小星保留真实比例，巨恒星渐近可读上限
    float R = max(uSunAngularDeg / 150.0, 0.00055);
    vec2 sd = vec2((uv.x - uSunPos.x) * aspect, uv.y - uSunPos.y);
    float r = length(sd);
    float inner = R * max(1.0 - soft * 0.72, 0.10);
    float outer = R * (1.0 + max(soft, 0.06));
    float disc = smoothstep(outer, inner, r);
    float rn = clamp(r / R, 0.0, 1.0);
    float mu = sqrt(max(1.0 - rn * rn, 0.0));
    float hugeK = smoothstep(0.9, 2.5, uSunAngularDeg);
    // 巨恒星临边昏暗更明显：中心暖白、边缘向主星色衰减，呈发光球体而非扁平纯白圆盘
    float limb = mix(mix(0.76, 1.0, pow(mu, 0.42)), mix(0.52, 1.0, pow(mu, 0.55)), hugeK);
    vec3 coreWhite = mix(vec3(1.0, 0.99, 0.96), vec3(1.0, 0.95, 0.84), hugeK * 0.75);
    vec3 hot = mix(uSunColor, coreWhite, mix(0.90, 0.58, hugeK)) * limb * mix(1.42, 1.18, hugeK);
    float halo = max(uIllumHalo, 1.0);
    float corona = exp(-max(r - R, 0.0) / max(R * 1.9 * halo, 0.0012));
    float haloMid = exp(-r * (soft > 0.8 ? 12.0 : 26.0) / halo);
    float haloWide = exp(-r * (soft > 0.8 ? 7.0 : 16.0) / halo);
    float vis = sunVis * uSunVisible * max(uIllumIntensity, 0.0) * discPresence();
    col += uSunColor * corona * glowStrength * 0.62 * vis;
    col += uSunColor * haloMid * glowStrength * 0.30 * vis;
    col += uSunColor * haloWide * glowStrength * 0.08 * vis;
    // 近距巨恒星：增加十字星芒、暖色外冕与弥散光晕，避免读成扁平灰白圆月
    if (uSunAngularDeg > 0.9) {
        vec2 q = sd / max(R, 0.0001);
        float rays = exp(-abs(q.y) * 22.0) * exp(-abs(q.x) * 0.42)
            + exp(-abs(q.x) * 22.0) * exp(-abs(q.y) * 0.42);
        col += vec3(1.0, 0.86, 0.64) * rays * 0.30 * hugeK * glowStrength * vis;
        col += vec3(1.0, 0.78, 0.48) * exp(-r * 5.2 / halo) * 0.20 * hugeK * vis;
        col += uSunColor * exp(-r * r / (R * R * 1.55 + 1e-6)) * 0.22 * hugeK * vis;
    }
    col = mix(col, hot, disc * discStrength * vis);
    return col;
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

// ---------- 三种独立真实云型主图：阴天 / 积雨云 / 薄云，模糊景深 + 体积光染色 ----------
vec4 sampleCloudBank(int bank, vec2 uv, float bias) {
    if (bank == 0) return texture(uCloudOvercast, uv, bias);
    if (bank == 1) return texture(uCloudCumulo, uv, bias);
    return texture(uCloudThin, uv, bias);
}

// 有符号的相对页距驱动视差；消隐只取距离，回拖沿原曲线还原。近层先退出，远层保留更久。
float layerPresence(float nearDepth) {
    float start = mix(0.48, 0.12, clamp(nearDepth, 0.0, 1.0));
    return 1.0 - smoothstep(start, start + 0.60, abs(uSwipeOffset));
}

vec3 applyCloudBank(vec3 col, vec2 uv, float aspect) {
    if (uCloudLayerCount <= 0) return col;
    float sheetAspect = 1.7778;
    float refAspect = 0.4615;
    vec3 c = col;
    for (int i = 0; i < 3; i++) {
        if (i >= uCloudLayerCount) break;
        vec4 la = uCloudLayerA[i];
        vec4 lb = uCloudLayerB[i];
        int bank = int(la.x + 0.5);
        float fi = float(i);
        // 体积云切片（R=深度、G=受光、B/A=密度）：以首页竖屏为参考世界尺度，
        // 卡片宽幅显示更多经度云纹而非把云片密度随 aspect 改变，保证跨视口样式一致。
        float tileH = max(0.40, 0.47 + (la.y - 1.35) * 0.32);
        float tileW = tileH * sheetAspect / refAspect;
        float worldU = (uv.x - 0.5) * (aspect / refAspect) + 0.5;
        worldU += uSwipeOffset * (0.07 + 0.045 * fi) * (aspect / refAspect);
        float drift = uTime * (0.0055 + fi * 0.0025);
        vec2 suv = vec2(
            (worldU + (lb.x - 0.5) * 0.32) / tileW + drift + fi * 0.37,
            clamp((uv.y - la.z * 0.45) / tileH + fi * 0.19 + 0.02, 0.004, 0.996)
        );
        // 低频翻涌扭曲：打散固定云形并呈现内部流动
        vec2 flow = texture(uNoiseLut, suv * vec2(1.25, 0.95) + vec2(uTime * 0.006 + fi * 0.23, 0.17)).rg - 0.5;
        suv += flow * vec2(0.042, 0.026);
        float bias = (bank == 1 ? -0.45 : (bank == 2 ? -0.20 : -0.65)) - fi * 0.20;
        vec4 tex = sampleCloudBank(bank, suv, bias);
        // 用深度通道做内部视差二次采样：受光面与背面密度差产生体积明暗
        vec2 puv = suv + vec2((uv.x - 0.5) * 0.018 + (uSunPos.x - uv.x) * 0.028, (uv.y - 0.36) * 0.014) * (0.30 + tex.r);
        vec4 tex2 = sampleCloudBank(bank, puv, bias + 0.25);
        float density = clamp(tex.b * (0.82 + 0.30 * tex2.b) * la.w, 0.0, 1.0);
        // 云图 R 是逐像素深度；与云组的远近共同决定消隐窗口，不能只淡化整张天空。
        density *= layerPresence(0.56 * tex.r + 0.22 * fi);
        if (density <= 0.004) continue;
        float lightV = clamp(tex.g * 0.74 + tex2.g * 0.26 + (tex.g - tex2.g) * 0.32, 0.0, 1.0);
        vec3 cc = mix(uCloudDark, uCloudLight, smoothstep(0.10, 0.94, lightV));
        cc *= 0.86 + 0.24 * tex.r;
        // 迎光银边 + 朝阳空气透视
        float rim = pow(max(0.0, 1.0 - abs(lightV - 0.84) * 3.0), 2.4);
        float nearSun = exp(-distance(uv, uSunPos) * 2.4);
        cc += uSunColor * rim * nearSun * 0.20 * uSunVisible;
        cc = mix(cc, uHazeColor, smoothstep(0.24, 0.55, uv.y) * 0.16);
        c = mix(c, cc, clamp(density * 0.94, 0.0, 0.94));
    }
    return c;
}

// ---------- 非地球天体专属程序化云系：火山灰 / 硫化物烟羽 / 系外薄霾 ----------
vec3 applyAshCloud(vec3 col, vec2 uv, float aspect) {
    float cover = clamp(uCloudCover * 0.85 + 0.18, 0.0, 0.95);
    vec2 p = vec2(uv.x * aspect, uv.y);
    float t = uTime;
    float n1 = fbm2(vec2(p.x * 1.35 + t * 0.018, p.y * 2.2 + sin(p.x * 2.2) * 0.35));
    float n2 = fbm2(vec2(p.x * 2.9 - t * 0.028, p.y * 4.7 + n1 * 1.4));
    float density = smoothstep(0.48 - cover * 0.24, 0.84, n1 * 0.66 + n2 * 0.34);
    density *= 1.0 - smoothstep(0.44, 0.72, uv.y);
    vec3 ashDark = mix(uCloudDark, vec3(0.09, 0.055, 0.045), 0.45);
    vec3 ashLit = mix(uCloudLight, vec3(1.0, 0.52, 0.22), 0.55) * (0.72 + 0.28 * n2);
    float under = smoothstep(0.06, 0.68, uv.y);
    float lit = clamp(0.20 + 0.52 * under + 0.26 * (n1 - 0.5), 0.0, 1.0);
    vec3 cc = mix(ashDark, ashLit, lit);
    cc += vec3(1.0, 0.34, 0.10) * smoothstep(0.58, 0.84, n2) * under * 0.16;
    return mix(col, cc, density * 0.86);
}

vec3 applySo2Plume(vec3 col, vec2 uv, float aspect) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    float t = uTime;
    float n1 = fbm2(vec2(p.x * 1.15 + t * 0.012, p.y * 2.4 + 0.8));
    float n2 = fbm2(vec2(p.x * 2.5 - t * 0.02, p.y * 4.4 + n1 * 1.3));
    float n3 = fbm2(vec2(p.x * 5.2 + t * 0.03, p.y * 7.2 - n2 * 0.9));
    float cover = clamp(uCloudCover * 0.72 + 0.18, 0.0, 0.85);
    float plume = smoothstep(0.46 - cover * 0.22, 0.82, n1 * 0.52 + n2 * 0.30 + n3 * 0.18);
    plume *= smoothstep(0.06, 0.24, uv.y) * (1.0 - smoothstep(0.34, 0.62, uv.y));
    vec3 cc = mix(uCloudDark, uCloudLight, clamp(0.48 + 0.52 * n2, 0.0, 1.0));
    cc *= 0.72 + 0.28 * smoothstep(0.10, 0.55, uv.y);
    cc = mix(cc, uSunColor, 0.10 + 0.10 * n1);
    return mix(col, cc, clamp(plume * 0.58, 0.0, 0.72));
}

// 金星：超自转硫酸云幕，纬向细带 + 多级湍流波纹，避免低频云片被放大成椭圆团块/平涂雾面
vec3 applyVenusDeck(vec3 col, vec2 uv, float aspect) {
    float y = clamp(uv.y, 0.0, 1.0);
    vec2 p = vec2(uv.x * aspect, y);
    float superRot = 0.35 + 0.65 * uPhenD.x;
    float shear = sin(p.y * 11.0 + uSpin * 1.6 + uTime * 0.018 * superRot) * 0.085;
    float n1 = fbm2(vec2(p.x * 1.6 + uTime * 0.012 * superRot + shear + uSpin * 0.9,
                         p.y * 7.5 + sin(p.x * 2.3 + uSpin) * 0.26));
    float n2 = fbm2(vec2(p.x * 3.6 - uTime * 0.026 * superRot + n1 * 0.85,
                         p.y * 18.0 + n1 * 2.5));
    float n3 = fbm2(vec2(p.x * 8.0 + uTime * 0.036 * superRot,
                         p.y * 38.0 + n2 * 3.4));
    float band = sin(p.y * 30.0 + n1 * 5.2 + uSpin * 0.6) * 0.5 + 0.5;
    float ripple = sin(p.y * 78.0 + n2 * 6.5 - p.x * 2.2 + uTime * 0.045 * superRot) * 0.5 + 0.5;
    float detail = n1 * 0.44 + n2 * 0.34 + n3 * 0.22;
    float shade = clamp(
        0.42 + 0.22 * (band - 0.5) + 0.09 * (ripple - 0.5) + 0.46 * (detail - 0.5),
        0.0, 1.0
    );
    shade = smoothstep(0.10, 0.92, shade);
    vec3 deck = mix(uCloudDark, uCloudLight, shade);
    float sunSide = exp(-abs((uv.x - uSunPos.x) * aspect) * 1.15);
    deck += uSunColor * (0.05 + 0.13 * sunSide) * smoothstep(0.28, 0.95, shade);
    deck = mix(deck, uHazeColor, smoothstep(0.10, 0.88, y) * 0.34);
    float cover = clamp(0.74 + 0.20 * uCloudCover, 0.0, 0.94);
    return mix(col, deck, cover);
}

vec3 applyExoHaze(vec3 col, vec2 uv, float aspect) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    float t = uTime;
    float side = exp(-distance(uv, uSunPos) * 1.8);
    float band = fbm2(vec2(p.x * 1.05 + t * 0.010, p.y * 3.4 + 0.4));
    float fine = fbm2(vec2(p.x * 2.8 - t * 0.014, p.y * 5.8 + band * 1.1));
    float cover = clamp(uCloudCover * 0.55 + 0.10, 0.0, 0.55);
    float density = smoothstep(0.54 - cover * 0.22, 0.88, band * 0.68 + fine * 0.32);
    density *= (1.0 - smoothstep(0.26, 0.56, uv.y)) * (0.45 + 0.55 * side);
    vec3 cc = mix(uCloudDark, uCloudLight, clamp(0.50 + 0.42 * fine, 0.0, 1.0));
    cc = mix(cc, uSunColor, 0.16 + 0.20 * side);
    return mix(col, cc, clamp(density * 0.46, 0.0, 0.58));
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
    vec2 c = vec2(0.18 + 0.64 * hash21(vec2(slot, 3.1)), 0.17 + 0.09 * hash21(vec2(slot, 7.7)));
    vec2 d = vec2((uvTop.x - c.x) * 1.15, uvTop.y - c.y);
    float r2 = 0.05 + 0.03 * hash21(vec2(slot, 9.4));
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
    vec2 c = vec2(0.18 + 0.64 * hash21(vec2(slot, 3.1)), 0.16 + 0.09 * hash21(vec2(slot, 7.7)));
    float len = 0.18 + 0.11 * hash21(vec2(slot, 11.3));
    float dir = 1.0;
    vec2 p0 = c;
    vec2 p1 = p0 + vec2((hash21(vec2(slot, 17.1)) - 0.5) * 0.070, len * 0.20 * dir);
    vec2 p2 = p1 + vec2((hash21(vec2(slot, 19.3)) - 0.5) * 0.075, len * 0.22 * dir);
    vec2 p3 = p2 + vec2((hash21(vec2(slot, 23.7)) - 0.5) * 0.065, len * 0.20 * dir);
    vec2 p4 = p3 + vec2((hash21(vec2(slot, 27.5)) - 0.5) * 0.060, len * 0.20 * dir);
    vec2 p5 = p4 + vec2((hash21(vec2(slot, 33.1)) - 0.5) * 0.055, len * 0.18 * dir);
    vec2 b1a = p1 + vec2((hash21(vec2(slot, 41.3)) - 0.5) * 0.030, len * 0.12 * dir);
    vec2 b1b = b1a + vec2(((hash21(vec2(slot, 43.9)) - 0.5) * 0.090) + 0.035 * sign(hash21(vec2(slot, 47.1)) - 0.5), len * 0.26 * dir);
    vec2 b2a = p2 + vec2((hash21(vec2(slot, 53.3)) - 0.5) * 0.030, len * 0.10 * dir);
    vec2 b2b = b2a + vec2(((hash21(vec2(slot, 59.7)) - 0.5) * 0.085) - 0.035 * sign(hash21(vec2(slot, 61.9)) - 0.5), len * 0.24 * dir);
    vec2 b3a = p3 + vec2((hash21(vec2(slot, 67.1)) - 0.5) * 0.030, len * 0.09 * dir);
    vec2 b3b = b3a + vec2((hash21(vec2(slot, 71.3)) - 0.5) * 0.075, len * 0.20 * dir);
    float dMain = boltSegDistG(uvTop, p0, p1);
    dMain = min(dMain, boltSegDistG(uvTop, p1, p2));
    dMain = min(dMain, boltSegDistG(uvTop, p2, p3));
    dMain = min(dMain, boltSegDistG(uvTop, p3, p4));
    dMain = min(dMain, boltSegDistG(uvTop, p4, p5));
    float dBranch = boltSegDistG(uvTop, p1, b1a);
    dBranch = min(dBranch, boltSegDistG(uvTop, b1a, b1b));
    dBranch = min(dBranch, boltSegDistG(uvTop, p2, b2a));
    dBranch = min(dBranch, boltSegDistG(uvTop, b2a, b2b));
    dBranch = min(dBranch, boltSegDistG(uvTop, p3, b3a));
    dBranch = min(dBranch, boltSegDistG(uvTop, b3a, b3b));
    float d = min(dMain, dBranch);
    float coreMain = 1.0 - smoothstep(0.00015, 0.0016, dMain);
    float coreBranch = 1.0 - smoothstep(0.00015, 0.0011, dBranch);
    float halo = exp(-d * 120.0) * 0.50 + exp(-d * 32.0) * 0.18 + exp(-d * 10.0) * 0.05;
    float embedTop = smoothstep(0.12, 0.20, uvTop.y);
    return (coreMain * 0.95 + coreBranch * 0.55 + halo * 0.55) * boltEnv * embedTop;
}

// ---------- 极简真实雪花：柔和雪团贴图粒子，数量与参考实现同量级（轻/中/重 ≈ 30/100/200） ----------
vec4 snowLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    // uv.y=0 在屏幕顶部、1 在底部；采样坐标随时间递减才向下飘落（此前写反导致雪向上飘）。
    vec2 p = vec2(uv.x * aspect + uv.y * windSlope * (0.45 + 0.60 * layerF), uv.y);
    float speed = mix(0.055, 0.20, layerF) * (0.55 + 0.65 * intensity);
    p.y -= uTime * speed;
    float scale = mix(24.0, 10.0, layerF);
    float cellsTotal = max(aspect * scale * scale, 1.0);
    float target = mix(7.0, 25.0, layerF) * (0.25 + 1.65 * intensity);
    float density = clamp(target / cellsTotal, 0.004, 0.42);
    vec2 grid = p * scale;
    vec2 cell = floor(grid);
    vec2 f = fract(grid) - 0.5;
    vec4 n1 = texture(uNoiseLut, cell * 0.091 + vec2(layerF * 0.37, 0.11));
    if (n1.z > density) return vec4(0.0);
    vec4 n2 = texture(uNoiseLut, cell * 0.057 + vec2(0.23, layerF * 0.53));
    bool farBand = layerF < 0.34;
    bool nearBand = layerF > 0.74;
    float pick = fract(n2.w * 3.0 + n1.w);
    float cellIdx = 3.0;
    bool bokeh = farBand || pick > 0.62;
    if (nearBand) {
        bokeh = pick > 0.18;
        if (!bokeh) cellIdx = 0.0;
    }
    if (!bokeh) {
        cellIdx = pick < 0.38 ? 0.0 : (pick < 0.68 ? 1.0 : 2.0);
    }
    float sz;
    if (bokeh) sz = nearBand ? mix(0.30, 0.58, n2.x) : (farBand ? mix(0.10, 0.17, n2.x) : mix(0.13, 0.21, n2.x));
    else sz = mix(0.10, 0.17, layerF) * (0.75 + 0.5 * n2.x) * (0.86 + 0.24 * intensity);
    float lim = max(0.0, 1.0 - sz) * 0.5;
    vec2 center = vec2(
        clamp((n1.x - 0.5) * (1.0 - sz) + sin(uTime * 0.75 + n2.y * 6.2832 + cell.y * 0.41) * 0.08, -lim, lim),
        clamp((n1.y - 0.5) * (1.0 - sz), -lim, lim)
    );
    float ang = n2.y * 6.2832 + uTime * mix(0.18, 0.48, layerF) * (pick > 0.5 ? 1.0 : -1.0);
    float ca = cos(ang);
    float sa = sin(ang);
    vec2 rf = mat2(ca, -sa, sa, ca) * (f - center);
    vec2 q = rf / (sz * 0.96) + 0.5;
    if (q.x < 0.0 || q.x > 1.0 || q.y < 0.0 || q.y > 1.0) return vec4(0.0);
    vec2 cellUV = vec2(mod(cellIdx, 2.0), floor(cellIdx / 2.0));
    float texA = texture(uSnowTex, (cellUV + q) * 0.5).a;
    // 近景以柔焦散景为主，中景保留少量细晶体，远景为针尖小点
    float baseA = bokeh
        ? mix(0.32, 0.52, n2.z) * (farBand ? 0.85 : 0.72)
        : mix(0.70, 0.88, n2.z);
    float alpha = texA * baseA * (0.58 + 0.42 * intensity) * mix(1.0, 0.80, layerF);
    if (alpha <= 0.002) return vec4(0.0);
    return vec4(uPrecipColor, alpha);
}

// ---------- 屏幕空间竖轨道雨丝 ----------
vec4 rainLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    vec2 p = vec2(uv.x + (uv.y - 0.5) * windSlope * (0.6 + 0.5 * layerF), uv.y);
    float cols = 42.0;
    float gx = p.x * cols;
    float column = floor(gx);
    float fx = fract(gx) - 0.5;
    vec4 rnd = texture(uNoiseLut, vec2((column + layerF * 31.0) / 64.0, 0.37 + layerF * 0.21));
    vec4 rnd2 = texture(uNoiseLut, vec2((column + layerF * 47.0) / 64.0, 0.71 + layerF * 0.17));
    // 每列两次纵深发射，形成细密且不规则的雨幕
    float rows = 2.0 + floor(layerF * 3.0);
    float speed = mix(0.85, 1.55, layerF) * (0.68 + 0.50 * intensity);
    float sy = fract(p.y * rows - uTime * speed * rows + rnd.x * 3.0);
    float len = mix(0.018, 0.046, layerF) * (0.62 + 0.52 * intensity);
    float syLen = clamp(len * rows, 0.03, 0.72);
    if (sy > syLen) return vec4(0.0);
    float dropOn = step(rnd.w, 0.36 + 0.40 * intensity);
    if (dropOn < 0.5) return vec4(0.0);
    float qy = sy / syLen;
    float xoff = (rnd.y - 0.5) * 0.55;
    // 细雨丝：1.2–2.6px 级别宽度，避免粗大白柱
    float halfW = mix(0.00045, 0.00115, layerF) * (0.72 + 0.42 * intensity);
    float qx = (fx - xoff) / (halfW * 2.0 * cols) + 0.5;
    if (qx < 0.0 || qx > 1.0) return vec4(0.0);
    float texA = texture(uRainTex, vec2(qx, qy)).a;
    // 头亮尾淡的层次：雨滴末端略亮
    float alpha = texA * mix(0.50, 0.32, layerF) * (0.58 + 0.42 * intensity) * (0.72 + 0.28 * rnd2.z);
    if (alpha <= 0.002) return vec4(0.0);
    return vec4(mix(uPrecipColor, vec3(0.80, 0.88, 1.0), 0.25), alpha);
}

// ---------- 特殊材质降水：按真实形态分别着色（玻璃碎片/金属液滴/熔融岩滴/甲烷液滴） ----------
vec4 glassRainLayer(vec2 uv, float aspect, float layerF, float intensity) {
    // HD 189733b 玻璃雨：横向高速风携带的细长玻璃丝与锐利高光，稀疏闪烁
    vec2 p = vec2(uv.x * aspect, uv.y);
    vec2 axis = normalize(vec2(-1.0, mix(0.34, 0.48, layerF)));
    vec2 perp = vec2(-axis.y, axis.x);
    vec2 sp = vec2(dot(p, axis), dot(p, perp));
    float cols = mix(15.0, 10.0, layerF);
    float rows = mix(8.0, 6.0, layerF);
    vec2 g = vec2(sp.x * cols - uTime * mix(1.65, 1.10, layerF), sp.y * rows);
    vec2 cell = floor(g);
    vec2 f = fract(g) - 0.5;
    vec4 r = texture(uNoiseLut, cell * 0.081 + vec2(layerF * 0.29, 0.41));
    if (r.z > 0.30 + 0.45 * intensity) return vec4(0.0);
    f -= (r.xy - 0.5) * vec2(0.45, 0.25);
    // 玻璃雨：大量短而细的横向高速闪丝 + 尖端碎裂高光，不再使用贯穿画面的粗杆
    float len = mix(0.11, 0.25, r.w);
    float wid = mix(0.008, 0.020, r.x) * (0.72 + 0.30 * layerF);
    float band = 1.0 - smoothstep(wid * 0.25, wid, abs(f.y));
    float taper = 1.0 - smoothstep(len * 0.50, len, abs(f.x));
    float head = exp(-abs(f.y) / max(wid * 0.9, 0.001)) * exp(-abs(f.x - 0.18) * 12.0);
    float core = pow(max(0.0, 1.0 - abs(f.y) / max(wid, 0.001)), 3.0)
        * (1.0 - smoothstep(len * 0.18, len, abs(f.x)));
    float alpha = (band * taper * 0.34 + core * 0.52 + head * 0.55) * (0.52 + 0.48 * intensity) * mix(0.90, 0.58, layerF);
    vec3 col = mix(uPrecipColor, vec3(0.94, 0.99, 1.0), 0.62 + 0.30 * core);
    return vec4(col, clamp(alpha, 0.0, 0.86));
}

vec4 ironRainLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    // WASP-76b 铁雨：炽热金属液滴与短促亮拖尾，昼侧风斜落
    vec2 p = vec2(uv.x * aspect + uv.y * windSlope * 0.7, uv.y);
    float cols = mix(13.0, 9.0, layerF);
    float rows = mix(6.0, 4.2, layerF);
    vec2 g = vec2(p.x * cols, p.y * rows - uTime * mix(1.35, 0.95, layerF) * rows);
    vec2 cell = floor(g);
    vec2 f = fract(g) - 0.5;
    vec4 r = texture(uNoiseLut, cell * 0.073 + vec2(layerF * 0.37, 0.19));
    if (r.w > 0.15 + 0.24 * intensity) return vec4(0.0);
    vec2 q = f - vec2((r.x - 0.5) * 0.42, -0.08);
    float head = exp(-(q.x * q.x) / 0.0012 - (q.y * q.y) / 0.0072);
    float tailT = clamp(-q.y / mix(0.16, 0.30, r.z), 0.0, 1.0);
    float tailW = mix(0.026, 0.007, tailT);
    float tail = step(q.y, 0.03) * (1.0 - smoothstep(tailW * 0.35, tailW, abs(q.x))) * (1.0 - tailT * tailT);
    float alpha = (head * 0.86 + tail * 0.42) * (0.55 + 0.45 * intensity) * mix(0.92, 0.60, layerF);
    vec3 col = mix(uPrecipColor, vec3(1.0, 0.95, 0.86), 0.42 + 0.48 * head);
    return vec4(col, clamp(alpha, 0.0, 0.86));
}

vec4 rockRainLayer(vec2 uv, float aspect, float layerF, float intensity, float windSlope) {
    // 熔岩行星岩雨：明亮熔滴核心 + 暗色岩壳感 + 橙色余烬拖尾
    vec2 p = vec2(uv.x * aspect + uv.y * windSlope, uv.y);
    float cols = mix(11.0, 7.0, layerF);
    float rows = mix(5.2, 3.6, layerF);
    vec2 g = vec2(p.x * cols, p.y * rows - uTime * mix(1.20, 0.82, layerF) * rows);
    vec2 cell = floor(g);
    vec2 f = fract(g) - 0.5;
    vec4 r = texture(uNoiseLut, cell * 0.067 + vec2(layerF * 0.31, 0.23));
    if (r.w > 0.18 + 0.34 * intensity) return vec4(0.0);
    vec2 q = f - vec2((r.x - 0.5) * 0.50, -0.10);
    float head = exp(-(q.x * q.x) / 0.0032 - (q.y * q.y) / 0.016);
    float tailT = clamp(-q.y / mix(0.20, 0.42, r.z), 0.0, 1.0);
    float tailW = mix(0.034, 0.008, tailT);
    float tail = step(q.y, 0.03) * (1.0 - smoothstep(tailW * 0.35, tailW, abs(q.x))) * (1.0 - tailT * tailT);
    float ember = exp(-length(vec2(q.x * 9.0, q.y - 0.16)) * 12.0) * 0.35;
    float alpha = (head * 0.92 + tail * 0.56 + ember) * (0.60 + 0.40 * intensity) * mix(0.94, 0.66, layerF);
    vec3 col = mix(uPrecipColor, vec3(1.0, 0.93, 0.72), 0.28 + 0.58 * head);
    return vec4(col, clamp(alpha, 0.0, 0.88));
}

vec4 methaneRainLayer(vec2 uv, float aspect, float layerF, float intensity) {
    // 土卫六甲烷雨：低重力慢速琥珀色液滴，少量较大水滴与柔和高光
    vec2 p = vec2(uv.x * aspect, uv.y);
    float cols = mix(7.5, 5.5, layerF);
    float rows = mix(3.8, 2.8, layerF);
    vec2 g = vec2(p.x * cols, p.y * rows - uTime * mix(0.42, 0.30, layerF) * rows);
    vec2 cell = floor(g);
    vec2 f = fract(g) - 0.5;
    vec4 r = texture(uNoiseLut, cell * 0.077 + vec2(layerF * 0.23, 0.53));
    if (r.w > 0.22 + 0.28 * intensity) return vec4(0.0);
    vec2 q = f - vec2((r.x - 0.5) * 0.45, (r.y - 0.5) * 0.20);
    float rx = mix(0.030, 0.055, r.z);
    float drop = exp(-(q.x * q.x) / (rx * rx) - (q.y * q.y) / (rx * rx * 2.8));
    float rim = exp(-abs(length(vec2(q.x / rx, q.y / (rx * 1.5))) - 1.0) * 8.0) * 0.28;
    float spec = exp(-((q.x + rx * 0.32) * (q.x + rx * 0.32) + (q.y + rx * 0.45) * (q.y + rx * 0.45)) / (rx * rx * 0.11));
    float alpha = (drop * 0.62 + rim + spec * 0.8) * (0.50 + 0.50 * intensity) * mix(0.90, 0.60, layerF);
    vec3 col = mix(uPrecipColor, vec3(1.0, 0.94, 0.72), 0.25 + 0.55 * spec);
    return vec4(col, clamp(alpha, 0.0, 0.82));
}

vec4 applyPrecip(vec2 uv, float aspect) {
    float kind = uPrecip.x;
    if (kind < 0.5 || uPrecip.y <= 0.001) return vec4(0.0);
    float intensity = clamp(uPrecip.y, 0.0, 1.0);
    float layers = clamp(uPrecip.z, 0.0, 5.0);
    if (layers < 0.5) return vec4(0.0);
    vec3 rgb = vec3(0.0);
    float alpha = 0.0;
    for (int i = 0; i < 5; i++) {
        float fi = float(i);
        if (fi >= layers) break;
        float lf = layers > 1.5 ? fi / (layers - 1.0) : 0.35;
        vec2 p = uv + vec2(uSwipeOffset * mix(0.06, 0.20, lf), 0.0);
        vec4 s;
        if (kind < 1.5) {
            s = rainLayer(p, aspect, lf, intensity, uPrecip.w);
        } else if (kind < 2.5) {
            s = snowLayer(p, aspect, lf, intensity, uPrecip.w);
        } else if (kind < 3.5) {
            s = methaneRainLayer(p, aspect, lf, intensity);
        } else if (kind < 4.5) {
            s = ironRainLayer(p, aspect, lf, intensity, uPrecip.w);
        } else if (kind < 5.5) {
            s = rockRainLayer(p, aspect, lf, intensity, uPrecip.w);
        } else {
            s = glassRainLayer(p, aspect, lf, intensity);
        }
        s.a *= layerPresence(lf);
        rgb = rgb * (1.0 - s.a) + s.rgb * s.a;
        alpha = alpha + s.a * (1.0 - alpha);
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
    float visibleWeight = 0.0;
    vec2 fp = vec2(uv.x * aspect * 2.4 + uTime * 0.012, y * 4.2);
    for (int i = 0; i < 6; i++) {
        if (i >= uFogSteps) break;
        float depth = float(i + 1) / float(uFogSteps);
        float visible = weight * layerPresence(depth);
        band += texture(uNoiseLut, fp + vec2(uSwipeOffset * depth * 0.16, 0.0)).r * visible;
        visibleWeight += visible;
        norm += weight;
        fp = fp * 1.73 + vec2(0.13, 0.29);
        weight *= 0.55;
    }
    band /= max(visibleWeight, 0.0001);
    float fogPresence = visibleWeight / max(norm, 0.0001);
    float heightFog = smoothstep(0.30, 0.95, y) * (0.55 + 0.45 * band);
    float mie = exp(-abs((uv.x - uSunPos.x) * aspect) * 2.0) * (0.35 + 0.65 * horizon);
    vec3 fogCol = mix(uHazeColor, uSunColor, 0.25 * mie);
    float amt = clamp(heightFog * uHazeDensity * 0.55, 0.0, 0.86);
    col = mix(col, fogCol, amt * fogPresence);
    col += uHazeColor * mie * uHazeDensity * 0.20 * horizon * fogPresence;
    return col;
}

// ---------- 气态行星：全屏气体云顶（无太阳/无星空/无地平线） ----------
vec3 gasDeckScene(vec2 uv, float aspect, float t) {
    // 统一世界坐标：卡片宽幅与竖屏首页以同一经度/纬度带为中心，卡片显示更多经度、特征尺寸一致。
    float y = clamp(uv.y, 0.0, 1.0);
    float worldCenterX = 0.64 * 0.4615;
    vec2 p = vec2((uv.x - 0.5) * aspect + worldCenterX, y);
    vec2 phys = p;
    float flow = uSpin * 1.6 + t * 0.006;
    float nLow = fbm2(vec2(p.x * 1.25 + flow, p.y * 4.8 + sin(p.x * 2.4) * 0.65));
    float nMid = fbm2(vec2(p.x * 2.60 - flow * 1.4, p.y * 10.5 + nLow * 1.9));
    float bandMain = sin(y * 24.0 + nLow * 5.2 + uSpin * 0.35) * 0.5 + 0.5;
    float bandFine = sin(y * 64.0 + nMid * 6.0 + uSpin * 0.8) * 0.5 + 0.5;
    float shade = 0.50 + 0.40 * (bandMain - 0.5) + 0.20 * (bandFine - 0.5) + 0.30 * (nLow - 0.5) + 0.14 * (nMid - 0.5);
    shade = smoothstep(0.12, 0.88, clamp(shade, 0.0, 1.0));
    vec3 base = mix(uTop, uBottom, smoothstep(0.0, 1.0, y));
    vec3 zone = mix(uCloudDark, uCloudLight, shade);
    vec3 col = mix(base, zone, 0.92);
    float belt = sin(y * 15.0 + nLow * 2.8 + 0.7) * 0.5 + 0.5;
    col *= 1.0 - 0.20 * smoothstep(0.52, 0.86, belt);
    float zonal = fbm2(vec2(p.x * 0.65 + flow * 0.6, y * 26.0 + nLow * 3.2));
    col *= 0.90 + 0.20 * smoothstep(0.30, 0.74, zonal);
    // 沿纬向的细丝卷云拖尾
    float wisp = fbm2(vec2(p.x * 2.2 + nMid * 0.8 - flow * 2.0, y * 38.0 + nLow * 5.0));
    col += uCloudLight * 0.10 * smoothstep(0.62, 0.86, wisp) * (0.4 + 0.6 * shade);

    if (uDeckStyle < 0.5) {
        // 木星：大红斑 + 白色椭圆风暴 + 带间暗纹（按物理宽高比定位，宽幅卡片不拉成胶囊）
        vec2 sp = vec2(
            (phys.x - 0.64 * 0.4615) / (0.135 * 0.4615),
            (phys.y - 0.52) / 0.085
        );
        float sd = length(sp);
        float swirl = fbm2(vec2(atan(sp.y, sp.x) * 1.8 - sd * 4.2 + t * 0.12, sd * 5.5 + y * 9.0));
        float spot = smoothstep(1.0, 0.32, sd);
        col = mix(col, mix(vec3(0.52, 0.18, 0.10), vec3(0.96, 0.60, 0.34), swirl), spot * 0.90);
        col = mix(col, vec3(0.99, 0.90, 0.74), smoothstep(1.06, 0.80, sd) * smoothstep(0.38, 0.78, sd) * 0.32);
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            vec2 op = vec2(
                (phys.x - (0.18 + fi * 0.21) * 0.4615) / (0.060 * 0.4615),
                (phys.y - (0.40 + fi * 0.055)) / 0.026
            );
            float os = smoothstep(1.0, 0.25, length(op));
            col = mix(col, vec3(0.95, 0.91, 0.82), os * 0.55 * (0.65 + 0.35 * sin(fi * 2.3 + t * 0.2)));
        }
        float festoon = sin(y * 46.0 + nMid * 9.0 + uv.x * 9.0 + uSpin) * 0.5 + 0.5;
        col *= 0.90 + 0.16 * festoon;
    } else if (uDeckStyle == 1.0) {
        // 土星：细密带纹 + 横贯天空的光环与卡西尼缝
        col *= 0.94 + 0.14 * (bandMain - 0.5);
        float rx = uv.x - 0.46;
        float ry = 0.285 + 0.42 * rx * rx;
        float rdist = uv.y - ry;
        float ring = smoothstep(0.034, 0.012, abs(rdist)) * (0.60 + 0.22 * sin(uv.x * 18.0 + uSpin));
        float gap = smoothstep(0.012, 0.004, abs(rdist + 0.014));
        ring *= 1.0 - 0.72 * gap;
        col += vec3(0.94, 0.86, 0.70) * ring * 0.72;
        col += vec3(1.0, 0.93, 0.78) * smoothstep(0.010, 0.002, abs(rdist - 0.028)) * 0.22;
    } else if (uDeckStyle == 2.0 || uDeckStyle == 3.0) {
        // 天王星/海王星：窄带 + 大暗斑与亮云
        col *= 0.88 + 0.20 * (bandMain - 0.5);
        vec2 dp = vec2(
            (phys.x - 0.66 * 0.4615) / (0.120 * 0.4615),
            (phys.y - 0.50) / 0.070
        );
        float dd = length(dp);
        float swirl = fbm2(vec2(atan(dp.y, dp.x) * 2.2 + t * 0.08, dd * 5.2));
        col = mix(col, uCloudDark * 0.50, smoothstep(1.0, 0.25, dd) * (0.68 + 0.32 * swirl) * 0.82);
        vec2 lp = vec2(
            (phys.x - 0.56 * 0.4615) / (0.042 * 0.4615),
            (phys.y - 0.42) / 0.020
        );
        col += vec3(0.88, 0.95, 1.0) * smoothstep(1.0, 0.2, length(lp)) * 0.42;
    } else {
        // 热木星：高对比条带 + 炽热亮斑
        col *= 0.86 + 0.28 * (bandMain - 0.5);
        vec2 hp = vec2(
            (phys.x - 0.60 * 0.4615) / (0.110 * 0.4615),
            (phys.y - 0.52) / 0.080
        );
        float hd = length(hp);
        float swirl = fbm2(vec2(atan(hp.y, hp.x) * 2.2 - t * 0.12, hd * 4.8));
        col = mix(col, uSunColor, smoothstep(1.0, 0.25, hd) * (0.36 + 0.32 * swirl));
    }

    // 临边昏暗 + 太阳方向的漫射明暗（不绘制太阳本体）
    float limb = 1.0 - 0.34 * smoothstep(0.55, 1.0, uv.y) - 0.20 * smoothstep(0.12, 0.0, uv.y);
    vec2 sd = vec2((uv.x - uSunPos.x) * aspect, (y - uSunPos.y) * 0.7);
    float diffuse = exp(-dot(sd, sd) * 1.6);
    col *= limb;
    col += uSunColor * diffuse * 0.10;
    // 云顶望向天空：宿主恒星只显示微小锐利亮星与柔光，仍保持全屏气体、无地平线/星空
    if (uSunVisible > 0.5) {
        // 近距热木星宿主恒星角直径远大于太阳系行星：保留锐利核心但增强冕光，避免像扁平月亮
        float huge = smoothstep(1.0, 4.0, uSunAngularDeg);
        col = addSunDisc(col, uv, aspect, mix(0.24, 0.46, huge), 0.96, mix(0.42, 1.05, huge), 0.95);
    }
    if (uLightning > 0.01) {
        float sulfuricMask = step(0.5, uPhenB.z);
        col += vec3(0.84, 0.91, 1.0) * lightningFlashG(uv, uTime, 1.0) * (0.95 - 0.35 * sulfuricMask) * uLightning;
        col += vec3(0.93, 0.97, 1.0) * lightningBoltG(uv, uTime, 1.0) * (1.10 * (1.0 - sulfuricMask)) * uLightning;
    }
    return col;
}

void main() {
    vec2 raw = clamp(vUv, 0.0, 1.0);
    vec2 uv = vec2(raw.x, 1.0 - raw.y);
    float aspect = uAspect;
    float y = uv.y;

    // 已彻底溶解的屏幕下部只需内容底色。两次绘制都跳过不可见的云、雨雪和噪声采样。
    vec3 scrim = y < 0.5
        ? mix(uContentTop, uContentMid, clamp(y / 0.5, 0.0, 1.0))
        : mix(uContentMid, uContentBottom, clamp((y - 0.5) / 0.5, 0.0, 1.0));
    if (uFullBleed > 0.5 && y >= max(uFadeEnd, uFadeStart + 0.0001)) {
        fragColor = vec4(scrim, 1.0);
        return;
    }

    // 滚动视差：仅小幅偏移场景采样坐标，不重建 Surface。
    vec2 sceneUv = vec2(uv.x + uSwipeOffset * 0.085, clamp(uv.y + uParallax, 0.0, 1.0));
    vec3 col;

    if (uMode > 2.5 && uMode < 3.5) {
        col = sunPhotosphere(sceneUv, aspect, uTime);
    } else if (uMode > 3.5) {
        col = deepSpaceScene(sceneUv, aspect, uTime, uMode);
    } else if (uSkyVisibility > 2.5 && uSkyVisibility < 3.5) {
        col = gasDeckScene(sceneUv, aspect, uTime);
    } else {
        float sy = sceneUv.y;
        bool airless = uSkyVisibility > 0.5 && uSkyVisibility < 1.5;
        bool hazy = uSkyVisibility > 1.5 && uSkyVisibility < 2.5;
        if (airless) {
            col = mix(uTop * 0.18, vec3(0.006, 0.008, 0.015), smoothstep(0.0, 0.85, sy));
        } else {
            col = sy < 0.52 ? mix(uTop, uMid, sy / 0.52) : mix(uMid, uBottom, (sy - 0.52) / 0.48);
        }
        float atmosphere = (uMode < 0.5 && !airless) ? 1.0 : 0.0;
        float horizon = pow(1.0 - clamp(sy, 0.0, 1.0), 2.4);
        float sunSide = exp(-abs((sceneUv.x - uSunPos.x) * aspect) * 2.4);
        // 大气前向散射与空气透视
        col += uHazeColor * horizon * atmosphere * (0.05 + 0.22 * uHazeDensity) * (0.45 + 0.55 * sunSide);
        col = mix(col, uHazeColor, horizon * atmosphere * (0.03 + 0.12 * uHazeDensity) * (0.4 + 0.6 * sunSide));
        float hazeBand = smoothstep(0.34, 0.86, sy) * (1.0 - smoothstep(0.92, 1.0, sy));
        col = mix(col, uHazeColor, hazeBand * (0.04 + 0.22 * uDust) * atmosphere);
        if (hazy) {
            col = mix(col, uHazeColor, 0.30 + 0.16 * smoothstep(0.10, 0.80, sy));
        }

        // 太阳：统一按天体实际视直径绘制（通用光照天体，不再依赖天文高度角决定是否出现）
        float sunVis = (hazy ? 0.90 : mix(0.80, 1.0, uDaylight)) * (1.0 - 0.45 * uDust);
        float preBig = smoothstep(1.0, 2.5, uSunAngularDeg);
        if (airless) {
            col = addSunDisc(col, sceneUv, aspect, 0.10, mix(1.0, 0.78, preBig), 0.42, sunVis);
        } else if (!hazy) {
            col = addSunDisc(col, sceneUv, aspect, mix(0.32, 0.58, preBig), mix(1.0, 0.46, preBig), 0.55, sunVis * (1.0 - 0.25 * uDust));
        }
        if (uShowMoon > 0.5) {
            vec2 md = vec2((sceneUv.x - uMoonPos.x) * aspect, sy - uMoonPos.y);
            float mdist = length(md);
            float theta = uMoonPhase * 6.2831853;
            vec3 moonL = vec3(sin(theta), 0.0, cos(theta));
            vec2 mn = md / max(mdist, 0.0001);
            float nz = sqrt(max(1.0 - (mdist * mdist) / (0.032 * 0.032), 0.0));
            float moonLit = clamp(dot(vec3(mn * (mdist / 0.032), nz), moonL), 0.0, 1.0);
            float moonDisc = (1.0 - smoothstep(0.030, 0.034, mdist)) * discPresence();
            col = mix(col, mix(vec3(0.035, 0.045, 0.075), vec3(1.0, 0.98, 0.92), smoothstep(0.02, 0.85, moonLit)), moonDisc);
        }
        // 火星蓝调日落
        if (uPhenA.x > 0.01) {
            float bd2 = dot(vec2((sceneUv.x - uSunPos.x) * aspect, sy - uSunPos.y), vec2((sceneUv.x - uSunPos.x) * aspect, sy - uSunPos.y));
            col += vec3(0.42, 0.60, 1.0) * exp(-bd2 * 18.0) * 0.38 * uPhenA.x * atmosphere;
            col = mix(col, vec3(0.70, 0.84, 1.0), smoothstep(0.020, 0.004, bd2) * 0.52 * uPhenA.x * atmosphere);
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

        // 真实云型主图：开放天空与浓霾天体可见云层；真空天体与气态行星不叠加云图
        if (uSkyVisibility < 2.5 && !airless) {
            vec3 clearSky = col;
            if (uCloudMorph > 1.5 && uCloudMorph < 2.5) {
                col = applyAshCloud(col, sceneUv, aspect);
            } else if (uCloudMorph > 2.5 && uCloudMorph < 3.5) {
                col = applySo2Plume(col, sceneUv, aspect);
            } else if (uCloudMorph > 3.5 && uCloudMorph < 4.5) {
                col = applyExoHaze(col, sceneUv, aspect);
            } else if (uCloudMorph > 4.5) {
                col = applyVenusDeck(col, sceneUv, aspect);
            } else {
                col = applyCloudBank(col, sceneUv, aspect);
            }
            if (uCloudMorph > 1.5) {
                col = mix(clearSky, col, layerPresence(0.55));
            }
            float trans = clamp(1.0 - 0.82 * uCloudCover, 0.0, 1.0);
            float bigSun = smoothstep(0.8, 2.0, uSunAngularDeg);
            // 云后光感：巨恒星（近距系外/熔岩行星）保持耀眼核心与强冕光；地球小雨日只保留克制光晕
            float postDisc = hazy ? 0.48 : mix(0.14, 0.80, bigSun);
            float postGlow = (hazy ? 0.90 : mix(0.40, 1.05, bigSun)) * (0.35 + 0.65 * trans);
            col = addSunDisc(
                col, sceneUv, aspect,
                hazy ? 1.55 : mix(0.78, 0.62, bigSun),
                postDisc,
                postGlow,
                sunVis
            );
        }
        // 雷暴闪电：云底先被照亮，再绘制分形主干与多级柔光（位于云层之上、降水之下；金星放电只闪不画主干）
        if (uLightning > 0.01) {
            float sulfuricMask = step(0.5, uPhenB.z);
            float flashK = mix(0.95, 0.60, sulfuricMask);
            float boltK = 1.10 * (1.0 - sulfuricMask);
            float flash = lightningFlashG(sceneUv, uTime, 1.0);
            col += vec3(0.80, 0.88, 1.0) * flash * flashK * uLightning;
            col += vec3(0.52, 0.60, 0.76) * flash * 0.12 * uLightning;
            col += vec3(0.93, 0.97, 1.0) * lightningBoltG(sceneUv, uTime, 1.0) * boltK * uLightning;
        }
    }

    // 降水（所有档位共用同一着色器，仅层数裁剪；始终位于文字下方）
    vec4 precip = applyPrecip(sceneUv, aspect);
    col = col * (1.0 - precip.a) + precip.rgb;

    // 气雾
    col = applyFog(col, sceneUv, aspect);

    // 曝光、抖动与底部过渡。
    // uFullBleed=1（live 主窗口，小米式一体过渡）：天空按滚动深度溶解进内容背景渐变后，
    // 整屏保持不透明、由 GL 继续绘制内容背景（含抖动防 banding）——不再回落 alpha=0
    // 露出 Compose 双源背景，色差接缝从构造上消失。
    // uFullBleed=0（离屏定格帧）：同一 scrim 溶解曲线 + alpha 渐隐语义，供横滑跟手背景/转场自由组合。
    // 两个分支的 RGB 必须逐点一致（同 mix(scrim, col, 1-dissolve)），交接帧才无亮度/色阶跳变。
    col *= uExposure;
    col += dither8(gl_FragCoord.xy) / 255.0;
    float fadeEnd = max(uFadeEnd, uFadeStart + 0.0001);
    float dissolve = smoothstep(uFadeStart, fadeEnd, y);
    if (uFullBleed > 0.5) {
        col = mix(scrim, col, 1.0 - dissolve);
        fragColor = vec4(clamp(col, 0.0, 1.0), 1.0);
    } else {
        float fade = 1.0 - dissolve;
        col = mix(scrim, col, 1.0 - dissolve);
        fragColor = vec4(clamp(col, 0.0, 1.0) * fade, fade);
    }
}
"""
}
