package com.xinghou.core.scene

import android.content.Context
import android.view.Choreographer
import android.view.SurfaceHolder
import android.view.SurfaceView
import com.google.android.filament.Camera
import com.google.android.filament.Engine
import com.google.android.filament.Renderer
import com.google.android.filament.Scene
import com.google.android.filament.SwapChain
import com.google.android.filament.View

/**
 * Filament 最小原型宿主：验证原生依赖接入、Engine / SwapChain / Renderer 初始化与首帧，
 * 为后续天空穹顶、云片与地表几何提供量测基线。渲染失败由调用方回退 AGSL。
 */
class FilamentProbeView(context: Context) : SurfaceView(context), SurfaceHolder.Callback {
    private var engine: Engine? = null
    private var renderer: Renderer? = null
    private var swapChain: SwapChain? = null
    private var scene: Scene? = null
    private var view: View? = null
    private var camera: Camera? = null
    private var frameCallback: Choreographer.FrameCallback? = null
    private var frames = 0
    var onFirstFrame: ((Long) -> Unit)? = null
    private var startedAt = 0L

    init {
        holder.addCallback(this)
    }

    override fun surfaceCreated(holder: SurfaceHolder) {
        runCatching {
            startedAt = System.nanoTime()
            val e = Engine.create()
            engine = e
            renderer = e.createRenderer()
            val s = e.createScene()
            val c = e.createCamera(e.entityManager.create())
            scene = s
            camera = c
            view = e.createView().apply {
                scene = s
                camera = c
            }
            swapChain = e.createSwapChain(holder.surface)
            renderer?.setClearOptions(
                Renderer.ClearOptions().apply {
                    clear = true
                    clearColor = floatArrayOf(0.42f, 0.30f, 0.24f, 1f)
                },
            )
            scheduleFrame()
        }.onFailure {
            release()
        }
    }

    private fun scheduleFrame() {
        val cb = object : Choreographer.FrameCallback {
            override fun doFrame(frameTimeNanos: Long) {
                val r = renderer ?: return
                val sc = swapChain ?: return
                val v = view ?: return
                if (r.beginFrame(sc, frameTimeNanos)) {
                    r.render(v)
                    r.endFrame()
                    if (frames == 0) onFirstFrame?.invoke(System.nanoTime() - startedAt)
                    frames++
                } else {
                    r.endFrame()
                }
                frameCallback = this
                Choreographer.getInstance().postFrameCallback(this)
            }
        }
        frameCallback = cb
        Choreographer.getInstance().postFrameCallback(cb)
    }

    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) = Unit
    override fun surfaceDestroyed(holder: SurfaceHolder) = release()

    fun release() {
        frameCallback?.let { Choreographer.getInstance().removeFrameCallback(it) }
        frameCallback = null
        runCatching { swapChain?.let { sc -> engine?.destroySwapChain(sc) } }
        runCatching { engine?.destroy() }
        renderer = null
        swapChain = null
        view = null
        scene = null
        camera = null
        engine = null
    }

    companion object {
        /** 运行时可探测：能创建 Engine 即视为原生库可用，异常时回退 AGSL。 */
        fun isAvailable(): Boolean = runCatching {
            val e = Engine.create()
            e.destroy()
            true
        }.getOrDefault(false)
    }
}
