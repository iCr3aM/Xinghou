package com.xinghou.core.weatherscene.gl

import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLSurface
import android.opengl.GLES30
import android.view.Surface

internal class SceneGlException(message: String) : RuntimeException(message)

/**
 * 单会话 EGL14 封装：上下文与纹理/程序跨 Surface 附着保持存活；
 * 窗口 Surface 可反复 attach/detach，只有会话 release 时才销毁上下文。
 * 仅允许在持有该上下文的渲染线程上调用。
 */
internal class SceneEglCore {
    private var display: EGLDisplay = EGL14.EGL_NO_DISPLAY
    private var config: EGLConfig? = null
    private var context: EGLContext = EGL14.EGL_NO_CONTEXT
    private var windowSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var pbufferSurface: EGLSurface = EGL14.EGL_NO_SURFACE
    private var released = false

    val hasContext: Boolean get() = display != EGL14.EGL_NO_DISPLAY && context != EGL14.EGL_NO_CONTEXT
    val hasSurface: Boolean get() = windowSurface != EGL14.EGL_NO_SURFACE

    fun createContext() {
        if (hasContext) return
        display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        if (display == EGL14.EGL_NO_DISPLAY) throw SceneGlException("eglGetDisplay failed")
        val version = IntArray(2)
        if (!EGL14.eglInitialize(display, version, 0, version, 1)) {
            throw SceneGlException("eglInitialize failed: ${EGL14.eglGetError()}")
        }
        // 优先选同时支持 Window+Pbuffer 的配置；个别设备不支持组合时退回 Window-only，
        // 此时去掉离屏定格帧能力但不影响正常主场景渲染。
        fun chooseConfig(surfaceType: Int): EGLConfig? {
            val attrs = intArrayOf(
                EGL14.EGL_RED_SIZE, 8,
                EGL14.EGL_GREEN_SIZE, 8,
                EGL14.EGL_BLUE_SIZE, 8,
                EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_SURFACE_TYPE, surfaceType,
                EGL14.EGL_RENDERABLE_TYPE, EGL_OPENGL_ES3_BIT_KHR,
                EGL14.EGL_NONE,
            )
            val configs = arrayOfNulls<EGLConfig>(1)
            val numConfigs = IntArray(1)
            if (!EGL14.eglChooseConfig(display, attrs, 0, configs, 0, 1, numConfigs, 0) || numConfigs[0] <= 0) {
                return null
            }
            return configs[0]
        }
        val combined = chooseConfig(EGL14.EGL_WINDOW_BIT or EGL_PBUFFER_BIT)
        val chosen = combined ?: chooseConfig(EGL14.EGL_WINDOW_BIT)
            ?: throw SceneGlException("eglChooseConfig failed: ${EGL14.eglGetError()}")
        config = chosen
        val contextAttrs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
        context = EGL14.eglCreateContext(display, chosen, EGL14.EGL_NO_CONTEXT, contextAttrs, 0)
        if (context == EGL14.EGL_NO_CONTEXT) {
            releaseContext()
            throw SceneGlException("eglCreateContext failed: ${EGL14.eglGetError()}")
        }
        // 1x1 pbuffer 仅用于 Surface 分离期间保持上下文可用，以便离屏渲染转场定格帧。
        if (combined != null) {
            val pbufferAttrs = intArrayOf(
                EGL14.EGL_WIDTH, 1,
                EGL14.EGL_HEIGHT, 1,
                EGL14.EGL_NONE,
            )
            pbufferSurface = EGL14.eglCreatePbufferSurface(display, chosen, pbufferAttrs, 0)
        }
        released = false
    }

    /** 将上下文绑定到当前可用的表面（窗口或 pbuffer），供离屏定格帧渲染调用。 */
    fun makeCurrent(): Boolean {
        if (!hasContext) return false
        if (hasSurface) return EGL14.eglMakeCurrent(display, windowSurface, windowSurface, context)
        if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
            return EGL14.eglMakeCurrent(display, pbufferSurface, pbufferSurface, context)
        }
        return false
    }

    fun attach(surface: Surface): Boolean {
        if (!hasContext) createContext()
        detachWindowOnly()
        val attrs = intArrayOf(EGL14.EGL_NONE)
        windowSurface = EGL14.eglCreateWindowSurface(display, config, surface, attrs, 0)
        if (windowSurface == EGL14.EGL_NO_SURFACE) {
            return false
        }
        if (!EGL14.eglMakeCurrent(display, windowSurface, windowSurface, context)) {
            EGL14.eglDestroySurface(display, windowSurface)
            windowSurface = EGL14.EGL_NO_SURFACE
            return false
        }
        EGL14.eglSwapInterval(display, 1)
        val major = IntArray(1)
        GLES30.glGetIntegerv(GLES30.GL_MAJOR_VERSION, major, 0)
        if (major[0] < 3) {
            detachWindowOnly()
            throw SceneGlException("GLES 3.0 required, got major=${major[0]}")
        }
        return true
    }

    /** 解除窗口 Surface 但保留 EGL 上下文与 GL 资源；切到 pbuffer 以支持离屏定格帧。 */
    fun detach() {
        if (!hasContext) return
        if (hasSurface) {
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
                EGL14.eglMakeCurrent(display, pbufferSurface, pbufferSurface, context)
            } else {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)
            }
            EGL14.eglDestroySurface(display, windowSurface)
            windowSurface = EGL14.EGL_NO_SURFACE
        } else if (pbufferSurface != EGL14.EGL_NO_SURFACE) {
            EGL14.eglMakeCurrent(display, pbufferSurface, pbufferSurface, context)
        }
    }

    private fun detachWindowOnly() {
        if (hasSurface) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, context)
            EGL14.eglDestroySurface(display, windowSurface)
            windowSurface = EGL14.EGL_NO_SURFACE
        }
    }

    fun makeCurrentAgain(): Boolean = makeCurrent()

    fun surfaceWidth(): Int = querySurface(EGL14.EGL_WIDTH)

    fun surfaceHeight(): Int = querySurface(EGL14.EGL_HEIGHT)

    private fun querySurface(what: Int): Int {
        if (!hasSurface) return 0
        val value = IntArray(1)
        return if (EGL14.eglQuerySurface(display, windowSurface, what, value, 0)) value[0] else 0
    }

    fun swapBuffers(): Boolean = hasSurface && EGL14.eglSwapBuffers(display, windowSurface)

    fun releaseContext() {
        if (released) return
        released = true
        if (display != EGL14.EGL_NO_DISPLAY) {
            EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
            if (windowSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, windowSurface)
            if (pbufferSurface != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, pbufferSurface)
            if (context != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
            EGL14.eglReleaseThread()
            EGL14.eglTerminate(display)
        }
        windowSurface = EGL14.EGL_NO_SURFACE
        pbufferSurface = EGL14.EGL_NO_SURFACE
        context = EGL14.EGL_NO_CONTEXT
        config = null
        display = EGL14.EGL_NO_DISPLAY
    }

    private companion object {
        const val EGL_OPENGL_ES3_BIT_KHR = 0x0040
        const val EGL_PBUFFER_BIT = 0x0001
    }
}
