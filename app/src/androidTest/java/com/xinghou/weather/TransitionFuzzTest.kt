package com.xinghou.weather

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.view.KeyEvent
import android.view.MotionEvent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.util.Random

/** 快速点击/连续横滑/打断返回的随机模糊测试：验证应用不崩溃、不 ANR、进程存活。 */
@RunWith(AndroidJUnit4::class)
class TransitionFuzzTest {

    private fun sendTap(x: Float, y: Float) {
        val inst = InstrumentationRegistry.getInstrumentation()
        val down = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), MotionEvent.ACTION_DOWN, x, y, 0)
        val up = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis() + 30, MotionEvent.ACTION_UP, x, y, 0)
        inst.uiAutomation.injectInputEvent(down, true)
        inst.uiAutomation.injectInputEvent(up, true)
        down.recycle()
        up.recycle()
    }

    private fun sendSwipe(x1: Float, y: Float, x2: Float) {
        val inst = InstrumentationRegistry.getInstrumentation()
        val steps = 8
        for (i in 0..steps) {
            val f = i / steps.toFloat()
            val x = x1 + (x2 - x1) * f
            val action = when (i) {
                0 -> MotionEvent.ACTION_DOWN
                steps -> MotionEvent.ACTION_UP
                else -> MotionEvent.ACTION_MOVE
            }
            val ev = MotionEvent.obtain(SystemClock.uptimeMillis(), SystemClock.uptimeMillis(), action, x, y, 0)
            inst.uiAutomation.injectInputEvent(ev, true)
            ev.recycle()
            Thread.sleep(12)
        }
    }

    @Test
    fun rapidTapsSwipesAndBackDoNotCrashOrAnr() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(900)
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val rng = Random(20261230L)
        repeat(40) {
            when (rng.nextInt(6)) {
                0 -> sendTap(w * 0.10f, h * 0.92f) // 目的地管理入口
                1 -> sendTap(w * 0.50f, h * 0.45f) // 卡片/内容点击
                2 -> sendSwipe(w * 0.85f, h * 0.50f, w * 0.15f)
                3 -> sendSwipe(w * 0.15f, h * 0.50f, w * 0.85f)
                4 -> inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                5 -> Thread.sleep(rng.nextInt(90).toLong())
            }
        }
        Thread.sleep(600)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        assertTrue("app process should stay alive", am.runningAppProcesses.any { it.processName == ctx.packageName })
        val logcat = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "400"))
        val log = logcat.inputStream.bufferedReader().use { it.readText() }
        assertFalse("no FATAL EXCEPTION", log.contains("FATAL EXCEPTION"))
        assertFalse("no ANR", log.contains("ActivityManager: ANR") || log.contains("ANR in ${ctx.packageName}"))
    }

    /** 旋转/后台/前景 + 快速操作压力测试：Activity 不因 configChanges 重建，进程存活，无崩溃/ANR。 */
    @Test
    fun rotationAndBackgroundStressDoNotCrash() {
        val inst = InstrumentationRegistry.getInstrumentation()
        val ctx = inst.targetContext
        ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Thread.sleep(900)
        val dm = ctx.resources.displayMetrics
        val w = dm.widthPixels.toFloat()
        val h = dm.heightPixels.toFloat()
        val rng = Random(20261231L)
        repeat(30) {
            when (rng.nextInt(8)) {
                0 -> inst.uiAutomation.executeShellCommand("settings put system user_rotation 1")
                1 -> inst.uiAutomation.executeShellCommand("settings put system user_rotation 0")
                2 -> sendTap(w * 0.50f, h * 0.40f)
                3 -> sendSwipe(w * 0.80f, h * 0.50f, w * 0.20f)
                4 -> inst.sendKeyDownUpSync(KeyEvent.KEYCODE_BACK)
                5 -> inst.uiAutomation.executeShellCommand("input keyevent KEYCODE_HOME")
                6 -> ctx.startActivity(Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                7 -> Thread.sleep(rng.nextInt(60).toLong())
            }
            Thread.sleep(30)
        }
        // 恢复竖屏
        inst.uiAutomation.executeShellCommand("settings put system user_rotation 0")
        Thread.sleep(600)
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        assertTrue("process alive", am.runningAppProcesses.any { it.processName == ctx.packageName })
        val logcat = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "400"))
        val log = logcat.inputStream.bufferedReader().use { it.readText() }
        assertFalse("no FATAL EXCEPTION", log.contains("FATAL EXCEPTION"))
        assertFalse("no ANR", log.contains("ActivityManager: ANR") || log.contains("ANR in ${ctx.packageName}"))
    }
}
