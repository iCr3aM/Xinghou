package com.xinghou.core.weatherscene

import android.os.Handler
import android.os.Looper
import android.util.LruCache
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.xinghou.core.weatherscene.gl.SceneSession
import kotlin.math.roundToInt

/**
 * 首页场景定格帧缓存：使用 SceneSession 离屏 FBO 渲染当前真实 GL 场景，
 * 供目的地管理卡片预览、管理↔首页过渡源/目标画面与横向切页跟手背景复用。
 * 所有请求在主线程串行排队，在 GL 线程逐张渲染，回调回主线程；不创建额外 EGL 会话。
 */
class WeatherSceneSnapshotCache(private val maxEntries: Int = DEFAULT_MAX_ENTRIES) {
    private data class Task(
        val key: String,
        val plan: FramePlan,
        val width: Int,
        val height: Int,
        val heroFraction: Float,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private val lru = object : LruCache<String, ImageBitmap>(maxEntries) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = 1
    }
    private val queue = ArrayDeque<Task>()
    private val queuedKeys = HashSet<String>()
    private val callbacks = HashMap<String, MutableList<(ImageBitmap?) -> Unit>>()
    private var processing = false

    @Volatile
    var session: SceneSession? = null

    fun updateSession(newSession: SceneSession?) {
        session = newSession
    }

    fun peek(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
    ): ImageBitmap? {
        val key = keyFor(plan, width, height, heroFraction)
        return synchronized(lru) { lru.get(key) }
    }

    /**
     * 请求指定 [plan] 的定格帧；命中缓存时同步回调，未命中时后台排队渲染。
     * 返回已缓存位图（或 null）。
     */
    fun request(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        onReady: ((ImageBitmap?) -> Unit)? = null,
    ): ImageBitmap? {
        val key = keyFor(plan, width, height, heroFraction)
        synchronized(this) {
            lru.get(key)?.let { cached ->
                if (onReady != null) mainHandler.post { onReady(cached) }
                return cached
            }
            if (onReady != null) {
                callbacks.getOrPut(key) { mutableListOf() }.add(onReady)
            }
            if (key !in queuedKeys) {
                queuedKeys.add(key)
                queue.addLast(Task(key, plan, width.coerceIn(1, MAX_WIDTH), height.coerceIn(1, MAX_HEIGHT), heroFraction))
            }
            if (!processing) {
                processing = true
                processNext()
            }
            return null
        }
    }

    /** 仅当缓存中已存在时回调，不触发排队渲染（用于预加载后按需取图）。 */
    fun peekOrRequest(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        prefetch: Boolean,
        onReady: ((ImageBitmap?) -> Unit)? = null,
    ): ImageBitmap? {
        val cached = peek(plan, width, height, heroFraction)
        if (cached != null) {
            onReady?.invoke(cached)
            return cached
        }
        if (!prefetch) return null
        return request(plan, width, height, heroFraction, onReady)
    }

    private fun processNext() {
        val task: Task?
        val activeSession: SceneSession?
        synchronized(this) {
            task = queue.removeFirstOrNull()
            activeSession = session
            if (task == null) {
                processing = false
                return
            }
        }
        val currentTask = task ?: return
        if (activeSession == null) {
            finish(currentTask.key, null)
            return
        }
        activeSession.requestSnapshotFor(
            plan = currentTask.plan,
            width = currentTask.width,
            height = currentTask.height,
            heroFraction = currentTask.heroFraction,
        ) { bitmap ->
            val image = bitmap?.asImageBitmap()
            if (image != null) {
                synchronized(this) { lru.put(currentTask.key, image) }
            }
            finish(currentTask.key, image)
        }
    }

    private fun finish(key: String, image: ImageBitmap?) {
        val waiting: List<(ImageBitmap?) -> Unit>
        synchronized(this) {
            queuedKeys.remove(key)
            waiting = callbacks.remove(key) ?: emptyList()
            processing = false
        }
        for (callback in waiting) {
            runCatching { callback(image) }
        }
        synchronized(this) {
            if (queue.isNotEmpty() && !processing) {
                processing = true
                processNext()
            }
        }
    }

    private fun keyFor(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
    ): String = buildString {
        append(plan.bodyId)
        append('|')
        append(plan.hashCode())
        append('|')
        append(width)
        append('x')
        append(height)
        append('|')
        append((heroFraction.coerceIn(0.05f, 1f) * 100f).roundToInt())
    }

    companion object {
        const val DEFAULT_MAX_ENTRIES = 8
        const val MAX_WIDTH = 360
        const val MAX_HEIGHT = 780
    }
}

/** 统一定格帧尺寸（保持整屏纵横比，上限 360×780），首页预取、卡片预览与转场共用同一缓存键。 */
fun sceneSnapshotSize(screenWidthDp: Int, screenHeightDp: Int): Pair<Int, Int> {
    val width = 270
    val height = (270f * screenHeightDp.coerceAtLeast(1) / screenWidthDp.coerceAtLeast(1))
        .roundToInt()
        .coerceIn(270, WeatherSceneSnapshotCache.MAX_HEIGHT)
    return width to height
}

/** 导航层持有的场景定格帧缓存；首页/管理页/转场层共享同一实例。 */
val LocalWeatherSceneSnapshots = staticCompositionLocalOf<WeatherSceneSnapshotCache?> { null }
