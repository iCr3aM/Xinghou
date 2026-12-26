package com.xinghou.core.renderer

/** GLSL ES 3.00 测试着色器：全屏三角形 + 三色纵向渐变（C0 验证 GLES 渲染链路，C1 起替换为天空/大气管线）。 */
internal object GlesShaders {
    const val VERTEX_GRADIENT: String = """#version 300 es
out vec2 vUv;
void main() {
    vec2 p = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
    vUv = p;
    gl_Position = vec4(p * 2.0 - 1.0, 0.0, 1.0);
}
"""

    const val FRAGMENT_GRADIENT: String = """#version 300 es
precision mediump float;
in vec2 vUv;
uniform vec2 uResolution;
uniform float uPhase;
uniform vec2 uTilt;
uniform vec3 uTop;
uniform vec3 uMid;
uniform vec3 uBottom;
out vec4 fragColor;
void main() {
    vec2 uv = clamp(vUv + uTilt * 0.02, 0.0, 1.0);
    float y = 1.0 - uv.y;
    vec3 col = y < 0.52 ? mix(uTop, uMid, y / 0.52) : mix(uMid, uBottom, (y - 0.52) / 0.48);
    float aspect = uResolution.x / max(uResolution.y, 1.0);
    float wave = 0.5 + 0.5 * sin((uv.x * aspect * 1.4 + uv.y * 1.6 + uPhase * 6.2831853) * 3.1415926);
    col += (uTop * 0.10 + vec3(0.015)) * wave;
    float fade = 1.0 - smoothstep(0.72, 1.0, y);
    fragColor = vec4(col * fade, fade);
}
"""
}
