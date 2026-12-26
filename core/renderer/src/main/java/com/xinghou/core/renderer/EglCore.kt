package com.xinghou.core.renderer

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.view.Surface

internal class GlesInitException(message: String) : RuntimeException(message)

/**
 * EGL14 封装：优先创建 GLES 3.1 上下文（compute/SSBO），不支持时回退 GLES 3.0；退出顺序参考 Grafika EglCore。
 * 仅允许在持有该上下文的渲染线程上调用。
 */
internal class EglCore(private val preferGles31: Boolean = true) {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var windowSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var released = false

    /** 当前上下文是否为 GLES 3.1+（决定粒子走 compute 还是无状态顶点回退）。 */
    var gles31: Boolean = false
        private set

    fun create(surface: Surface) {
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) throw GlesInitException("eglGetDisplay failed")
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw GlesInitException("eglInitialize failed: ${EGL14.eglGetError()}")
        }
        val configAttrs = intArrayOf(
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_WINDOW_BIT,
            EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_NONE,
        )
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)
        if (!EGL14.eglChooseConfig(display, configAttrs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
            throw GlesInitException("eglChooseConfig failed: ${EGL14.eglGetError()}")
        }
        val config = configs[0] ?: throw GlesInitException("eglChooseConfig returned null")
        val context31Attrs = intArrayOf(
            EGL_CONTEXT_MAJOR_VERSION, 3,
            EGL_CONTEXT_MINOR_VERSION, 1,
            EGL14.EGL_NONE,
        )
        var created = if (preferGles31) {
            EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, context31Attrs, 0)
        } else {
            EGL14.EGL_NO_CONTEXT
        }
        gles31 = created != EGL14.EGL_NO_CONTEXT
        if (!gles31) {
            val contextAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            created = EGL14.eglCreateContext(display, config, EGL14.EGL_NO_CONTEXT, contextAttrs, 0)
        }
        context = created
        if (context == EGL14.EGL_NO_CONTEXT) {
            throw GlesInitException("eglCreateContext failed: ${EGL14.eglGetError()}")
        }
        val surfaceAttrs = intArrayOf(EGL14.EGL_NONE)
        windowSurface = EGL14.eglCreateWindowSurface(display, config, surface, surfaceAttrs, 0)
        if (windowSurface == EGL14.EGL_NO_SURFACE) {
            throw GlesInitException("eglCreateWindowSurface failed: ${EGL14.eglGetError()}")
        }
        if (!EGL14.eglMakeCurrent(display, windowSurface, windowSurface, context)) {
            throw GlesInitException("eglMakeCurrent failed: ${EGL14.eglGetError()}")
        }
        // 复核实际上下文版本：部分驱动可能忽略 minor 请求而返回 3.0
        val major = IntArray(1)
        val minor = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, major, 0)
        GLES30.glGetIntegerv(GLES30.GL_MINOR_VERSION, minor, 0)
        gles31 = gles31 && (major[0] > 3 || (major[0] == 3 && minor[0] >= 1))
        EGL14.eglSwapInterval(display, 1)
    }

    fun surfaceWidth(): Int = querySurface(EGL14.EGL_WIDTH)

    fun surfaceHeight(): Int = querySurface(EGL14.EGL_HEIGHT)

    private fun querySurface(what: Int): Int {
        val value = IntArray(1)
        return if (EGL14.eglQuerySurface(display, windowSurface, what, value, 0)) value[0] else 0
    }

    fun swapBuffers(): Boolean = EGL14.eglSwapBuffers(display, windowSurface)

    fun release() {
        if (released) return
        released = true
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (windowSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, windowSurface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
        windowSurface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        display = EGL14.EGL_NO_DISPLAY
        gles31 = false
    }

    private companion object {
        const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        const val EGL_CONTEXT_MAJOR_VERSION = 0x3098
        const val EGL_CONTEXT_MINOR_VERSION = 0x30FB
    }
}
