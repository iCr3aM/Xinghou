package com.xinghou.core.weatherscene.gl

/**
 * 新气候展示引擎单通道 GLSL ES 3.00 着色器：
 * 环境光/局部介质 → 预烘焙云切片 billboard → 气雾 → 屏幕空间八边形雪/竖轨道雨 → 特殊现象 → 淡出/抖动。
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
precision highp int;
in vec2 vUv;
out vec4 fragColor;

uniform vec2 uResolution;
uniform float uTime;
uniform float uSwipeOffset;
uniform float uAspect;
uniform vec2 uSceneWindow;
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
uniform float uScintillation;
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

// 连续场只用整型格点。相邻单元的共享角点必须逐位相同，不能让浮点乘加误差经 fract 放大。
float latticeValue(ivec2 cell) {
    uvec2 k = uvec2(cell);
    uint h = (k.x * 0x9e3779b1u) ^ (k.y * 0x85ebca77u) ^ 0xc2b2ae3du;
    h = (h ^ (h >> 16u)) * 0x7feb352du;
    h = (h ^ (h >> 15u)) * 0x846ca68bu;
    h ^= h >> 16u;
    return float(h >> 8u) * (1.0 / 16777216.0);
}

float vnoise(vec2 p) {
    ivec2 i = ivec2(floor(p));
    vec2 f = p - vec2(i);
    f = f * f * f * (f * (f * 6.0 - 15.0) + 10.0);
    float a = latticeValue(i);
    float b = latticeValue(i + ivec2(1, 0));
    float c = latticeValue(i + ivec2(0, 1));
    float d = latticeValue(i + ivec2(1, 1));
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

// 只有大气光路才会闪烁。位置、亮度、色温与时间噪声各用独立种子，不重抽星位。
vec3 starfield(vec2 p, float t, float threshold, float air, float low) {
    vec2 cell = floor(p);
    if (hash21(cell) < threshold) return vec3(0.0);
    vec2 jitter = vec2(hash21(cell + 3.13), hash21(cell + 41.7)) - 0.5;
    vec2 q = fract(p) - 0.5 - jitter * 0.48;
    float flux = pow(hash21(cell + 19.4), 2.8);
    vec3 tint = mix(vec3(0.74, 0.85, 1.0), vec3(1.0, 0.87, 0.70), hash21(cell + 16.9));
    float gain = 1.0;
    if (air > 0.0) {
        float seed = hash21(cell + 15.1);
        float clock = t * (1.6 + 2.9 * seed);
        float slow = vnoise(vec2(clock, seed * 317.0));
        float fast = vnoise(vec2(clock * 2.73, seed * 853.0));
        float variation = (slow - 0.5) * 1.25 + (fast - 0.5) * 0.75;
        gain += variation * air * mix(0.46, 0.91, low);
    }
    float d2 = dot(q, q);
    float width = 0.072 + 0.058 * flux;
    float core = exp(-d2 / (width * width));
    float halo = exp(-d2 * 47.0) * flux * 0.15;
    return tint * (core + halo) * (0.44 + 0.69 * flux) * gain;
}

float dither8(vec2 fc) {
    vec2 p = mod(floor(fc), 4.0);
    return (mod(p.x * 2.0 + p.y * 3.0, 4.0) + 0.5) / 4.0 - 0.5;
}

// 只有大尺度照度梯度，不塑造发光体的轮廓、表面或星芒。
vec3 skyIrradiance(vec2 uv, float aspect) {
    vec2 s = (uv - uSunPos) * vec2(aspect, 0.68);
    float incident = uSunVisible * uIllumIntensity * (uDaylight + 0.20 * uTwilight);
    float spread = max(1.0, uIllumHalo) + 0.12 * uSunAngularDeg;
    vec3 light = uSunColor * exp(-dot(s, s) * 8.0 / spread) * incident * 0.15;
    if (uShowMoon > 0.5) {
        float phase = 0.5 - 0.5 * cos(uMoonPhase * 6.2831853);
        vec2 m = (uv - uMoonPos) * vec2(aspect, 0.64);
        light += vec3(0.48, 0.65, 1.0) * (phase + 0.05 * uEarthshine) * uNight * exp(-dot(m,m) * 6.0) * 0.065;
    }
    return light;
}

float layerPresence(float nearDepth);

// 视点在色球与低日冕交界，y 向下。暖色为 EUV 结构的伪彩映射；不是可见光照片。
// 只采样穿出视野的局部磁束，以束法线距离定位纤维，以切向坐标输运亮结与回落物质。
vec3 solarEnvelope(vec2 uv, float aspect, float t) {
    float activity = uPhenD.z;
    vec2 p = vec2((uv.x - 0.5) * aspect, uv.y);
    float farMist = fbm2(p * vec2(5.4, 3.2) + vec2(0.014, 0.048) * t);
    float shear = fbm2(p * 9.5 + vec2(farMist, t * 0.085));
    float hot = smoothstep(0.22, 0.80, farMist * 0.66 + shear * 0.34 + p.y * 0.19);
    vec3 col = mix(vec3(0.074, 0.014, 0.033), vec3(0.55, 0.126, 0.034), hot);
    // 共享分类中的白矮星只留冷色漫射，不借用太阳的喷发。
    if (activity <= 0.0) return mix(vec3(0.03,0.08,0.16), vec3(0.58,0.77,0.94), hot);
    float warp = (shear - 0.5) * 0.038 + (farMist - 0.5) * 0.056;
    float fire = 0.0;
    for (int i = 0; i < 3; i++) {
        if (i == 2 && uLite > 0.5) break;
        float layer = float(i);
        float side = i == 1 ? -1.0 : 1.0;
        float life = 0.5 + 0.5 * sin(t * (0.51 + layer * 0.21) + layer * 3.6);
        float x = side * (p.x + uSwipeOffset * 0.035 * layer) - 0.075 + layer * 0.078;
        float rise = (0.045 + 0.12 * activity) * life;
        float k = 2.4 + layer * 1.8;
        float height = 0.17 + layer * 0.104 - rise + k * x * x;
        float normal = (p.y - height) * inversesqrt(1.0 + 4.0 * k * k * x * x) + warp;
        float axis = x + x * abs(x) * k;
        float flow = t * (0.09 + layer * 0.034);
        float bend = vnoise(vec2(axis * 12.0 - flow, normal * 24.0)) - 0.5;
        float strand = normal + bend * 0.012;
        float threads = vnoise(vec2(axis * 3.2 - flow, strand * 310.0 + layer * 80.0));
        // 按目标像素覆盖的世界宽度压低亚像素细丝，窄卡片也保留喷发轮廓。
        threads = mix(threads, 0.5, smoothstep(0.45, 1.3, 310.0 * uSceneWindow.y / uResolution.y));
        float pulse = vnoise(vec2(axis * 20.0 - flow * 9.0, strand * 72.0));
        float veil = exp(-abs(strand) * 30.0);
        float knots = smoothstep(0.56, 0.92, vnoise(vec2(abs(axis) * 32.0 - flow * 14.0, strand * 142.0)));
        // 冷却的致密团块沿两侧回落，在热束前形成吸收暗结而非额外闪光。
        float beam = veil * (0.12 + 1.8 * threads * threads * (0.23 + pulse)) * (1.0 - knots * 0.76);
        fire += beam * (0.30 + 0.64 * life) * layerPresence(layer * 0.43);
    }
    // 近处针状喷流，独立的寿命和速度；并非从一颗球的边沿向外放射。
    vec2 jet = vec2(p.x + 0.26 * p.y + warp * 1.4 + uSwipeOffset * 0.095, p.y);
    float plume = vnoise(vec2(jet.x * 23.0, t * 0.42));
    float tip = 0.46 - plume * (0.14 + activity * 0.29);
    float spray = vnoise(jet * vec2(182.0, 14.0) + vec2(0.0, t * (0.80 + activity)));
    fire += smoothstep(tip - 0.11, tip + 0.15, jet.y) * (0.18 + 1.4 * spray * spray) * plume * layerPresence(0.98);
    fire *= 0.72 + 0.68 * activity;
    col += vec3(0.92, 0.32, 0.052) * fire + vec3(0.16, 0.34, 0.21) * fire * fire;
    return 1.0 - exp(-col * vec3(1.55, 1.37, 1.12));
}


vec3 deepSpaceScene(vec2 uv, float aspect, float t, float mode) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    if (mode > 7.5) {
        vec3 col = mix(uTop * 0.42, uBottom * 0.30, smoothstep(0.0, 0.95, uv.y));
        vec2 g = vec2(p.x * 26.0 + sin(p.y * 3.0 + t * 0.23) * 0.45, p.y * 20.0 - t * 0.48);
        vec2 cell = floor(g);
        vec2 f = fract(g) - 0.5;
        vec2 off = (vec2(hash21(cell + 3.1), hash21(cell + 7.7)) - 0.5) * 0.62;
        float dist = length(f - off);
        float seed = hash21(cell + 11.3);
        float size = 0.018 + 0.030 * hash21(cell + 5.9);
        float snow = 1.0 - smoothstep(0.0, size, dist);
        float drift = vnoise(vec2(seed * 136.0, t * 0.28));
        col += uCloudColor * snow * step(0.70, seed) * (0.07 + 0.13 * drift);
        float sparkle = (1.0 - smoothstep(0.0, 0.075, dist)) * step(0.992, seed);
        col += vec3(0.30, 0.72, 0.80) * sparkle * (0.6 * smoothstep(0.52, 0.88, vnoise(vec2(seed * 815.0, t * 0.8))));
        col += uCloudColor * fbm2(vec2(p.x * 1.6 + t * 0.04, p.y * 2.4)) * 0.025;
        col *= mix(0.70, 1.0, smoothstep(0.0, 0.45, uv.y));
        col *= mix(0.65, 1.0, (1.0 - smoothstep(0.52, 1.0, uv.y)));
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
        col += starfield(p * 150.0, t, 0.98, 0.0, 0.0) * (0.68 + 0.48 * lane) * (1.0 - darkLane * 0.5);
        col += starfield(p * 87.0 + 31.7, t, 0.975, 0.0, 0.0) * 0.87;
        return col;
    }
    // 不展示中心天体。激波、恒星风、磁层和吸积流都从画外穿过观察者视野。
    vec2 q = vec2((uv.x - 0.5) * aspect, uv.y);
    vec3 col = mix(uTop, uMid, smoothstep(0.0, 0.86, q.y)) * 0.64;
    if (mode > 5.5) {
        float field = q.x + 0.38 * q.y - 0.09 * sin(q.y * 6.3 + t * 0.38);
        float ripple = vnoise(vec2(field * 16.0, q.y * 4.0 - t * 0.22));
        float threads = vnoise(vec2(field * 140.0 + ripple * 3.0, q.y * 8.0 - t * 1.3));
        float pulse = smoothstep(0.42, 0.89, vnoise(vec2(t * 0.73, field * 5.0)));
        return col + vec3(0.36, 0.69, 1.0) * ripple * ripple * (0.26 + pulse) * (0.3 + threads);
    }
    if (mode > 4.5) {
        float drift = q.y + t * 0.022 + q.x * 0.36;
        float knots = fbm2(vec2(q.x * 8.0, drift * 5.0));
        float front = drift + knots * 0.14;
        float shell = vnoise(vec2(q.x * 5.0, front * 31.0));
        float shocks = exp(-abs(shell - 0.56) * 32.0) * smoothstep(0.21, 0.74, knots);
        vec3 gas = mix(vec3(1.0, 0.27, 0.09), vec3(0.28, 0.69, 1.0), smoothstep(0.38, 0.66, knots));
        if (uPhenD.w > 0.5) return col + gas * (shocks * 0.70 + shell * 0.19);
        float wind = fbm2(vec2(q.x * 48.0 + knots * 4.0, drift * 3.2 + t * 0.17));
        return col + vec3(1.0, 0.48, 0.20) * wind * wind * (0.5 + knots);
    }
    float stream = q.y - 0.32 * q.x + sin(q.x * 5.5 + t * 0.19) * 0.045;
    float shear = fbm2(vec2(q.x * 3.8 - t * 0.16, stream * 14.0));
    float threads = vnoise(vec2(q.x * 16.0 - t * 1.5, stream * 136.0 + shear * 6.0));
    float emission = smoothstep(0.20, 0.88, shear) * (0.32 + threads * 0.62);
    return col + mix(vec3(1.0, 0.24, 0.08), vec3(1.0, 0.88, 0.55), emission) * emission;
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
        float drift = uTime * lb.y * (0.86 + 0.14 * fi);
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
        float density = clamp(tex.a * tex.b * (0.82 + 0.30 * tex2.b) * la.w, 0.0, 1.0);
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
    float n1 = fbm2(vec2(p.x * 1.15 + t * 0.012, p.y * 2.4 + t * 0.095));
    float n2 = fbm2(vec2(p.x * 2.5 - t * 0.02, p.y * 4.4 + t * 0.18 + n1 * 1.3));
    float n3 = fbm2(vec2(p.x * 5.2 + t * 0.03, p.y * 7.2 + t * 0.33 - n2 * 0.9));
    float cover = clamp(uCloudCover * 0.72 + 0.18, 0.0, 0.85);
    float plume = smoothstep(0.46 - cover * 0.22, 0.82, n1 * 0.52 + n2 * 0.30 + n3 * 0.18);
    plume *= smoothstep(0.06, 0.24, uv.y) * (1.0 - smoothstep(0.34, 0.62, uv.y));
    vec3 cc = mix(uCloudDark, uCloudLight, clamp(0.48 + 0.52 * n2, 0.0, 1.0));
    cc *= 0.72 + 0.28 * smoothstep(0.10, 0.55, uv.y);
    cc = mix(cc, uSunColor, 0.10 + 0.10 * n1);
    return mix(col, cc, clamp(plume * 0.58 * uPhenB.y, 0.0, 0.72));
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
    vec2 p = vec2(uv.x * aspect - uv.y * windSlope * (0.45 + 0.60 * layerF), uv.y);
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
    vec2 p = vec2(uv.x - (uv.y - 0.5) * windSlope * (0.6 + 0.5 * layerF), uv.y);
    float cols = 42.0;
    float gx = p.x * cols;
    float column = floor(gx);
    float fx = fract(gx) - 0.5;
    vec4 rnd = texture(uNoiseLut, vec2((column + layerF * 31.0) / 64.0, 0.37 + layerF * 0.21));
    vec4 rnd2 = texture(uNoiseLut, vec2((column + layerF * 47.0) / 64.0, 0.71 + layerF * 0.17));
    // 每列两次纵深发射，形成细密且不规则的雨幕
    float rows = 2.0 + floor(layerF * 3.0);
    float speed = mix(0.85, 1.55, layerF) * (0.68 + 0.50 * intensity);
    float track = p.y * rows - uTime * (speed * (0.83 + 0.34 * rnd2.x)) * rows + rnd.x * 3.0;
    float sy = fract(track);
    float len = mix(0.018, 0.046, layerF) * (0.62 + 0.52 * intensity);
    float syLen = clamp(len * rows, 0.03, 0.72);
    if (sy > syLen) return vec4(0.0);
    float dropOn = step(hash21(vec2(column, floor(track) + layerF)), 0.36 + 0.40 * intensity);
    if (dropOn < 0.5) return vec4(0.0);
    float qy = sy / syLen;
    float xoff = (hash21(vec2(column + 7.4, floor(track))) - 0.5) * 0.55;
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
    vec2 p = vec2(uv.x * aspect - uv.y * windSlope * 0.7, uv.y);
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
    vec2 p = vec2(uv.x * aspect - uv.y * windSlope, uv.y);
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
    float horizon = smoothstep(0.04, 0.64, y);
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
    float heightFog = smoothstep(0.03, 0.62, y) * (0.50 + 0.50 * band);
    float mie = exp(-abs((uv.x - uSunPos.x) * aspect) * 2.0) * (0.35 + 0.65 * horizon);
    vec3 fogCol = mix(uHazeColor, uSunColor, 0.25 * mie);
    float amt = clamp(heightFog * uHazeDensity * 0.55, 0.0, 0.86);
    col = mix(col, fogCol, amt * fogPresence);
    col += uHazeColor * mie * uHazeDensity * 0.08 * horizon * uDaylight * fogPresence;
    return col;
}

// ---------- 气态行星：全屏气体云顶（无太阳/无星空/无地平线） ----------
vec3 gasDeckScene(vec2 uv, float aspect, float t) {
    // 统一世界坐标：卡片宽幅与竖屏首页以同一经度/纬度带为中心，卡片显示更多经度、特征尺寸一致。
    float y = clamp(uv.y, 0.0, 1.0);
    float worldCenterX = 0.64 * 0.4615;
    vec2 p = vec2((uv.x - 0.5) * aspect + worldCenterX, y);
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

    // 位于风切变层中，不从轨道俯视一个完整大红斑、暗斑、环系或热斑。
    // 用连续笛卡尔域扭曲替代 atan 极角噪声，消除赤道带 ±π 分支切线。
    float zonalSpeed = (uDeckStyle == 3.0 ? 0.095 : 0.051);
    float shear = sin(y * 15.0 + nLow * 2.2);
    vec2 jet = vec2(p.x * 3.7 - t * zonalSpeed * 2.0, y * 18.0 + 1.6 * nMid + shear);
    float cloud = vnoise(jet + vec2(nLow * 2.4, wisp * 1.3));
    float eddy = vnoise(vec2(p.x * 7.2 + cloud * 3.6 + t * zonalSpeed, y * 34.0 + nMid * 4.0));
    float curl = smoothstep(0.36, 0.76, cloud * 0.67 + eddy * 0.33);
    if (uDeckStyle < 0.5) {
        vec3 red = mix(vec3(0.52, 0.18, 0.10), vec3(1.0, 0.72, 0.49), eddy);
        col = mix(col, red, curl * belt * 0.69);
    } else if (uDeckStyle == 1.0) {
        col = mix(col, uCloudLight, 0.24 * curl + 0.12 * zonal);
    } else if (uDeckStyle == 2.0 || uDeckStyle == 3.0 || uDeckStyle == 5.0) {
        float contrast = uDeckStyle == 3.0 ? 0.54 : 0.23;
        col = mix(col, uCloudDark, contrast * curl);
        col += uCloudLight * smoothstep(0.57, 0.84, eddy) * contrast;
    } else {
        col = mix(col, uSunColor, curl * (0.12 + 0.31 * wisp));
    }
    // 风带交界的细丝沿流向拉长，细节跟随同一涡流，不叠一张静止的噪点图。
    if (uLite < 0.5) {
        vec2 filament = vec2(p.x * 19.0 - t * zonalSpeed * 3.2, y * 112.0);
        filament += vec2(eddy * 3.6, cloud * 6.2 + nMid * 5.4 + eddy * 2.9);
        float fiber = vnoise(filament) * 0.68 + vnoise(filament * 2.31 + wisp * 3.0) * 0.32;
        float edge = 1.0 - abs(2.0 * curl - 1.0);
        float contrast = uDeckStyle == 2.0 ? 0.10 : 0.23;
        col *= 1.0 + contrast * (fiber - 0.5) * (0.65 + edge);
    }
    // 云顶强光压肩，给白色温标保留对比度，不给文字加横贯全宽的遮罩。
    col += skyIrradiance(uv, aspect) * (0.32 + 0.42 * shade);
    col /= 1.0 + 0.60 * max(col.r, max(col.g, col.b));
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
    float aspect = uAspect * uSceneWindow.y;
    float y = uv.y;

    // 已彻底溶解的屏幕下部只需内容底色。两次绘制都跳过不可见的云、雨雪和噪声采样。
    vec3 scrim = y < 0.5
        ? mix(uContentTop, uContentMid, clamp(y / 0.5, 0.0, 1.0))
        : mix(uContentMid, uContentBottom, clamp((y - 0.5) / 0.5, 0.0, 1.0));
    // 天空和内容底色使用同一静态抖动，提前返回的像素也不能突然失去抖动。
    float grain8 = dither8(gl_FragCoord.xy) / 255.0;
    scrim += grain8;
    if (uFullBleed > 0.5 && y >= max(uFadeEnd, uFadeStart + 0.0001)) {
        fragColor = vec4(scrim, 1.0);
        return;
    }

    // 滚动视差：仅小幅偏移场景采样坐标，不重建 Surface。
    vec2 sceneUv = vec2(uv.x + uSwipeOffset * 0.085, clamp(uSceneWindow.x + uv.y * uSceneWindow.y + uParallax, 0.0, 1.0));
    vec3 col;

    if (uMode > 2.5 && uMode < 3.5) {
        col = solarEnvelope(sceneUv, aspect, uTime);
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
        float horizon = smoothstep(0.06, 0.62, sy);
        float sunSide = exp(-abs((sceneUv.x - uSunPos.x) * aspect) * 2.4);
        // 大气前向散射与空气透视
        col += uHazeColor * horizon * atmosphere * (0.05 + 0.22 * uHazeDensity) * (0.45 + 0.55 * sunSide);
        col = mix(col, uHazeColor, horizon * atmosphere * (0.03 + 0.12 * uHazeDensity) * (0.4 + 0.6 * sunSide));
        float hazeBand = smoothstep(0.34, 0.86, sy) * (1.0 - smoothstep(0.92, 1.0, sy));
        col = mix(col, uHazeColor, hazeBand * (0.04 + 0.22 * uDust) * atmosphere);
        if (hazy) {
            col = mix(col, uHazeColor, 0.30 + 0.16 * smoothstep(0.10, 0.80, sy));
        }

        if (!airless) col += skyIrradiance(sceneUv, aspect) * (1.0 - 0.65 * uDust);
        // 火星：蓝光集中在暮光方向，不在午夜常亮。
        if (uPhenA.x > 0.01) {
            vec2 dir = vec2((sceneUv.x - uSunPos.x) * aspect, (sy - 0.32) * 1.24);
            col = mix(col, vec3(0.44, 0.64, 0.94), exp(-dot(dir, dir) * 22.0) * 0.67 * uPhenA.x);
        }
        // 霜花/雨滴屏幕贴附
        if (uPhenC.x > 0.01) {
            vec2 fg = vec2(sceneUv.x * aspect, sy) * 36.0;
            vec2 fc = floor(fg);
            vec2 ff = fract(fg) - 0.5;
            float fh = hash21(fc + 4.7);
            float edge = smoothstep(0.55, 1.0, sy) + (1.0 - smoothstep(0.0, 0.35, min(sceneUv.x, 1.0 - sceneUv.x)));
            float crystal = (1.0 - smoothstep(0.0, 0.30, length(ff - (vec2(hash21(fc + 1.1), hash21(fc + 8.3)) - 0.5) * 0.5))) * step(0.82, fh);
            col += vec3(0.86, 0.94, 1.0) * crystal * edge * 0.26 * uPhenC.x;
        }
        if (uPhenC.y > 0.01) {
            vec2 dg = vec2(sceneUv.x * aspect, sy) * 26.0;
            vec2 dc = floor(dg);
            vec2 df = fract(dg) - 0.5;
            float dh = hash21(dc + 3.3);
            vec2 doff = (vec2(hash21(dc + 1.9), hash21(dc + 6.1)) - 0.5) * 0.4;
            float age = fract(uTime * (0.11 + 0.07 * dh) + hash21(dc));
            doff.y += 0.36 * age * age - 0.15;
            float drop = (1.0 - smoothstep(0.03, 0.11, length((df - doff) * vec2(1.0, 0.85)))) * step(0.72, dh);
            drop *= smoothstep(0.0, 0.20, age) * (1.0 - smoothstep(0.68, 1.0, age));
            col += vec3(0.72, 0.86, 1.0) * drop * 0.20 * uPhenC.y;
        }

        col += vec3(1.0, 0.55, 0.28) * uTwilight * horizon * sunSide * 0.30 * atmosphere;
        if (uStarIntensity > 0.0) {
            float low = smoothstep(0.06, 0.50, sy);
            float extinction = airless ? 1.0 : 1.0 - low * (0.34 + 0.40 * uHazeDensity);
            vec2 field = vec2(sceneUv.x * aspect, sy);
            vec3 stars = starfield(field * 123.0, uTime, 0.979, uScintillation, low);
            if (uLite < 0.5) stars += starfield(field * 73.0 + 21.8, uTime, 0.983, uScintillation, low);
            col += stars * uStarIntensity * extinction * (airless ? 1.0 : 0.85);
        }
        if (uPhenD.y > 0.0) {
            // 土卫二：观察者置身向上穿越的冰粒与水汽中，非地球降雪。
            vec2 jet = vec2(sceneUv.x * aspect - sy * 0.17, sy + uTime * 0.18);
            float ice = vnoise(jet * vec2(34.0, 4.0));
            vec2 cell = jet * vec2(34.0, 23.0);
            vec2 f = fract(cell) - 0.5;
            float grain = exp(-dot(f, f) * 106.0) * step(0.83, hash21(floor(cell)));
            col += vec3(0.55, 0.81, 1.0) * (ice * ice * 0.38 + grain) * uPhenD.y * layerPresence(0.78);
        }
        if (uPhenC.w > 0.0) {
            float strata = vnoise(vec2(sceneUv.x * 1.8 + uTime * 0.016, sy * 47.0));
            col = mix(col, vec3(0.32, 0.56, 0.82), horizon * (0.10 + 0.16 * strata));
        }
        if (uPhenB.w > 0.3) {
            float dust = fbm2(vec2(sceneUv.x * 2.7 + uTime * 0.17, sy * 13.0));
            col = mix(col, uHazeColor, (0.18 + dust * 0.61) * uPhenB.w * layerPresence(0.62));
        }
        if (hazy) {
            float haze = vnoise(vec2(sceneUv.x * 3.4 + uTime * 0.027, sy * 6.0 * uPhenE.z));
            col = mix(col, uHazeColor, 0.14 * haze);
        }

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
    col += grain8;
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
