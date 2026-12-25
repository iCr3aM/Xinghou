package com.xinghou.core.model

/**
 * 单行文本实测适配策略（纯函数）：从 [baseSp] 以 0.5sp 步进下降，
 * 直到 [fits] 为真或到达 [minSp]。系统字号放大由 sp 自身缩放承担，
 * 这里不做反向缩放；实际渲染由界面层用 TextMeasurer 提供 [fits]。
 */
fun fitSingleLineSp(baseSp: Float, minSp: Float, fits: (Float) -> Boolean): Float {
    if (baseSp <= minSp) return baseSp
    var sp = baseSp
    while (sp > minSp) {
        if (fits(sp)) return sp
        sp -= 0.5f
    }
    return maxOf(sp, minSp)
}
