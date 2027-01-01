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
 * 供目的地管理卡片预览、管理↔首页过渡与低档位横滑背景复用。
 * 卡片宽幅帧池（3 MB）与竖屏帧池（5 MB）按字节 LRU 分开管理，互不淘汰。
 * 所有请求在主线程串行排队，在 GL 线程逐张渲染，回调回主线程；不创建额外 EGL 会话。
 */
class WeatherSceneSnapshotCache(
    private val maxCardBytes: Int = DEFAULT_CARD_BYTES,
    private val maxPortraitBytes: Int = DEFAULT_PORTRAIT_BYTES,
) {
    // 按字节预算分池：卡片宽幅帧池与竖屏帧池互不淘汰，保证 10/10 目的地点击时只取预热缓存。
    private data class Task(
        val key: String,
        val plan: FramePlan,
        val width: Int,
        val height: Int,
        val heroFraction: Float,
        val opaque: Boolean,
        val timeSeconds: Float,
    )

    private val mainHandler = Handler(Looper.getMainLooper())
    private fun lruFor(opaque: Boolean): LruCache<String, ImageBitmap> =
        if (opaque) cardLru else portraitLru

    private val cardLru = object : LruCache<String, ImageBitmap>(maxCardBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val portraitLru = object : LruCache<String, ImageBitmap>(maxPortraitBytes) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }
    private val queue = ArrayDeque<Task>()
    private val queuedKeys = HashSet<String>()
    private val callbacks = HashMap<String, MutableList<(ImageBitmap?) -> Unit>>()
    private var processing = false

    @Volatile
    var session: SceneSession? = null

    // 进入管理时冻结整个列表的会话相位，预取、卡片和共享容器使用相同的时间键。
    private var cardTimes: Map<String, Float> = emptyMap()

    fun freezeCardTimes(plans: List<FramePlan>) {
        val live = session ?: return
        cardTimes = plans.associate { it.bodyId to live.sceneTime(it.bodyId) }
    }

    fun cardTime(plan: FramePlan): Float? = cardTimes[plan.bodyId]

    fun updateSession(newSession: SceneSession?) {
        if (session !== newSession) cardTimes = emptyMap()
        session = newSession
    }

    fun peek(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        opaque: Boolean = false,
        timeSeconds: Float? = null,
    ): ImageBitmap? {
        val key = keyFor(plan, width, height, heroFraction, opaque, defaultSceneTime(plan, opaque, timeSeconds))
        val lru = lruFor(opaque)
        return synchronized(lru) { lru.get(key) }
    }

    /**
     * 请求指定 [plan] 的定格帧；命中缓存时同步回调，未命中时后台排队渲染。
     * [opaque] = true 时关闭底部渐隐与内容色 scrim，输出不透明场景帧（卡片宽幅预览用）。
     * [timeSeconds] 为空时：不透明卡帧优先用本次进入管理时的冻结相位；
     * 竖屏帧取会话实际动画时间的分桶值，不能用另一套 wall clock 哈希代替。
     * 返回已缓存位图（或 null）。
     */
    fun request(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        opaque: Boolean = false,
        timeSeconds: Float? = null,
        onReady: ((ImageBitmap?) -> Unit)? = null,
    ): ImageBitmap? {
        val effectiveTime = defaultSceneTime(plan, opaque, timeSeconds)
        val key = keyFor(plan, width, height, heroFraction, opaque, effectiveTime)
        synchronized(this) {
            val lru = lruFor(opaque)
            synchronized(lru) { lru.get(key) }?.let { cached ->
                if (onReady != null) mainHandler.post { onReady(cached) }
                return cached
            }
            if (onReady != null) {
                callbacks.getOrPut(key) { mutableListOf() }.add(onReady)
            }
            if (key !in queuedKeys) {
                queuedKeys.add(key)
                queue.addLast(
                    Task(
                        key = key,
                        plan = plan,
                        width = width.coerceIn(1, MAX_WIDTH),
                        height = height.coerceIn(1, MAX_HEIGHT),
                        heroFraction = heroFraction,
                        opaque = opaque,
                        timeSeconds = effectiveTime,
                    ),
                )
            }
            if (!processing) {
                processing = true
                processNext()
            }
            return null
        }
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
            opaque = currentTask.opaque,
            timeSeconds = currentTask.timeSeconds,
        ) { bitmap ->
            val image = bitmap?.asImageBitmap()
            if (image != null) {
                val lru = lruFor(currentTask.opaque)
                synchronized(lru) { lru.put(currentTask.key, image) }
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

    private fun defaultSceneTime(plan: FramePlan, opaque: Boolean, timeSeconds: Float?): Float =
        timeSeconds ?: if (opaque) {
            cardTime(plan) ?: deterministicSceneTime(plan.bodyId, clock())
        } else {
            session?.snapshotTime(plan.bodyId) ?: deterministicSceneTime(plan.bodyId, clock())
        }

    private fun keyFor(
        plan: FramePlan,
        width: Int,
        height: Int,
        heroFraction: Float,
        opaque: Boolean,
        timeSeconds: Float,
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
        append('|')
        append(if (opaque) 'o' else 'f')
        append('|')
        append((timeSeconds * 10f).roundToInt())
    }

    companion object {
        const val DEFAULT_CARD_BYTES = 3 * 1024 * 1024
        const val DEFAULT_PORTRAIT_BYTES = 5 * 1024 * 1024
        const val MAX_WIDTH = 360
        const val MAX_HEIGHT = 780
    }
}

/** 定格帧确定性动画相位：同一 10 分钟桶内稳定，卡片/首页/过渡取同源云动画面且不频繁失效缓存。 */
fun deterministicSceneTime(bodyId: String, epochMillis: Long): Float =
    ((bodyId.hashCode().toLong() xor (epochMillis / 600_000L)) and 0xFFFF).toFloat() / 60f

internal fun clock(): Long = System.currentTimeMillis()

/** 统一定格帧尺寸（保持整屏纵横比，上限 360×780）；低档位用 180 宽降低离屏渲染与内存成本。 */
fun sceneSnapshotSize(
    screenWidthDp: Int,
    screenHeightDp: Int,
    tier: QualityTier = QualityTier.HIGH,
): Pair<Int, Int> {
    val width = if (tier == QualityTier.LOW || tier == QualityTier.LITE) 180 else 270
    val height = (width.toFloat() * screenHeightDp.coerceAtLeast(1) / screenWidthDp.coerceAtLeast(1))
        .roundToInt()
        .coerceIn(width, WeatherSceneSnapshotCache.MAX_HEIGHT)
    return width to height
}

/** 按卡片实际宽高比生成宽幅定格帧尺寸（高/中档 360 宽、低档 240 宽），避免竖屏帧被拉伸或裁成窄条。 */
fun cardSnapshotSize(
    cardWidthPx: Int,
    cardHeightPx: Int,
    tier: QualityTier = QualityTier.HIGH,
): Pair<Int, Int> {
    val aspect = (cardWidthPx.coerceAtLeast(1).toFloat() / cardHeightPx.coerceAtLeast(1))
        .coerceIn(1.1f, 4.0f)
    val width = if (tier == QualityTier.LOW || tier == QualityTier.LITE) 240 else 360
    val height = (width / aspect).roundToInt().coerceIn(48, WeatherSceneSnapshotCache.MAX_HEIGHT)
    return width to height
}

/** 导航层持有的场景定格帧缓存；首页/管理页/转场层共享同一实例。 */
val LocalWeatherSceneSnapshots = staticCompositionLocalOf<WeatherSceneSnapshotCache?> { null }
