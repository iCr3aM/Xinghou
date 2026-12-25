package com.xinghou.core.designsystem.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.xinghou.core.designsystem.theme.LocalMotionEnabled
import com.xinghou.core.designsystem.theme.tokens.ComponentTokens
import com.xinghou.core.designsystem.theme.tokens.LayoutTokens
import com.xinghou.core.designsystem.theme.tokens.LocalXinghouColors
import com.xinghou.core.designsystem.theme.tokens.MotionTokens
import com.xinghou.core.designsystem.theme.tokens.ShapeTokens
import com.xinghou.core.designsystem.theme.tokens.XinghouTypeScale
import kotlinx.coroutines.launch

/** 统一 Sheet 头部：标题左对齐、右侧 48dp 关闭位，避免居中标题造成的左右占位不齐。 */
@Composable
fun XinghouSheetHeader(
    title: String,
    onClose: () -> Unit,
    closeDescription: String = "关闭",
    modifier: Modifier = Modifier,
) {
    val colors = LocalXinghouColors.current
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = ComponentTokens.Sheet.headerHeight)
            .padding(start = LayoutTokens.pageHorizontalPadding, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            color = colors.inkPrimary,
            style = XinghouTypeScale.SheetTitle,
            maxLines = 2,
            modifier = Modifier.weight(1f),
        )
        Box(
            modifier = Modifier
                .size(ComponentTokens.Sheet.closeTouch)
                .xinghouClickable(onClick = onClose, contentDescription = closeDescription),
            contentAlignment = Alignment.Center,
        ) {
            ObservatoryGlyph(ObservatoryIcon.CLOSE, Modifier.size(20.dp), color = colors.inkPrimary)
        }
    }
}

/**
 * 统一 Sheet 壳：贴在页面根 Box 内渲染，高度随内容自适应并以 heightFraction 为上限；
 * 弹簧进出场、动画结束后卸载、拖拽 / 返回键关闭、状态栏与内容区 scrim 覆盖。
 */
@Composable
fun XinghouSheet(
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    heightFraction: Float = LayoutTokens.fifteenDaySheetHeightFraction,
    fillHeight: Boolean = false,
    content: @Composable ColumnScope.(requestDismiss: () -> Unit) -> Unit,
) {
    val colors = LocalXinghouColors.current
    val motionEnabled = LocalMotionEnabled.current
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(if (motionEnabled) 0f else 1f) }
    var closing by remember { mutableStateOf(false) }
    val density = LocalDensity.current
    val screenHeightDp = LocalConfiguration.current.screenHeightDp.dp
    val sheetMaxHeight = (screenHeightDp * heightFraction.coerceIn(0.45f, 0.96f)).coerceAtLeast(280.dp)
    val sheetHeightPx = with(density) { sheetMaxHeight.toPx() }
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
        Column(
            modifier = Modifier
                .widthIn(max = LayoutTokens.sheetMaxWidth)
                .fillMaxWidth()
                .heightIn(max = sheetMaxHeight)
                .then(if (fillHeight) Modifier.height(sheetMaxHeight) else Modifier)
                .graphicsLayer {
                    translationY = (1f - p) * sheetHeightPx + dragPx
                }
                .clip(ShapeTokens.Sheet)
                .background(colors.sheet)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { },
                )
                .navigationBarsPadding()
                .padding(bottom = LayoutTokens.sheetContentBottomPadding),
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
                    }
                    .semantics { contentDescription = "拖动关闭面板" },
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
