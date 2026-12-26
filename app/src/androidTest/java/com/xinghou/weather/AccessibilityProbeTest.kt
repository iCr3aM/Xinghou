package com.xinghou.weather

import android.os.Build
import android.os.SystemClock
import android.view.MotionEvent
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * C13 实机无障碍验收探针：自行启动 MainActivity，切到含多条预警的地球页，
 * 读取当前前台窗口真实 AccessibilityNodeInfo 树中的 stateDescription（TalkBack 朗读依据）。
 * 仅在验收流程中通过 `am instrument -e class` 定向运行；输出以 A11Y_PROBE_ 前缀供采集脚本记录。
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityProbeTest {

    @Test
    fun activeWindowExposesAlertCarouselStateDescription() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            Thread.sleep(3000)
            val metrics = instrumentation.targetContext.resources.displayMetrics
            val x = metrics.widthPixels / 2
            val y = (metrics.heightPixels - 62f * metrics.density).toInt()
            val pfd = instrumentation.uiAutomation.executeShellCommand("input tap $x $y")
            java.io.FileInputStream(pfd.fileDescriptor).use { it.readBytes() }
            pfd.close()
            Thread.sleep(3000)
            val root = instrumentation.uiAutomation.rootInActiveWindow
            assertNotNull("当前前台窗口无障碍根节点不可为空", root)
            val states = mutableListOf<String>()
            val stack = ArrayDeque<AccessibilityNodeInfo>()
            stack.add(root!!)
            var visited = 0
            while (stack.isNotEmpty()) {
                val node = stack.removeLast()
                visited++
                val text = node.text?.toString().orEmpty().replace("\n", " ")
                val desc = node.contentDescription?.toString().orEmpty().replace("\n", " ")
                val state = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    node.stateDescription?.toString().orEmpty().replace("\n", " ")
                } else {
                    ""
                }
                if (state.isNotEmpty()) {
                    states += "text=$text|desc=$desc|state=$state"
                }
                for (index in 0 until node.childCount) {
                    node.getChild(index)?.let { stack.add(it) }
                }
            }
            println("A11Y_PROBE_VISITED=$visited")
            println("A11Y_PROBE_STATES=${states.joinToString(" ;; ")}")
            println("A11Y_PROBE_DEBUG=rootPkg=${root.packageName}|children=${root.childCount}|tap=$x,$y")
            assertTrue("前台无障碍节点树遍历数应大于 0", visited > 0)
            assertTrue(
                "轮播页应存在 stateDescription「第 N 条，共 M 条」，实际=$states",
                states.any { it.contains("第 ") && it.contains("共 ") },
            )
        } finally {
            scenario.close()
        }
    }
}
