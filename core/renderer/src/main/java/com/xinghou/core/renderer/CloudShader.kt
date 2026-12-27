package com.xinghou.core.renderer

/**
 * 体积云 GLSL 片段（cloud.frag）：在云层 slab 内按屏幕射线 ray-march，
 * 采样 64³ 形状噪声 + 32³ 细节噪声（Worley 侵蚀），叠加朝太阳自阴影、Beer-Lambert 消光、
 * Henyey-Greenstein 相函数与银边/暗边近似；步数与自阴影步数由质量档控制，空域跳过与提前退出降低开销。
 * 噪声按视线方向与距离的幂次取样，保证透视压缩下屏幕空间云朵尺度稳定，避免贴图被拉伸成平带。
 * 由 GlesShaders 拼入天空片元着色器，在地形之前合成（远山遮挡云层）。
 */
internal object CloudShader {
    const val GLSL: String = """
float cloudHG(float cosTheta, float g) {
    float g2 = g * g;
    float denom = max(1.0 + g2 - 2.0 * g * cosTheta, 0.0015);
    return (1.0 - g2) / (12.5663706 * denom * sqrt(denom));
}

float cloudSample(vec3 p, vec3 rd, float t, float coverage, float wind, float y0, float y1) {
    float h = (p.y - y0) / max(y1 - y0, 0.0001);
    if (h < 0.0 || h > 1.0) return 0.0;
    float lod = pow(max(t, 0.05), 0.42);
    vec3 dir = rd * lod;
    vec3 q;
    vec3 dq;
    if (uCloudType > 2.5) {
        // 气态条带：高度方向高频、水平方向低频，形成横向带纹；uSpin 随自转平移条带
        q = vec3(dir.x * 1.3, dir.y * 6.0, dir.z * 1.3) + vec3(wind * 0.30 + uSpin * 6.2832, 0.0, wind * 0.16);
        dq = vec3(dir.x * 4.2, dir.y * 12.0, dir.z * 4.2) + vec3(wind * 0.55 + uSpin * 6.2832, 0.0, wind * 0.30);
    } else {
        q = dir * 2.6 + vec3(wind * 0.30 + uSpin * 6.2832, wind * 0.04, wind * 0.16);
        dq = dir * 8.8 + vec3(wind * 0.55 + uSpin * 6.2832, wind * 0.10, wind * 0.30);
    }
    float shape = texture(uCloudNoise, q).r;
    vec2 detail = texture(uCloudDetail, dq).rg;
    float thresh = 1.0 - coverage;
    float d = smoothstep(thresh, thresh + 0.32, shape);
    // 细节侵蚀：Worley 凹处减薄云缘，Perlin 补蓬松层次
    d *= mix(1.0, detail.r, 0.55) * (0.78 + 0.22 * detail.g);
    // 积云/尘云：云底平、云顶蓬松；气态条带贯穿整层
    float profile = uCloudType > 2.5
        ? 1.0
        : smoothstep(0.0, 0.18, h) * (1.0 - 0.55 * smoothstep(0.68, 1.0, h));
    return clamp(d * profile, 0.0, 1.0);
}

vec3 applyAlpineClouds(vec3 col, vec2 uv, float aspect) {
    if (uCloudSteps < 0.5) return col;
    float t = uPhase * uCloudWind;
    vec2 q = vec2(uv.x * 2.4 + t * 0.05, uv.y * 2.8 - t * 0.025);
    float low = texture(uCloudNoise, vec3(q * 0.32, 0.21)).r;
    float mid = texture(uCloudNoise, vec3(q * 0.68 + vec2(-t * 0.08, 1.9), 0.47)).r;
    float high = texture(uCloudDetail, vec3(q * 1.2 + vec2(t * 0.13, -2.4), 0.73)).r;
    float field = clamp(low * 0.52 + mid * 0.32 + high * 0.16, 0.0, 1.0);
    float mask = smoothstep(0.30 - uCloudCoverage * 0.12, 0.80, field) * (0.46 + 0.54 * uCloudCoverage);
    vec3 light = mix(vec3(0.94, 0.98, 1.0), vec3(0.26, 0.34, 0.50), 1.0 - uDaylight);
    vec3 dark = mix(vec3(0.42, 0.54, 0.72), vec3(0.035, 0.055, 0.11), 1.0 - uDaylight);
    vec3 cloud = mix(dark, light, clamp(0.38 + (low - texture(uCloudNoise, vec3(q * 0.32 + vec2(0.12, 0.08), 0.31)).r) * 2.6, 0.12, 1.0));
    vec2 sunward = normalize(vec2(uLightDir.x, -uLightDir.y));
    float rim = smoothstep(0.18, 0.90, dot(normalize(vec2(mid - 0.5, high - 0.5)), sunward));
    cloud *= mix(0.70, 1.18, rim);
    col = mix(col, cloud, mask * 0.72);
    col += light * exp(-field * 7.0) * (0.05 + 0.16 * uCloudCoverage);
    return col;
}

vec3 applyGasBands(vec3 col, vec2 uv, float aspect) {
    if (uCloudSteps < 0.5) return col;
    float t = uPhase * uCloudWind + uSpin * 6.2832;
    vec2 q = vec2(uv.x * 2.4 + t * 0.24, uv.y * 5.8 - t * 0.08);
    float base = texture(uCloudNoise, vec3(q * vec2(0.42, 0.32), 0.19)).r;
    float detail = texture(uCloudDetail, vec3(q * vec2(1.15, 1.4) + vec2(-t * 0.52, t * 0.18), 0.63)).r;
    float turbulence = texture(uCloudNoise, vec3(q * vec2(0.72, 0.92) + vec2(detail, base), 0.81)).r;
    float bands = 0.5 + 0.5 * sin(uv.y * 19.0 + base * 5.2 + turbulence * 2.2 + t);
    float field = clamp(base * 0.48 + detail * 0.22 + bands * 0.30, 0.0, 1.0);
    vec3 gas = mix(vec3(0.10, 0.12, 0.20), vec3(0.82, 0.68, 0.52), field);
    gas = mix(gas, uSunColor, smoothstep(0.62, 0.92, turbulence) * 0.30);
    col = mix(col, gas, (0.48 + 0.42 * uCloudCoverage) * smoothstep(0.12, 0.92, field));
    return col;
}

vec3 applyClouds(vec3 col, vec2 uv, float aspect) {
    if (uCloudType > 3.5 && uCloudType < 4.5) return applyAlpineClouds(col, uv, aspect);
    if (uCloudType > 2.5 && uCloudType < 3.5) return applyGasBands(col, uv, aspect);
    if (uCloudType < 0.5 || uCloudSteps < 0.5) return col;
    float y = 1.0 - uv.y;
    float horizon = uHorizonY;
    if (y > horizon + 0.02) return col;
    float vy = max(horizon - y, 0.0);
    vec3 rd = normalize(vec3(
        (uv.x - 0.5) * aspect * 0.82,
        vy * 1.55 + 0.012,
        0.55
    ));
    if (rd.y < 0.014) return col;
    float y0 = uCloudAltitude;
    float y1 = y0 + uCloudThickness;
    float t0 = y0 / rd.y;
    float t1 = min(y1 / rd.y, 9.0);
    if (t0 >= t1) return col;
    int steps = int(uCloudSteps + 0.5);
    int shadowSteps = int(uCloudShadowSteps + 0.5);
    float stepLen = (t1 - t0) / float(steps);
    float wind = uPhase * uCloudWind;
    // 朝太阳自阴影方向与天空/地形共用统一光照方向（片元 uv 自底向上，翻转 y）
    vec3 sunDir = normalize(vec3(uLightDir.x, -uLightDir.y, uLightDir.z));
    float cosTheta = dot(rd, sunDir);
    float phase = mix(cloudHG(cosTheta, 0.62), cloudHG(cosTheta, -0.25), 0.30) * 4.4;
    vec3 sunLight = uSunColor * mix(0.16, 1.12, uDaylight);
    sunLight = mix(sunLight, sunLight * vec3(1.16, 0.80, 0.58), uTwilight * 0.7);
    vec3 ambient = (mix(uBottom, uHazeColor, 0.55) * 0.80 + uMid * 0.22) * mix(0.55, 1.0, uDaylight);
    if (uCloudType > 2.5) {
        // 气态天体条带：用中层色板与主光源色提亮，避免暗色云海吞没构图
        sunLight = mix(sunLight, uSunColor * 0.85, 0.55);
        ambient = mix(ambient, mix(uMid, uSunColor, 0.40) * 0.95, 0.60);
    }
    vec3 cloudTint = uCloudType > 1.5 && uCloudType < 2.5
        ? mix(vec3(1.0), uHazeColor * 1.5, 0.55)
        : vec3(1.0);
    float coverage = clamp(uCloudCoverage, 0.0, 0.96);
    float sigma = mix(3.0, 12.0, clamp(uCloudDensity, 0.0, 1.0));
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    // 预深度切割：主场景从切割面之后开始积分，近景云片段由文字上方前景云层绘制，避免双重叠加。
    float t = mix(t0, t1, clamp(uCloudCut, 0.0, 0.95));
    for (int i = 0; i < 12; i++) {
        if (i >= steps || trans < 0.02 || t >= t1) break;
        vec3 p = rd * t;
        float d = cloudSample(p, rd, t, coverage, wind, y0, y1);
        if (d > 0.002) {
            // 朝太阳自阴影步进，累积光学厚度
            float tau = 0.0;
            float st = 0.035;
            for (int j = 0; j < 3; j++) {
                if (j >= shadowSteps) break;
                float sd = cloudSample(p + sunDir * st, rd, t + st, coverage, wind, y0, y1);
                tau += sd * st * 5.0;
                st *= 2.2;
            }
            float sunT = exp(-tau * 1.6);
            // 暗边（粉末效应）+ 相函数 + 多次散射环境项
            float powder = 1.0 - 0.55 * exp(-d * 3.2);
            vec3 light = sunLight * sunT * max(phase, 0.12) * powder * cloudTint + ambient * (0.55 + 0.45 * sunT);
            // 银边：背光薄云朝太阳方向的强前向散射
            float silver = pow(clamp(cosTheta, 0.0, 1.0), 5.0) * (1.0 - sunT) * (1.0 - d * 0.55);
            light += sunLight * silver * 0.55 * cloudTint;
            float a = 1.0 - exp(-d * sigma * stepLen);
            acc += trans * a * light;
            trans *= 1.0 - a;
        }
        // 空域跳过：无云样本步长放大，快速穿过空白
        t += d > 0.002 ? stepLen : stepLen * 1.7;
    }
    // 近地平线淡出，与地形/气雾自然衔接
    float fade = smoothstep(0.014, 0.15, rd.y);
    return col * mix(1.0, trans, fade) + acc * fade;
}

// 前景云预深度采样：与主场景共用 3D 噪声、云层高度/厚度/风场与光照，仅积分到 uCloudCut 切割面；
// 输出预乘颜色/alpha，并给出归一化近云深度（越接近 0 越靠近镜头），供 depthCuttingAlpha 合成。
vec4 cloudForeground(vec2 uv, float aspect, out float cloudDepth) {
    cloudDepth = 1.0;
    if (uCloudType < 0.5 || uCloudType > 2.5 || uCloudSteps < 0.5) return vec4(0.0);
    float y = 1.0 - uv.y;
    float horizon = uHorizonY;
    if (y > horizon + 0.02) return vec4(0.0);
    float vy = max(horizon - y, 0.0);
    vec3 rd = normalize(vec3((uv.x - 0.5) * aspect * 0.82, vy * 1.55 + 0.012, 0.55));
    if (rd.y < 0.014) return vec4(0.0);
    float y0 = uCloudAltitude;
    float y1 = y0 + uCloudThickness;
    float t0 = y0 / rd.y;
    float t1 = min(y1 / rd.y, 9.0);
    if (t0 >= t1) return vec4(0.0);
    float tEnd = mix(t0, t1, clamp(uCloudCut, 0.0, 0.96));
    int steps = int(clamp(uCloudSteps, 1.0, 6.0) + 0.5);
    float stepLen = max(tEnd - t0, 0.0001) / float(steps);
    float wind = uPhase * uCloudWind;
    float coverage = clamp(uCloudCoverage, 0.0, 0.96);
    float sigma = mix(3.0, 12.0, clamp(uCloudDensity, 0.0, 1.0));
    vec3 sunDir = normalize(vec3(uLightDir.x, -uLightDir.y, uLightDir.z));
    float cosTheta = dot(rd, sunDir);
    float phase = mix(cloudHG(cosTheta, 0.62), cloudHG(cosTheta, -0.25), 0.30) * 4.4;
    vec3 sunLight = uSunColor * mix(0.16, 1.12, uDaylight);
    sunLight = mix(sunLight, sunLight * vec3(1.16, 0.80, 0.58), uTwilight * 0.7);
    vec3 ambient = (mix(uBottom, uHazeColor, 0.55) * 0.80 + uMid * 0.22) * mix(0.55, 1.0, uDaylight);
    float trans = 1.0;
    vec3 acc = vec3(0.0);
    float t = t0;
    float frontT = tEnd;
    bool hit = false;
    for (int i = 0; i < 6; i++) {
        if (i >= steps || trans < 0.04 || t >= tEnd) break;
        vec3 p = rd * t;
        float d = cloudSample(p, rd, t, coverage, wind, y0, y1);
        if (d > 0.002) {
            if (!hit) { frontT = t; hit = true; }
            vec3 light = sunLight * max(phase, 0.12) + ambient * 0.95;
            float a = 1.0 - exp(-d * sigma * stepLen);
            acc += trans * a * light;
            trans *= 1.0 - a;
        }
        t += stepLen;
    }
    float fade = smoothstep(0.014, 0.15, rd.y);
    float alpha = (1.0 - trans) * fade;
    if (!hit || alpha < 0.01) {
        cloudDepth = 1.0;
        return vec4(0.0);
    }
    cloudDepth = clamp((frontT - t0) / max(t1 - t0, 0.0001), 0.0, 1.0);
    return vec4(acc * fade, alpha);
}
"""
}
