package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.StaticSceneBackdrop
import com.xinghou.core.weatherscene.cardSnapshotSize
import com.xinghou.core.weatherscene.drawImageCover
import kotlin.math.roundToInt

/**
 * 管理页卡片场景预览：按卡片自身宽高比请求同源 GL 离屏定格帧（不透明、无底部渐隐），
 * 定格帧未就绪时退回预烘焙整景叠加图并等比覆盖裁剪；不起额外 GL 会话、不读取第三方图片。
 */
@Composable
fun SceneThumbnail(
    plan: FramePlan,
    modifier: Modifier = Modifier,
) {
    val snapshots = LocalWeatherSceneSnapshots.current
    val heroTransition = LocalSceneHeroTransition.current
    val heroFraction = heroTransition?.heroFraction ?: 0.38f
    BoxWithConstraints(modifier = modifier) {
        val density = LocalDensity.current
        val cardWidthPx = with(density) { maxWidth.roundToPx() }.coerceAtLeast(1)
        val cardHeightPx = with(density) { maxHeight.roundToPx() }.coerceAtLeast(1)
        val (snapshotWidth, snapshotHeight) = remember(cardWidthPx, cardHeightPx, plan.tier) {
            cardSnapshotSize(cardWidthPx, cardHeightPx, plan.tier)
        }
        var snapshot by remember(plan, snapshotWidth, snapshotHeight, heroFraction) {
            mutableStateOf(snapshots?.peek(plan, snapshotWidth, snapshotHeight, heroFraction, opaque = true))
        }
        val requestToken = remember(plan, snapshotWidth, snapshotHeight, heroFraction) { Any() }
        val activeToken by rememberUpdatedState(requestToken)
        LaunchedEffect(plan, snapshots, snapshotWidth, snapshotHeight, heroFraction) {
            val cached = snapshots?.peek(plan, snapshotWidth, snapshotHeight, heroFraction, opaque = true)
            if (cached != null) {
                snapshot = cached
            } else if (snapshots != null) {
                snapshots.request(plan, snapshotWidth, snapshotHeight, heroFraction, opaque = true) { image ->
                    // 仅接受仍对应当前请求的结果，避免计划/尺寸变化后旧帧迟到覆盖闪烁。
                    if (activeToken === requestToken) snapshot = image
                }
            }
        }
        val image = snapshot
        Box(modifier = Modifier.fillMaxSize()) {
            if (image != null) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    drawRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color(plan.contentTopArgb),
                                Color(plan.contentMidArgb),
                                Color(plan.contentBottomArgb),
                            ),
                            startY = 0f,
                            endY = size.height,
                        ),
                    )
                    // 宽幅不透明定格帧与卡片同比例，drawImageCover 仅做安全等比裁剪，杜绝横向拉伸。
                    drawImageCover(
                        image = image,
                        dstSize = IntSize(
                            size.width.roundToInt().coerceAtLeast(1),
                            size.height.roundToInt().coerceAtLeast(1),
                        ),
                        anchorY = 0.5f,
                    )
                }
            } else {
                StaticSceneBackdrop(
                    plan = plan,
                    modifier = Modifier.fillMaxSize(),
                    overlayAlpha = 1f,
                    // 与 GL 定格帧（drawImageCover 默认 anchorY=0.5）同一竖向锚点：
                    // 静态回退 → GL 首帧交接无构图跳变（旧 0.25 顶部偏置与 GL 帧错位）。
                    anchorY = 0.5f,
                )
            }
        }
    }
}
