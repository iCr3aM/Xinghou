package com.xinghou.weather

import android.os.Build
import androidx.benchmark.macro.CompilationMode
import androidx.benchmark.macro.FrameTimingMetric
import androidx.benchmark.macro.MacrobenchmarkScope
import androidx.benchmark.macro.StartupMode
import androidx.benchmark.macro.StartupTimingMetric
import androidx.benchmark.macro.junit4.BaselineProfileRule
import androidx.benchmark.macro.junit4.MacrobenchmarkRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assume
import org.junit.Rule
import org.junit.Test
import org.junit.rules.RuleChain
import org.junit.rules.TestRule
import org.junit.runner.RunWith
import org.junit.runners.model.Statement

private const val TARGET_PACKAGE = "com.xinghou.weather"

/**
 * Macrobenchmark 只能运行在独立自插桩 benchmark 测试模块，且 1.3.1 的 MacrobenchmarkRule 会授予
 * WRITE_EXTERNAL_STORAGE（API 33+ 已不可授予）。当前 :app androidTest 与目标同进程且在 API 35 上，
 * 因此先做环境能力检查：不满足时以 JUnit assumption 跳过，由 am start -W 与 dumpsys gfxinfo 回退实测。
 */
private fun requireBenchmarkEnvironmentRule(): TestRule = TestRule { base, _ ->
    object : Statement() {
        override fun evaluate() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val selfInstrumenting = instrumentation.context.packageName == instrumentation.targetContext.packageName
            Assume.assumeTrue(
                "Macrobenchmark 需独立自插桩 benchmark 模块且 API ≤32 才能授予 WRITE_EXTERNAL_STORAGE；" +
                    "当前 instrumentation=${instrumentation.context.packageName}，" +
                    "target=${instrumentation.targetContext.packageName}，SDK=${Build.VERSION.SDK_INT}。" +
                    "本机以 am start -W 与 dumpsys gfxinfo 回退采集真实性能数据。",
                selfInstrumenting && Build.VERSION.SDK_INT <= 32,
            )
            base.evaluate()
        }
    }
}

private fun MacrobenchmarkScope.scrollHomeOnce() {
    device.swipe(device.displayWidth / 2, device.displayHeight * 3 / 4, device.displayWidth / 2, device.displayHeight / 4, 24)
    device.waitForIdle()
}

private fun MacrobenchmarkScope.swipePageOnce() {
    device.swipe(device.displayWidth * 4 / 5, device.displayHeight / 6, device.displayWidth / 5, device.displayHeight / 6, 24)
    device.waitForIdle()
}

/** 冷启动基准：StartupTimingMetric，Cold 模式 5 次迭代。 */
@RunWith(AndroidJUnit4::class)
class XinghouStartupBenchmark {
    private val macrobenchmarkRule = MacrobenchmarkRule()

    @get:Rule
    val benchmarkRule: TestRule = RuleChain
        .outerRule(requireBenchmarkEnvironmentRule())
        .around(macrobenchmarkRule)

    @Test
    fun startupCold() {
        macrobenchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(StartupTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.COLD,
            iterations = 5,
            setupBlock = { pressHome() },
        ) {
            startActivityAndWait()
            device.waitForIdle()
        }
    }
}

/** 首页与分页滚动帧率基准：FrameTimingMetric。 */
@RunWith(AndroidJUnit4::class)
class XinghouScrollBenchmark {
    private val macrobenchmarkRule = MacrobenchmarkRule()

    @get:Rule
    val benchmarkRule: TestRule = RuleChain
        .outerRule(requireBenchmarkEnvironmentRule())
        .around(macrobenchmarkRule)

    @Test
    fun scrollHomeAndPager() {
        macrobenchmarkRule.measureRepeated(
            packageName = TARGET_PACKAGE,
            metrics = listOf(FrameTimingMetric()),
            compilationMode = CompilationMode.Partial(),
            startupMode = StartupMode.WARM,
            iterations = 3,
            setupBlock = { startActivityAndWait() },
        ) {
            repeat(3) { scrollHomeOnce() }
            repeat(2) { swipePageOnce() }
        }
    }
}

/** Baseline Profile 生成：覆盖首页首屏、纵向滚动与分页滑动。 */
@RunWith(AndroidJUnit4::class)
class XinghouBaselineProfileBenchmark {
    private val baselineRule = BaselineProfileRule()

    @get:Rule
    val baselineProfileRule: TestRule = RuleChain
        .outerRule(requireBenchmarkEnvironmentRule())
        .around(baselineRule)

    @Test
    fun generateBaselineProfile() {
        baselineRule.collect(packageName = TARGET_PACKAGE) {
            startActivityAndWait()
            device.waitForIdle()
            repeat(2) { scrollHomeOnce() }
            swipePageOnce()
            device.waitForIdle()
        }
    }
}
