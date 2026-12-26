package com.xinghou.core.renderer

/**
 * 太阳光球 GLSL 片段（sun.frag）：全屏光球盘 + 日冕流带 + 日珥磁环，
 * 光球含米粒组织、临边昏暗、黑子本影/半影、活动区光斑与 5772 K 色温；由 GlesShaders 拼入天空片元着色器。
 */
internal object SunShader {
    const val GLSL: String = """
float sunFbm(vec2 p) {
    float total = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 4; i++) {
        total += tNoise(p) * amp;
        norm += amp;
        p = tWarp(p);
        amp *= 0.5;
    }
    return total / max(norm, 0.0001);
}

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
    // ???????????????????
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
        vec2 gq = sp * 8.0;
        float g1 = sunFbm(gq + vec2(t * 0.05, 0.0));
        float g2 = sunFbm(gq * 2.3 + vec2(1.7, 0.6) - vec2(0.0, t * 0.04));
        float granule = smoothstep(0.34, 0.66, g1 * 0.62 + g2 * 0.38);
        float lanes = smoothstep(0.18, 0.44, g1 * 0.62 + g2 * 0.38);
        vec3 plasma = mix(vec3(1.0, 0.46, 0.16), vec3(1.0, 0.78, 0.40), lanes);
        plasma = mix(plasma, vec3(1.0, 0.97, 0.88), granule * 0.72);
        float spotField = sunFbm(sp * 2.1 + vec2(4.3, 1.1));
        vec2 s1 = vec2(0.30, -0.16);
        vec2 s2 = vec2(-0.34, 0.28);
        float d1 = length((sp - s1) * vec2(1.0, 0.86));
        float d2 = length((sp - s2) * vec2(1.0, 0.92));
        float penumbra = max(1.0 - smoothstep(0.10, 0.17, d1), 1.0 - smoothstep(0.07, 0.12, d2));
        float umbra = max(1.0 - smoothstep(0.045, 0.075, d1), 1.0 - smoothstep(0.03, 0.055, d2));
        plasma *= mix(1.0, 0.58, penumbra);
        plasma *= mix(1.0, 0.24, umbra);
        float facula = smoothstep(0.58, 0.82, spotField) * smoothstep(0.35, 0.92, rn) * 0.35;
        plasma += vec3(1.0, 0.90, 0.68) * facula;
        float limbDarkening = 0.36 + 0.64 * mu;
        plasma *= limbDarkening;
        plasma += vec3(1.0, 0.55, 0.20) * pow(1.0 - mu, 3.0) * 0.35;
        col = mix(col, plasma, inDisc);
    }
    col *= mix(0.86, 1.0, smoothstep(0.0, 0.18, uv.y));
    return col;
}
"""
}
