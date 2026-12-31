package com.xinghou.core.weatherscene

/** 两侧各自保留纵向滚动位置，不能把已滚出屏城市的视口套用到相邻城市。 */
data class ScenePage(val plan: FramePlan, val scrollFraction: Float)

/** 一次发布整个窗口帧。左右指空间位置而非拖动方向，反向拖回时不重置场景。 */
@ConsistentCopyVisibility
data class SceneFrame private constructor(
    val left: ScenePage,
    val right: ScenePage?,
    val leftOffset: Float,
    val heroFraction: Float,
) {
    val rightOffset: Float get() = leftOffset - 1f
    val rightWeight: Float get() = leftOffset * leftOffset * (3f - 2f * leftOffset)
    // 即使两边都滚出 Hero，仍需更新两页各自的内容底色。
    val visible: Boolean get() = right != null || left.scrollFraction < 0.99f

    companion object {
        fun single(page: ScenePage, heroFraction: Float) = SceneFrame(page, null, 0f, heroFraction)

        fun between(left: ScenePage, right: ScenePage, progress: Float, heroFraction: Float): SceneFrame = when {
            progress <= 0f || left.plan.bodyId == right.plan.bodyId -> single(left, heroFraction)
            progress >= 1f -> single(right, heroFraction)
            else -> SceneFrame(left, right, progress, heroFraction)
        }
    }
}

/** 会话只取一次种子。每个目的地随同一 GL 时钟前进，翻页或掉 Surface 不重播。 */
internal class SceneClock(private val epochMillis: Long) {
    @Volatile private var elapsed = 0.0

    fun advance(seconds: Float) {
        elapsed += seconds
    }

    fun time(bodyId: String): Float = deterministicSceneTime(bodyId, epochMillis) + elapsed.toFloat()

    // 仅预览缓存做分桶，不把量化结果写回实时动画。
    fun snapshotTime(bodyId: String, bucketSeconds: Float): Float =
        deterministicSceneTime(bodyId, epochMillis) + (elapsed / bucketSeconds).toInt() * bucketSeconds
}
