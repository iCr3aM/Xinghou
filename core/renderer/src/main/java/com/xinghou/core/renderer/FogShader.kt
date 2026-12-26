package com.xinghou.core.renderer

/**
 * 气雾 GLSL 片段（fog.frag）：高度雾 + 米氏前向散射 + 相位漂移，
 * 在地形与天空合成之后统一叠加，形成空气透视层次；由 GlesShaders 拼入片元着色器。
 */
internal object FogShader {
    const val GLSL: String = """
vec3 applyFog(vec3 col, vec2 uv, float aspect) {
    if (uFogDensity < 0.001) return col;
    float fy = 1.0 - uv.y;
    float horizon = pow(1.0 - clamp(fy, 0.0, 1.0), 2.2);
    float drift = uPhase * uFogDrift;
    float band = tFbm(vec2(uv.x * aspect * 2.4 + drift, fy * 4.2 - drift * 0.35));
    float heightFog = smoothstep(0.42, 0.92, fy) * (0.55 + 0.45 * band);
    float mie = exp(-abs((uv.x - uSunPos.x) * aspect) * 2.0) * (0.35 + 0.65 * horizon);
    vec3 fogCol = mix(uHazeColor, uSunColor, 0.25 * mie);
    col = mix(col, fogCol, clamp(heightFog * uFogDensity * 0.55, 0.0, 0.85));
    col += uHazeColor * mie * uFogDensity * 0.22 * horizon * uFogMie;
    return col;
}
"""
}
