package com.xinghou.core.renderer

/**
 * 程序化分层降水 GLSL（GLES 主场景远层 + 文字上方前景云 Surface 近层共用）：
 * - 雪：HIGH 7 层（远 4 + 近 3）、MEDIUM 5 层（远 3 + 近 2）、LOW 2 层（远 1 + 近 1）；
 *   按层号做近大远小、速度/透明度/风斜视差，近层使用虚化雪景光斑图集，远层使用清晰雪晶图集；噪声 LUT 调制团块密度与风场。
 * - 雨：HIGH 6 层（远 3 + 近 3）、MEDIUM 4 层（远 2 + 近 2）、LOW 2 层（远 1 + 近 1）；每层独立列密度、速度、长度、宽度与透明度。
 * - uPrecipFront=0 主场景只画远层（文字下方），uPrecipFront=1 前景层只画近层（文字上方），形成前后遮挡。
 */
internal object PrecipShader {
    const val GLSL: String = """
uniform float uPrecipMode;
uniform float uPrecipHeavy;
uniform float uPrecipQuality;
uniform float uPrecipFront;
uniform float uPrecipTime;
uniform highp sampler2D uPrecipLut;
uniform sampler2D uPrecipAtlas;

float pHash21(vec2 p) {
    vec3 p3 = fract(vec3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

vec4 precipAtlas(vec2 local, float cellCol, float row) {
    vec2 uv = (vec2(cellCol, row) + clamp(local, 0.0, 1.0)) / 4.0;
    return texture(uPrecipAtlas, uv);
}

vec4 precipSnow(vec2 uv, float aspect) {
    float q = clamp(uPrecipQuality, 0.0, 2.0);
    float heavy = clamp(uPrecipHeavy, 0.0, 1.0);
    // LOW 档保留 1 远 + 1 近两层，低端降档减少一层片元循环
    float farCount = q < 0.5 ? 1.0 : 1.0 + q;
    float nearCount = 1.0 + q;
    float total = farCount + nearCount;
    bool front = uPrecipFront > 0.5;
    float start = front ? farCount : 0.0;
    float end = front ? total : farCount;
    vec4 acc = vec4(0.0);
    float yTop = 1.0 - uv.y;
    // 像素等效正方形网格：uv.x 乘宽高比，避免雪花被横向拉扁。
    vec2 p = vec2(uv.x * aspect, yTop);
    for (int i = 0; i < 7; i++) {
        float fi = float(i);
        if (fi < start || fi >= end) continue;
        float nearness = fi / max(total - 1.0, 1.0);
        float clump = texture(uPrecipLut, vec2(uv.x * 0.85 + fi * 0.137 + uPrecipTime * 0.006, yTop * 0.78 + fi * 0.091)).r;
        float grid = mix(22.0, 11.0, nearness) * mix(1.0, 1.55, q * 0.5) * mix(0.90, 1.12, heavy);
        float wind = (0.14 + 0.26 * heavy) * mix(0.45, 1.15, nearness) * (0.65 + 0.55 * clump);
        float fall = (0.055 + 0.095 * heavy) * mix(0.55, 1.35, nearness);
        vec2 g = p * grid;
        g.x += wind * uPrecipTime * grid + sin(uPrecipTime * 0.7 + fi * 1.3) * 0.35 + fi * 7.3;
        g.y -= fall * uPrecipTime * grid + fi * 3.1;
        vec2 cell = floor(g);
        vec2 f = fract(g) - 0.5;
        float h = pHash21(cell + fi * 19.7);
        float density = mix(0.30, 0.55, heavy) * mix(1.0, 0.72, nearness) * mix(0.85, 1.10, clump);
        if (h > density) continue;
        vec2 off = (vec2(pHash21(cell + 3.7), pHash21(cell + 7.1)) - 0.5) * 0.55;
        float size = mix(0.18, 0.52, nearness * nearness) * (0.82 + 0.30 * heavy);
        vec2 local = (f - off) / size * 0.5 + 0.5;
        if (local.x < 0.02 || local.x > 0.98 || local.y < 0.02 || local.y > 0.98) continue;
        float colSel = floor(pHash21(cell + 11.3) * 4.0);
        float rowSel = nearness > 0.55 ? 1.0 : 0.0;
        float a = precipAtlas(local, colSel, rowSel).a;
        float twinkle = 0.86 + 0.14 * sin(uPrecipTime * (1.2 + nearness) + h * 30.0);
        float alpha = a * mix(0.42, 0.78, nearness) * mix(0.75, 1.0, heavy) * twinkle;
        vec3 col = mix(vec3(0.68, 0.79, 0.94), vec3(0.92, 0.96, 1.0), nearness);
        acc.rgb += col * alpha;
        acc.a += alpha;
    }
    acc.a = min(acc.a, 0.92);
    return acc;
}

vec4 precipRain(vec2 uv, float aspect) {
    float q = clamp(uPrecipQuality, 0.0, 2.0);
    float heavy = clamp(uPrecipHeavy, 0.0, 1.0);
    float farCount = 1.0 + q;
    float nearCount = 1.0 + q;
    float total = farCount + nearCount;
    bool front = uPrecipFront > 0.5;
    float start = front ? farCount : 0.0;
    float end = front ? total : farCount;
    vec4 acc = vec4(0.0);
    float yTop = 1.0 - uv.y;
    vec2 p = vec2(uv.x * aspect, yTop);
    for (int i = 0; i < 6; i++) {
        float fi = float(i);
        if (fi < start || fi >= end) continue;
        float nearness = fi / max(total - 1.0, 1.0);
        float clump = texture(uPrecipLut, vec2(uv.x * 1.3 + fi * 0.11, yTop * 0.9 + fi * 0.07)).g;
        float cols = mix(10.0, 16.0, q) * mix(0.9, 1.15, heavy) * mix(1.25, 0.72, nearness);
        float slant = (0.12 + 0.24 * heavy) * mix(0.55, 1.30, nearness) + 0.10;
        float drift = uPrecipTime * (0.30 + 0.45 * heavy) * mix(0.55, 1.15, nearness);
        float gx = p.x * cols + p.y * slant * cols + fi * 5.3 + drift + slant * sin(uPrecipTime * 0.4 + fi);
        float colId = floor(gx);
        float fx = fract(gx) - 0.5;
        float colHash = pHash21(vec2(colId, fi * 7.13));
        float laneOn = step(0.88 - 0.12 * heavy - 0.04 * clump, colHash);
        float cycles = mix(3.0, 4.2, q) * mix(0.9, 1.20, nearness) * (0.80 + 0.35 * heavy);
        float phase = pHash21(vec2(colId, fi * 3.7 + 1.3));
        float speed = (1.05 + 0.85 * heavy) * mix(0.65, 1.55, nearness);
        float vy = fract(p.y * cycles + phase + uPrecipTime * speed);
        float len = mix(0.11, 0.22, nearness) * (0.85 + 0.35 * heavy);
        float tail = smoothstep(0.0, 0.035, vy) * (1.0 - smoothstep(len * 0.45, len, vy));
        float dx = abs(fx - (colHash - 0.5) * 0.55);
        float w = mix(0.020, 0.054, nearness) * (0.82 + 0.38 * heavy);
        float core = smoothstep(w, 0.0, dx);
        float halo = smoothstep(w * 2.8, 0.0, dx) * mix(0.10, 0.32, nearness);
        float line = (core + halo) * tail;
        float alpha = line * laneOn * mix(0.24, 0.68, nearness) * mix(0.62, 1.0, heavy);
        vec3 col = vec3(0.68, 0.82, 0.96) * mix(0.78, 1.12, nearness);
        acc.rgb += col * alpha;
        acc.a += alpha;
    }
    acc.a = min(acc.a, 0.90);
    return acc;
}

vec4 applyPrecipField(vec2 uv, float aspect) {
    if (uPrecipMode < 0.5) return vec4(0.0);
    if (uPrecipMode > 1.5) return precipSnow(uv, aspect);
    return precipRain(uv, aspect);
}
"""
}
