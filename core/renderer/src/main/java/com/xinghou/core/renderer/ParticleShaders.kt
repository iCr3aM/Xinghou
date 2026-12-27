package com.xinghou.core.renderer

/**
 * C4 粒子着色器：
 * - COMPUTE（GLES 3.1）：SSBO 状态机按 dt 推进粒子位置，越界/落地后按哈希重生，含固定步长预热；
 * - VERTEX_SSBO（GLES 3.1）：从 SSBO 读取粒子位置以点精灵绘制；
 * - VERTEX_INSTANCED（GLES 3.0 回退）：无状态，按 gl_VertexID 哈希与 uTime 推导位置，不依赖 compute/SSBO；
 * - FRAGMENT：雨为竖向细条、雪为带闪烁的柔边圆点、尘为柔边微粒，底部与场景共用淡出并输出预乘 alpha。
 */
internal object ParticleShaders {
    const val COMPUTE: String = """#version 310 es
precision highp float;
precision highp int;
layout(local_size_x = 64) in;
layout(std430, binding = 0) buffer ParticleBuf {
    vec4 posSeed[];
};
uniform float uDt;
uniform float uTime;
uniform float uType;
uniform float uWind;
uniform float uSpeed;
uniform int uCount;

uint hashU(uint x) {
    x ^= x >> 16;
    x *= 0x7feb352du;
    x ^= x >> 15;
    x *= 0x846ca68bu;
    x ^= x >> 16;
    return x;
}

float rand01(uint a, uint b) {
    return float(hashU(a * 747796405u + b * 2891336453u) & 0xFFFFFFu) / 16777216.0;
}

void main() {
    uint i = gl_GlobalInvocationID.x;
    if (i >= uint(uCount)) return;
    vec4 ps = posSeed[i];
    vec2 pos = ps.xy;
    float seed = ps.z;
    float kind = ps.w;
    float dt = uDt;
    if (uType < 1.5) {
        // 雨：快速下落 + 横风斜切
        pos.x += uWind * (0.7 + 0.6 * kind) * dt;
        pos.y += uSpeed * (0.85 + 0.30 * seed) * dt;
    } else if (uType < 2.5) {
        // 雪：慢速下落 + 正弦摆动（横风极轻，不可盖过下落）
        pos.x += (uWind * (0.6 + 0.8 * kind) + 0.065 * sin(uTime * 1.7 + seed * 37.0)) * dt;
        pos.y += uSpeed * (0.70 + 0.60 * seed) * dt;
    } else {
        // 尘：横向漂移 + 轻微湍流起伏
        pos.x += uWind * (0.7 + 0.6 * kind) * dt;
        pos.y += (uSpeed * (0.6 + 0.8 * seed) * 0.25 + 0.035 * sin(uTime * 1.3 + seed * 53.0)) * dt;
    }
    if (pos.y > 1.04) {
        pos.y -= 1.08;
        pos.x = rand01(i, uint(uTime * 60.0) + 17u);
    }
    if (pos.x > 1.04) pos.x -= 1.08;
    if (pos.x < -0.04) pos.x += 1.08;
    if (pos.y < -0.04) pos.y += 1.08;
    posSeed[i] = vec4(pos, seed, kind);
}
"""

    const val VERTEX_SSBO: String = """#version 310 es
precision highp float;
layout(std430, binding = 0) readonly buffer ParticleBuf {
    vec4 posSeed[];
};
uniform vec2 uResolution;
uniform float uSize;
uniform float uType;
out float vAlpha;
out float vSeed;

void main() {
    vec4 ps = posSeed[gl_VertexID];
    vec2 ndc = vec2(ps.x * 2.0 - 1.0, 1.0 - ps.y * 2.0);
    gl_Position = vec4(ndc, 0.0, 1.0);
    float scale = uResolution.y / 900.0;
    float size = (uType > 0.5 && uType < 1.5)
        ? uSize * (0.7 + 0.5 * ps.w)
        : uSize * (0.6 + 0.8 * ps.w);
    gl_PointSize = max(size * scale, 1.0);
    vAlpha = 0.55 + 0.45 * ps.z;
    vSeed = ps.z + ps.w;
}
"""

    const val VERTEX_INSTANCED: String = """#version 300 es
precision highp float;
uniform vec2 uResolution;
uniform float uSize;
uniform float uType;
uniform float uTime;
uniform float uWind;
uniform float uSpeed;
out float vAlpha;
out float vSeed;

float hash11(float n) {
    return fract(sin(n * 127.1 + 311.7) * 43758.5453);
}

void main() {
    float i = float(gl_VertexID);
    float seed = hash11(i * 1.37 + 3.1);
    float kind = hash11(i * 2.71 + 7.3);
    float y = fract(seed + uTime * uSpeed * (0.7 + 0.6 * seed));
    float sway = (uType > 1.5 && uType < 2.5) ? 0.045 * sin(uTime * 1.7 + seed * 37.0) : 0.0;
    float x = fract(hash11(i * 4.13 + 1.7) + uTime * uWind * (0.6 + 0.8 * kind) + sway);
    vec2 ndc = vec2(x * 2.0 - 1.0, 1.0 - y * 2.0);
    gl_Position = vec4(ndc, 0.0, 1.0);
    float scale = uResolution.y / 900.0;
    float sizeScale = (uType > 1.5 && uType < 2.5) ? (0.55 + 0.75 * kind) : (0.6 + 0.8 * kind);
    gl_PointSize = max(uSize * sizeScale * scale, 1.0);
    vAlpha = 0.55 + 0.45 * seed;
    vSeed = seed + kind;
}
"""

    private const val FRAGMENT_BODY: String = """precision highp float;
uniform vec3 uColor;
uniform float uOpacity;
uniform float uType;
uniform vec2 uResolution;
uniform float uTime;
in float vAlpha;
in float vSeed;
out vec4 fragColor;

void main() {
    vec2 pc = gl_PointCoord;
    float a;
    if (uType < 1.5) {
        vec2 q = pc - 0.5;
        q.x -= q.y * 0.24;
        float dx = abs(q.x);
        float streak = smoothstep(0.16, 0.0, dx) * smoothstep(0.0, 0.30, pc.y) * smoothstep(1.0, 0.50, pc.y);
        a = streak * 0.60;
    } else if (uType < 2.5) {
        float d = length(pc - 0.5);
        a = smoothstep(0.5, 0.10, d) * (0.72 + 0.28 * sin(uTime * 2.6 + vSeed * 31.0));
    } else {
        float d = length(pc - 0.5);
        a = smoothstep(0.5, 0.04, d) * 0.42;
    }
    a *= uOpacity * vAlpha;
    float yTop = 1.0 - gl_FragCoord.y / max(uResolution.y, 1.0);
    a *= 1.0 - smoothstep(0.72, 1.0, yTop);
    fragColor = vec4(uColor * a, a);
}
"""

    /** 片元着色器版本头与所在 program 的其它阶段保持一致（compute 路径 310 es，instanced 回退 300 es）。 */
    fun fragment(version: String): String = "#version $version\n$FRAGMENT_BODY"
}
