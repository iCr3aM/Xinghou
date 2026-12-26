package com.xinghou.core.scene

/**
 * 场景统一时间源：AGSL、GLES、回退与配色键均通过同一入口取时间，
 * 测试可注入固定时钟验证三路径月相/自转一致与跨分钟连续。
 */
object SceneTime {
    @Volatile
    private var clock: () -> Long = { System.currentTimeMillis() }

    fun nowMillis(): Long = clock()

    fun setClockForTest(source: () -> Long) {
        clock = source
    }

    fun resetClock() {
        clock = { System.currentTimeMillis() }
    }
}
