package com.xinghou.core.renderer

/**
 * 深空/深海专属 GLSL 片段（deepspace.frag）：黑洞吸积盘与光子环、超新星遗迹壳层丝状物、
 * 磁星强磁弧、银河系盘内星带与尘埃暗纹、超深渊海雪与生物发光；与 AGSL 对应模式同构图。
 * 由 GlesShaders 拼入天空片元着色器，uMode 4..8 路由。
 */
internal object DeepSpaceShader {
    const val GLSL: String = """
vec3 deepSpaceScene(vec2 uv, float aspect, float t, float mode) {
    vec2 p = vec2(uv.x * aspect, uv.y);
    if (mode > 7.5) {
        // 超深渊：几乎无光，海雪 + 生物发光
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
        col += uCloudColor * tFbm(vec2(p.x * 1.6 + t * 0.04, p.y * 2.4)) * 0.025;
        col *= mix(0.70, 1.0, smoothstep(0.0, 0.45, uv.y));
        col *= mix(0.65, 1.0, smoothstep(1.0, 0.52, uv.y));
        return col;
    }
    if (mode > 6.5) {
        // 银河系盘内：发光星系带 + 尘埃暗纹 + 双星野
        vec3 col = mix(uTop, uBottom, smoothstep(0.0, 1.0, uv.y));
        float bx = uv.x - 0.5;
        float by = uv.y - (0.42 + 0.20 * (uv.x - 0.5));
        float bd = by * 3.6;
        float dust = tFbm(vec2(bx * 4.0 + t * 0.04, by * 8.0));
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
        // 磁星：强磁场弧与表面亮点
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
        // 超新星遗迹/前身星：膨胀壳层与丝状辐射
        vec3 col = mix(uTop, uBottom, smoothstep(0.0, 1.0, uv.y));
        vec2 d = vec2((uv.x - 0.5) * aspect, uv.y - 0.44);
        float dist = length(d);
        float n = tFbm(vec2(atan(d.y, d.x) * 2.4, dist * 7.0 + t * 1.6));
        float shell = exp(-abs(dist - (0.20 + 0.02 * sin(t * 6.2832))) * 15.0) * (0.5 + 0.5 * n);
        float inner = exp(-dist * 9.0) * (0.35 + 0.35 * tFbm(vec2(uv.x * 5.0 + t, uv.y * 5.0)));
        col += mix(vec3(1.0, 0.38, 0.12), vec3(0.55, 0.78, 1.0), n) * shell * 1.05;
        col += vec3(1.0, 0.82, 0.55) * inner * 0.9;
        col += vec3(1.0, 0.55, 0.22) * exp(-abs(dist - 0.31) * 28.0) * 0.35 * (0.6 + 0.4 * n);
        return col;
    }
    // 黑洞：事件视界阴影 + 光子环 + 吸积盘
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
"""
}
