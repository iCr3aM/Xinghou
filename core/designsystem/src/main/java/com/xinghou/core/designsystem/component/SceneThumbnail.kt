package com.xinghou.core.designsystem.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.xinghou.core.weatherscene.FramePlan
import com.xinghou.core.weatherscene.LocalWeatherSceneSnapshots
import com.xinghou.core.weatherscene.StaticSceneBackdrop
import com.xinghou.core.weatherscene.sceneSnapshotSize
import kotlin.math.roundToInt

/**
 * 管理页卡片场景预览：优先使用与首页同源的 GL 离屏定格帧（真实体积云/降水/光照），
 * 定格帧未就绪时退回预烘焙整景叠加图；不起额外 GL 会话、不读取第三方图片。
 */
@Composable
fun SceneThumbnail(
    plan: FramePlan,
    modifier: Modifier = Modifier,
) {
    val snapshots = LocalWeatherSceneSnapshots.current
    val heroTransition = LocalSceneHeroTransition.current
    val config = LocalConfiguration.current
    val (snapshotWidth, snapshotHeight) = remember(config.screenWidthDp, config.screenHeightDp, plan.tier) {
        sceneSnapshotSize(config.screenWidthDp, config.screenHeightDp, plan.tier)
    }
    val heroFraction = heroTransition?.heroFraction ?: 0.38f
    var snapshot by remember(plan, snapshotWidth, snapshotHeight, heroFraction) {
        mutableStateOf(snapshots?.peek(plan, snapshotWidth, snapshotHeight, heroFraction))
    }
    LaunchedEffect(plan, snapshots, snapshotWidth, snapshotHeight, heroFraction) {
        val cached = snapshots?.peek(plan, snapshotWidth, snapshotHeight, heroFraction)
        if (cached != null) {
            snapshot = cached
        } else if (snapshots != null) {
            snapshots.request(plan, snapshotWidth, snapshotHeight, heroFraction) { image ->
                snapshot = image
            }
        }
    }
    val image = snapshot
    Box(modifier = modifier) {
        if (image != null) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                // 定格帧本身包含与首页一致的底部渐隐 alpha，下面铺同源内容色渐变衔接。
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
                drawImage(
                    image = image,
                    srcOffset = IntOffset.Zero,
                    srcSize = IntSize(image.width, image.height),
                    dstOffset = IntOffset.Zero,
                    dstSize = IntSize(size.width.roundToInt().coerceAtLeast(1), size.height.roundToInt().coerceAtLeast(1)),
                    filterQuality = FilterQuality.Medium,
                )
            }
        } else {
            StaticSceneBackdrop(
                plan = plan,
                modifier = Modifier.fillMaxSize(),
                overlayAlpha = 1f,
            )
        }
    }
}
