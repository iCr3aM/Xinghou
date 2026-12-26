package com.xinghou.core.renderer

/**
 * 地形/山脊 GLSL 片段（terrain.frag）：有界哈希噪声 + 分层山脊剖面，
 * 覆盖高海拔雪山、火星沙丘、月面陨坑、气态云海与通用远山五种模式，
 * 通过 uPhase 漂移形成动态感；由 GlesShaders 拼入天空片元着色器。
 */
internal object TerrainShader {
    const val GLSL: String = """
float tHash(vec2 p) {
    vec3 p3 = fract(vec3(p.x, p.y, p.x) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

float tNoise(vec2 p) {
    vec2 i = floor(p);
    vec2 f = fract(p);
    f = f * f * (3.0 - 2.0 * f);
    float a = tHash(i);
    float b = tHash(i + vec2(1.0, 0.0));
    float c = tHash(i + vec2(0.0, 1.0));
    float d = tHash(i + vec2(1.0, 1.0));
    return mix(mix(a, b, f.x), mix(c, d, f.x), f.y);
}

vec2 tWarp(vec2 p) {
    return vec2(p.x * 1.6 - p.y * 1.2, p.x * 1.2 + p.y * 1.6);
}

float tFbm(vec2 p) {
    float total = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 4; i++) {
        if (float(i) >= uDetail) break;
        total += tNoise(p) * amp;
        norm += amp;
        p = tWarp(p);
        amp *= 0.5;
    }
    return total / max(norm, 0.0001);
}

float tRidged(vec2 p) {
    float total = 0.0;
    float amp = 0.5;
    float norm = 0.0;
    for (int i = 0; i < 4; i++) {
        if (float(i) >= uDetail) break;
        float r = 1.0 - abs(tNoise(p) * 2.0 - 1.0);
        total += r * r * amp;
        norm += amp;
        p = tWarp(p) * 1.04;
        amp *= 0.5;
    }
    return total / max(norm, 0.0001);
}

float ridgeProfile(float x, float freq, float seed) {
    float n1 = tNoise(vec2(x * freq + seed, seed * 1.7));
    float n2 = tNoise(vec2(x * freq * 2.1 + seed * 2.9, seed * 0.6 + 4.1));
    float n3 = 1.0 - abs(tNoise(vec2(x * freq * 4.3 + seed * 1.3, 9.2)) * 2.0 - 1.0);
    return n1 * 0.62 + n2 * 0.26 + n3 * n3 * 0.12;
}

// 二维坡面高度场：横向与纵向同时变化，梯度用于坡面法线光照与雪线分布，避免竖向条纹。
float tAlpineHeight(vec2 q) {
    float w = tFbm(q * 0.85 + vec2(1.7, 0.3));
    float h = tFbm(q * 2.0 + vec2(w * 1.3, -w * 0.7));
    float r = tRidged(q * 1.25 + vec2(0.0, w * 0.45));
    return mix(h, r, 0.36);
}

vec3 applyTerrain(vec3 col, vec2 uv, float aspect) {
    if (uTerrainMode < 0.5) return col;
    float drift = uPhase * 0.6;
    // 统一转为自上而下坐标（0 顶 1 底），避免与片元 vUv 方向混淆。
    vec2 uvTop = vec2(uv.x, 1.0 - uv.y);
    vec3 outCol = col;
    if (uTerrainMode < 1.5) {
        // 高海拔雪山：三层山体轮廓固定，质量档只降噪声倍频（uDetail 仅用于 tFbm/tRidged），不改轮廓与材质分布；光照方向由 AstronomyLighting 统一驱动
        vec3 lightDir = normalize(uLightDir);
        for (int i = 0; i < 3; i++) {
            float fi = float(i);
            float freq = 2.2 + fi * 1.4;
            float seed = 3.1 + fi * 7.3;
            float ridge = ridgeProfile(uvTop.x * aspect + drift * (0.03 + fi * 0.05), freq, seed);
            float baseY = i == 0 ? uHorizonY + 0.02 : (i == 1 ? uHorizonY - 0.085 : uHorizonY - 0.17);
            float amp = i == 0 ? 0.16 : (i == 1 ? 0.22 : 0.13);
            float edgeN = tNoise(vec2(uvTop.x * aspect * 4.6 + seed, uvTop.y * 3.2 + seed * 0.9));
            float ridgeY = baseY - ridge * amp * uRidgeStrength + (edgeN - 0.5) * 0.016;
            float mask = smoothstep(ridgeY - 0.006, ridgeY + 0.006, uvTop.y);
            if (mask > 0.001) {
                float span = 0.24 + fi * 0.12;
                float alt01 = 1.0 - clamp((uvTop.y - ridgeY) / span, 0.0, 1.0);
                vec2 q = vec2(uvTop.x * aspect * (3.4 + fi * 1.2) + seed * 0.8, uvTop.y * (4.2 + fi * 1.0) + seed * 1.1);
                float e = 0.035;
                float h0 = tAlpineHeight(q);
                float hx = tAlpineHeight(q + vec2(e, 0.0));
                float hy = tAlpineHeight(q + vec2(0.0, e));
                vec2 grad = vec2(hx - h0, hy - h0) / e;
                vec3 n = normalize(vec3(-grad.x * 0.55, -grad.y * 0.55, 1.0));
                float lit = clamp(dot(n, lightDir), 0.0, 1.0);
                float slope = clamp(length(grad) * 0.34, 0.0, 1.0);
                float snowNoise = tNoise(vec2(uvTop.x * aspect * 8.0 + 2.3, uvTop.y * 10.0 + 4.7));
                float snowField = alt01 * 0.62 + (1.0 - slope) * 0.26 + (snowNoise - 0.5) * 0.30;
                float snow = smoothstep(uSnowLine - 0.12, uSnowLine + 0.14, snowField);
                float rockTex = 0.80 + 0.40 * tNoise(vec2(uvTop.x * aspect * 16.0 + seed, uvTop.y * 20.0 + 3.1));
                vec3 rockBase = mix(uBottom, uHazeColor, 0.18 + fi * 0.10) * (0.62 + 0.18 * fi);
                vec3 rockCol = mix(rockBase * 0.45, rockBase, lit) * rockTex;
                vec3 snowLit = mix(uHazeColor, uSunColor, 0.55) * (0.72 + 0.28 * uDaylight);
                vec3 snowCol = mix(rockBase * 0.55, snowLit, lit);
                vec3 mat = mix(rockCol, snowCol, snow);
                mat += uSunColor * smoothstep(0.028, 0.0, uvTop.y - ridgeY) * uDaylight * 0.16;
                float clarity = i == 0 ? 0.50 : (i == 1 ? 0.86 : 0.97);
                outCol = mix(outCol, mix(uHazeColor, mat, clarity), mask * (1.0 - fi * 0.16));
            }
        }
    } else if (uTerrainMode < 2.5) {
        // 火星沙丘：远山剪影 + 域扭曲沙丘起伏
        vec2 tuv = uvTop;
        float farRidge = uHorizonY - 0.03 - 0.06 * tFbm(vec2(tuv.x * aspect * 4.2, 5.1));
        outCol = mix(outCol, uBottom * mix(0.45, 0.70, uDaylight), smoothstep(farRidge, farRidge + 0.008, tuv.y));
        float gDepth = max(tuv.y - uHorizonY + 0.004, 0.0012);
        float gInv = min(1.0 / (gDepth * 3.0 + 0.02), 22.0);
        vec2 gx = vec2((tuv.x - 0.5) * gInv * 0.85, gInv * 0.55 + drift * 0.25);
        float relief = tFbm(gx * 1.7);
        float fine = tFbm(gx * 4.2);
        float dune = tRidged(gx * 2.2);
        vec3 sand = uBottom * (0.52 + 0.58 * relief + 0.22 * fine + 0.20 * dune);
        sand += uHazeColor * 0.14 * smoothstep(0.52, 0.88, tFbm(gx * 0.8)) * (0.3 + 0.7 * uDust);
        sand = mix(sand, uBottom * 0.60, smoothstep(0.0, 0.05, gDepth) * 0.40);
        float gMask = smoothstep(uHorizonY - 0.004, uHorizonY + 0.014, tuv.y);
        outCol = mix(outCol, sand, gMask);
    } else if (uTerrainMode < 3.5) {
        // 月面/无大气：月海与高地反照率分区 + 多尺度撞击坑（坑底/坑缘/溅射物）+ 无大气硬阴影 + 地照
        float sunSide = sign(uSunPos.x - 0.5);
        float rim = tRidged(vec2(uvTop.x * aspect * 5.0 + drift * 0.02, 2.3));
        float hline = uHorizonY - 0.035 * rim * uRidgeStrength;
        float mask = smoothstep(hline - 0.004, hline + 0.006, uvTop.y);
        float gDepth = max(uvTop.y - hline + 0.004, 0.0012);
        float gInv = min(1.0 / (gDepth * 3.2 + 0.02), 20.0);
        vec2 gx = vec2((uvTop.x - 0.5) * gInv * 0.9, gInv * 0.5);
        vec2 q = gx * 1.15;
        float mariaField = tFbm(q * 0.55 + vec2(2.1, 0.7));
        float maria = 1.0 - smoothstep(0.42, 0.58, mariaField);
        float relief = tFbm(q * 2.2 + vec2(0.0, maria * 0.6));
        float fine = tFbm(q * 7.5);
        vec3 highland = mix(vec3(0.58, 0.57, 0.55), vec3(0.80, 0.79, 0.76), 0.35 + 0.65 * relief);
        vec3 mare = mix(vec3(0.24, 0.24, 0.26), vec3(0.36, 0.36, 0.38), relief);
        vec3 albedo = mix(highland, mare, maria * 0.82) * (0.88 + 0.24 * fine);
        vec3 craterCol = vec3(0.0);
        for (int k = 0; k < 2; k++) {
            float fk = float(k);
            float scale = k == 0 ? 1.6 : 4.2;
            vec2 cg = q * scale;
            vec2 cell = floor(cg);
            vec2 cf = fract(cg) - 0.5;
            vec2 coff = (vec2(tHash(cell + 1.3 + fk), tHash(cell + 5.7 + fk * 2.0)) - 0.5) * 0.26;
            float cr = (k == 0 ? 0.18 : 0.12) + 0.12 * tHash(cell + 8.1 + fk);
            vec2 rel = (cf - coff) * vec2(1.0, 0.86 + 0.24 * tHash(cell + 2.2 + fk));
            float cd = length(rel);
            float craterFloor = 1.0 - smoothstep(cr * 0.45, cr * 0.95, cd);
            float craterRim = smoothstep(cr * 0.95, cr * 1.12, cd) * (1.0 - smoothstep(cr * 1.12, cr * 1.45, cd));
            float ejecta = smoothstep(cr * 1.2, cr * 1.4, cd) * (1.0 - smoothstep(cr * 1.5, cr * 2.4, cd));
            float shadowSide = clamp(0.5 + 0.5 * dot(normalize(rel + vec2(0.0001, 0.0)), vec2(-sunSide, 0.35)), 0.0, 1.0);
            craterCol += albedo * (craterFloor * 0.35 + craterRim * (0.55 + 0.45 * shadowSide) + ejecta * 0.16 * (1.0 - 0.5 * maria));
        }
        float slopeLit = clamp(0.5 + 0.5 * sunSide * (relief - 0.5) * 2.4 + 0.28 * (fine - 0.5), 0.0, 1.0);
        float hardLit = smoothstep(0.16, 0.34, slopeLit);
        vec3 surface = albedo * mix(0.16, 1.05, hardLit) + craterCol * 0.75;
        surface += vec3(0.10, 0.15, 0.26) * (uEarthshine * (1.0 - hardLit) * 0.55);
        surface += uSunColor * smoothstep(0.30, 0.86, relief) * uDaylight * 0.10;
        surface = mix(surface, uBottom * 0.60, smoothstep(0.0, 0.06, gDepth) * 0.35);
        outCol = mix(outCol, surface, mask);
    } else if (uTerrainMode < 4.5) {
        // 气态天体 1 bar 云海：分层条带 + 自阴影近似
        vec2 tuv = uvTop;
        float hline = uHorizonY + (tuv.y - uvTop.y) * 0.5;
        float bands = tFbm(vec2(tuv.x * aspect * 1.3 + drift * 0.10, tuv.y * 5.0));
        float detail = tFbm(vec2(tuv.x * aspect * 3.2 - drift * 0.06, tuv.y * 12.0));
        float deckMask = smoothstep(hline - 0.02, hline + 0.10, tuv.y);
        float shade = clamp(0.48 + 1.5 * (bands - 0.5) + 0.5 * (detail - 0.5), 0.16, 1.0);
        vec3 deck = mix(uBottom * 0.55, mix(uMid, uSunColor, 0.35) * 1.25, shade);
        float sunPath = exp(-abs((uvTop.x - uSunPos.x) * aspect) * 2.6);
        deck += uSunColor * sunPath * smoothstep(hline, 0.95, tuv.y) * 0.30 * (0.35 + 0.65 * uDaylight);
        deck += uHazeColor * 0.20 * smoothstep(0.55, 0.95, detail) * (0.4 + 0.6 * uHazeDensity);
        outCol = mix(outCol, deck, deckMask);
    } else if (uTerrainMode < 6.5) {
        // 冰原（冥王星/土卫二）：冰脊地平线 + 亮冰原/暗裂隙 + 薄霾 + 南极喷泉
        float rim = tRidged(vec2(uvTop.x * aspect * 5.0 + drift * 0.02, 3.7));
        float hline = uHorizonY - 0.045 * rim * uRidgeStrength;
        float mask = smoothstep(hline - 0.004, hline + 0.008, uvTop.y);
        float iceN = tFbm(vec2(uvTop.x * aspect * 4.0 + 1.7, uvTop.y * 7.0 + 0.4));
        float iceRidge = tRidged(vec2(uvTop.x * aspect * 6.0 + 2.0, uvTop.y * 9.0 + 1.0));
        vec3 ice = mix(uBottom, vec3(0.82, 0.88, 0.96), smoothstep(0.32, 0.78, iceN));
        ice = mix(ice, vec3(0.58, 0.64, 0.74), smoothstep(0.60, 0.90, iceRidge) * 0.55);
        ice += uSunColor * smoothstep(uSnowLine, 1.0, iceN) * uDaylight * 0.12;
        // 虎纹裂隙
        float crack = smoothstep(0.74, 0.90, tFbm(vec2(uvTop.x * aspect * 9.0 + 4.0, uvTop.y * 14.0)));
        ice = mix(ice, uHazeColor * 0.55, crack * 0.55);
        outCol = mix(outCol, ice, mask);
        // 喷泉羽流（南极裂隙向上喷发）
        for (int i = 0; i < 4; i++) {
            float x = 0.24 + float(i) * 0.17;
            float plume = exp(-abs(uvTop.x - x - 0.02 * sin(uvTop.y * 40.0 + uPhase * 6.2832)) * 80.0)
                * smoothstep(hline, hline - 0.38, uvTop.y) * smoothstep(0.0, 0.06, hline - uvTop.y);
            outCol += vec3(0.78, 0.90, 1.0) * plume * 0.48;
        }
    } else if (uTerrainMode < 7.5) {
        // 熔岩行星：暗壳 + 发光裂隙 + 岩浆海
        float hline = uHorizonY + 0.025 * sin(uvTop.x * aspect * 3.5 + uPhase * 6.2832);
        float mask = smoothstep(hline - 0.004, hline + 0.02, uvTop.y);
        float gDepth = max(uvTop.y - hline + 0.004, 0.0012);
        float gInv = min(1.0 / (gDepth * 3.0 + 0.02), 20.0);
        vec2 gx = vec2((uvTop.x - 0.5) * gInv * 0.85, gInv * 0.55);
        float crust = tFbm(gx * 1.8 + 3.1);
        float cracks = tRidged(gx * 3.2 + 1.7);
        vec3 lava = mix(vec3(0.16, 0.04, 0.02), vec3(1.0, 0.52, 0.14), smoothstep(0.42, 0.82, crust));
        lava += vec3(1.0, 0.72, 0.30) * smoothstep(0.62, 0.88, cracks) * 0.65;
        lava += uSunColor * exp(-gDepth * 9.0) * 0.35;
        outCol = mix(outCol, lava, mask);
    } else if (uTerrainMode < 8.5) {
        // 木卫一：硫磺平原 + 火山羽流
        float hline = uHorizonY - 0.03 * tRidged(vec2(uvTop.x * aspect * 4.0, 2.1)) * uRidgeStrength;
        float mask = smoothstep(hline - 0.004, hline + 0.05, uvTop.y);
        float ground = tFbm(vec2(uvTop.x * aspect * 6.0, uvTop.y * 9.0));
        vec3 sulfur = mix(vec3(0.38, 0.26, 0.07), vec3(0.85, 0.58, 0.12), ground);
        sulfur += vec3(0.9, 0.35, 0.12) * smoothstep(0.70, 0.92, tFbm(vec2(uvTop.x * aspect * 12.0, uvTop.y * 16.0 + 2.0))) * 0.35;
        outCol = mix(outCol, sulfur, mask);
        vec2 pp = vec2((uvTop.x - 0.34) * aspect, uvTop.y - hline);
        float plume = exp(-abs(pp.x) * 26.0) * smoothstep(0.34, 0.0, pp.y)
            * (0.5 + 0.5 * tFbm(vec2(uvTop.x * aspect * 12.0 + uPhase * 2.0, uvTop.y * 6.0)));
        outCol += vec3(1.0, 0.62, 0.18) * plume * 0.85;
    } else if (uTerrainMode < 9.5) {
        // 土卫六：橙色浓霾 + 甲烷湖海与蒸发岩亮环
        float hline = uHorizonY + 0.012 * sin(uvTop.x * aspect * 3.0 + uPhase * 6.2832);
        float mask = smoothstep(hline - 0.004, hline + 0.02, uvTop.y);
        float shore = abs(uvTop.y - (hline + 0.035 + 0.02 * sin(uvTop.x * aspect * 7.0)));
        vec3 ground = mix(uBottom * 0.6, uMid * 0.85, 0.5 + 0.5 * tFbm(vec2(uvTop.x * aspect * 4.0, uvTop.y * 8.0)));
        vec3 lake = vec3(0.035, 0.03, 0.025);
        vec3 titan = mix(ground, lake, smoothstep(0.05, 0.0, shore));
        titan += vec3(0.55, 0.38, 0.18) * smoothstep(0.012, 0.0, abs(shore - 0.03)) * 0.35;
        outCol = mix(outCol, titan, mask);
    } else {
        // 通用远山剪影
        vec2 tuv = uvTop;
        float far = ridgeProfile(tuv.x * aspect + drift * 0.02, 2.4, 4.7);
        float hline = uHorizonY - far * 0.10 * uRidgeStrength;
        float mask = smoothstep(hline - 0.005, hline + 0.008, tuv.y);
        vec3 farCol = mix(uBottom * 0.55, uHazeColor, 0.35);
        outCol = mix(outCol, farCol, mask);
    }
    return outCol;
}
"""
}
