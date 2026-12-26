package com.xinghou.core.renderer

/**
 * C5 后期着色器（GLSL ES 3.00）：
 * - BRIGHT：半分辨率 5 点下采样 + 亮度阈值软膝提取；
 * - BLUR：5 点高斯可分离模糊（uDirection 控制水平/垂直）；
 * - COMPOSITE：还原非预乘 HDR 场景 + bloom，经 ACES 近似映射、4×4 dither 后按 alpha 预乘输出。
 */
internal object PostShaders {
    const val VERTEX: String = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val BRIGHT: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform vec2 uTexel;
uniform float uThreshold;
out vec4 fragColor;

void main() {
    vec3 c = texture(uScene, vUv).rgb * 0.4;
    c += texture(uScene, vUv + vec2(uTexel.x, 0.0)).rgb * 0.15;
    c += texture(uScene, vUv - vec2(uTexel.x, 0.0)).rgb * 0.15;
    c += texture(uScene, vUv + vec2(0.0, uTexel.y)).rgb * 0.15;
    c += texture(uScene, vUv - vec2(0.0, uTexel.y)).rgb * 0.15;
    float lum = max(max(c.r, c.g), c.b);
    float w = smoothstep(uThreshold, uThreshold + 0.28, lum);
    fragColor = vec4(c * w, 1.0);
}
"""

    const val BLUR: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uTexture;
uniform vec2 uDirection;
out vec4 fragColor;

void main() {
    vec3 sum = texture(uTexture, vUv).rgb * 0.227027;
    sum += (texture(uTexture, vUv + uDirection * 1.3846).rgb + texture(uTexture, vUv - uDirection * 1.3846).rgb) * 0.316216;
    sum += (texture(uTexture, vUv + uDirection * 3.2308).rgb + texture(uTexture, vUv - uDirection * 3.2308).rgb) * 0.070270;
    fragColor = vec4(sum, 1.0);
}
"""

    const val COMPOSITE: String = """#version 300 es
precision highp float;
in vec2 vUv;
uniform sampler2D uScene;
uniform sampler2D uBloom;
uniform float uBloomStrength;
uniform float uExposure;
uniform float uDither;
out vec4 fragColor;

vec3 aces(vec3 x) {
    return clamp((x * (2.51 * x + 0.03)) / (x * (2.43 * x + 0.59) + 0.14), 0.0, 1.0);
}

float dither(vec2 fragCoord) {
    vec2 p = mod(floor(fragCoord), 4.0);
    return (mod(p.x * 2.0 + p.y * 3.0, 4.0) + 0.5) / 4.0 - 0.5;
}

void main() {
    vec4 scene = texture(uScene, vUv);
    float alpha = scene.a;
    float inv = alpha > 0.001 ? 1.0 / alpha : 0.0;
    vec3 bloom = texture(uBloom, vUv).rgb;
    vec3 lin = (scene.rgb + bloom * uBloomStrength) * inv * uExposure;
    vec3 mapped = aces(lin);
    vec3 outRgb = mapped * alpha;
    outRgb += dither(gl_FragCoord.xy) * uDither * alpha / 255.0;
    fragColor = vec4(clamp(outRgb, 0.0, 1.0), alpha);
}
"""
}
