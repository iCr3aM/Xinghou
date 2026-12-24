package com.xinghou.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import kotlinx.coroutines.launch

/**
 * 统一 Sheet 壳：弹簧进出场、动画结束后卸载、拖拽关闭、状态栏避让与 scrim。
 * 业务 Sheet 只负责内容，不再各自实现 ModalBottomSheet。
 */
@Composable
fun XinghouSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    heightFraction: Float = LayoutTokens.fifteenDaySheetHeightFraction,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val motionEnabled = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val sheetHeight = (screenHeightDp * heightFraction).coerceAtLeast(320.dp)
    val sheetHeightPx = with(density) { sheetHeight.toPx() }
    var dragPx by remember { mutableFloatStateOf(0f) }

    fun dismiss() {
        if (closing) return
        closing = true
        if (!motionEnabled) {
            onDismissRequest()
        } else {
            scope.launch {
                progress.animateTo(0f, MotionTokens.SheetOut)
                onDismissRequest()
            }
        }
    }

    LaunchedEffect(Unit) {
        if (motionEnabled) {
            progress.animateTo(1f, MotionTokens.SheetIn)
        }
    }

    Dialog(
        onDismissRequest = { dismiss() },
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val p = progress.value
        Box(
            modifier = modifier
                .fillMaxSize()
                .background(colors.scrimStrong.copy(alpha = 0.45f * p.coerceIn(0f, 1f)))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismiss() },
                ),
            contentAlignment = Alignment.BottomCenter,
        ) {
            val maxWidth = LayoutTokens.sheetMaxWidth
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(heightFraction.coerceIn(0.5f, 0.96f))
                    .graphicsLayer {
                        translationY = (1f - p) * sheetHeightPx + dragPx
                    }
                    .clip(ShapeTokens.Sheet)
                    .background(colors.sheet)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { },
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(24.dp)
                        .pointerInput(Unit) {
                            detectVerticalDragGestures(
                                onDragStart = { dragPx = 0f },
                                onDragCancel = { dragPx = 0f },
                                onDragEnd = {
                                    if (dragPx > 90.dp.toPx()) dismiss() else dragPx = 0f
                                },
                                onVerticalDrag = { change, amount ->
                                    change.consume()
                                    dragPx = (dragPx + amount).coerceAtLeast(0f)
                                },
                            )
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Box(
                        modifier = Modifier
                            .size(width = 36.dp, height = 4.dp)
                            .clip(ShapeTokens.Full)
                            .background(colors.inkTertiary.copy(alpha = 0.55f)),
                    )
                }
                content { dismiss() }
            }
        }
    }
}
