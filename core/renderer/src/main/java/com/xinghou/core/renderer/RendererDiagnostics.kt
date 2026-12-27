package com.xinghou.core.renderer

import android.util.Log
import com.xinghou.core.scene.SceneQuality

/** 渲染层诊断：后端选择 / GL 上下文信息 / 回退原因仅记录一次，供 `adb logcat -s XinghouRenderer` 核对。 */
object RendererDiagnostics {
    private const val TAG = "XinghouRenderer"

    @Volatile
    private var lastBackend: String? = null

    @Volatile
    private var lastGlInfo: String? = null

    @Volatile
    private var lastFallback: String? = null

    @Volatile
    private var lastPaused: String? = null

    @Volatile
    private var lastQuality: String? = null

    @Volatile
    private var lastParticleMode: String? = null

    @Volatile
    private var lastPostMode: String? = null

    fun logBackend(backend: RendererBackend) {
        val key = backend.label
        if (key == lastBackend) return
        lastBackend = key
        Log.i(TAG, "backend=$key")
    }

    fun logGlReady(glVersion: String, glRenderer: String) {
        val key = "$glVersion|$glRenderer"
        if (key == lastGlInfo) return
        lastGlInfo = key
        Log.i(TAG, "glReady version=$glVersion renderer=$glRenderer")
    }

    fun logFallback(backend: RendererBackend, error: Throwable) {
        val key = "${backend.label}:${error.javaClass.simpleName}:${error.message}"
        if (key == lastFallback) return
        lastFallback = key
        Log.w(TAG, "fallback from=${backend.label} reason=$key")
    }

    fun logPaused(paused: Boolean) {
        val key = paused.toString()
        if (key == lastPaused) return
        lastPaused = key
        Log.i(TAG, "paused=$key")
    }

    fun logQuality(quality: SceneQuality) {
        val key = quality.name
        if (key == lastQuality) return
        lastQuality = key
        Log.i(TAG, "quality=$key")
    }

    fun logParticleMode(mode: String) {
        if (mode == lastParticleMode) return
        lastParticleMode = mode
        Log.i(TAG, "particles=$mode")
    }

    fun logParticleFallback(error: Throwable) {
        val key = "particles:${error.javaClass.simpleName}:${error.message}"
        if (key == lastFallback) return
        lastFallback = key
        Log.w(TAG, "particles=disabled reason=$key")
    }

    fun logPostMode(mode: String) {
        if (mode == lastPostMode) return
        lastPostMode = mode
        Log.i(TAG, "post=$mode")
    }

    fun logPostFallback(error: Throwable) {
        val key = "post:${error.javaClass.simpleName}:${error.message}"
        if (key == lastFallback) return
        lastFallback = key
        Log.w(TAG, "post=disabled reason=$key")
    }

    fun logInit(ms: Long) {
        Log.i(TAG, "glInit ms=$ms")
    }

    @Volatile
    private var lastCloudOverlay: String? = null

    fun logCloudOverlay(ready: Boolean, error: Throwable? = null) {
        val key = if (ready) "ready" else "fallback:${error?.javaClass?.simpleName}:${error?.message}"
        if (key == lastCloudOverlay) return
        lastCloudOverlay = key
        if (ready) Log.i(TAG, "cloudOverlay=$key") else Log.w(TAG, "cloudOverlay=$key")
    }
}
