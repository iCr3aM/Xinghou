package com.xinghou.weather

import android.os.Build
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * C13 实机 TalkBack 验收探针：读取当前前台窗口的真实 AccessibilityNodeInfo 树，
 * 输出获得无障碍焦点的节点文本/描述/状态描述，以及预警轮播的「第 N 条，共 M 条」状态描述。
 * 仅在开启 TalkBack 的验收流程中通过 `am instrument -e class` 定向运行，输出以 A11Y_PROBE_ 前缀供采集脚本记录。
 */
@RunWith(AndroidJUnit4::class)
class AccessibilityProbeTest {

    @Test
    fun dumpAccessibilityFocusAndStateDescriptions() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val root = instrumentation.uiAutomation.rootInActiveWindow
        assertNotNull("当前前台窗口无障碍根节点不可为空", root)
        val focused = mutableListOf<String>()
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
            if (node.isAccessibilityFocused) {
                focused += "text=$text|desc=$desc|state=$state"
            }
            if (state.isNotEmpty()) {
                states += "text=$text|desc=$desc|state=$state"
            }
            for (index in 0 until node.childCount) {
                node.getChild(index)?.let { stack.add(it) }
            }
        }
        println("A11Y_PROBE_VISITED=$visited")
        println("A11Y_PROBE_FOCUSED=${focused.joinToString(" ;; ")}")
        println("A11Y_PROBE_STATES=${states.joinToString(" ;; ")}")
    }
}
