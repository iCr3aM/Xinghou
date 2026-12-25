package com.xinghou.core.model

/** 面板下拉关闭阈值判定：仅正阈值且下拉位移严格超过阈值时触发。 */
fun shouldDismissSheetOnDrag(dragPx: Float, thresholdPx: Float): Boolean =
    thresholdPx > 0f && dragPx > thresholdPx
