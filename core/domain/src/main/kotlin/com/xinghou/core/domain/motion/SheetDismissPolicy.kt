package com.xinghou.core.domain.motion

/**
 * 面板下拉关闭阈值纯函数（domain 侧入口）。
 * 判定本体放在 core:model，使只依赖 model 的 designsystem 可直接调用而不反向依赖 domain。
 */
fun shouldDismissSheetOnDrag(dragPx: Float, thresholdPx: Float): Boolean =
    com.xinghou.core.model.shouldDismissSheetOnDrag(dragPx, thresholdPx)
