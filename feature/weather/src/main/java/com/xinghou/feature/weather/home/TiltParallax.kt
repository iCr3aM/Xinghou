package com.xinghou.feature.weather.home

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import kotlin.math.atan2

/**
 * 传感器低通滤波视差：以竖持中性姿态为基准，由重力方向计算左右（roll）与上下（pitch）两个轴向的倾角。
 * 直接使用姿态角会在竖持时被 ±90° 钳死，因此统一取设备坐标系下的向上方向 (ux, uy, uz)：
 * 左右倾 = atan2(ux, uy)，前后倾 = atan2(-uz, uy)；两轴均限制在 ±0.55 rad 后做 alpha 0.12 低通。
 * 关闭动效或传感器不可用时归零。
 */
@Composable
internal fun rememberTiltParallax(enabled: Boolean): State<Offset> {
    val context = LocalContext.current
    val state = remember { mutableStateOf(Offset.Zero) }
    DisposableEffect(enabled) {
        if (!enabled) {
            state.value = Offset.Zero
            return@DisposableEffect onDispose { }
        }
        val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
        val sensor = manager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: manager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
        if (manager == null || sensor == null) return@DisposableEffect onDispose { }
        var fx = 0f
        var fy = 0f
        val listener = object : SensorEventListener {
            override fun onSensorChanged(event: SensorEvent) {
                val rawX: Float
                val rawY: Float
                if (event.sensor.type == Sensor.TYPE_ROTATION_VECTOR) {
                    val rm = FloatArray(9)
                    SensorManager.getRotationMatrixFromVector(rm, event.values)
                    // 设备坐标系下的世界向上方向：R^T * (0, 0, 1) = (R[6], R[7], R[8])
                    val upX = rm[6]
                    val upY = rm[7]
                    val upZ = rm[8]
                    rawX = atan2(upX, upY).coerceIn(-0.55f, 0.55f)
                    rawY = atan2(-upZ, upY).coerceIn(-0.55f, 0.55f)
                } else {
                    val ax = event.values[0]
                    val ay = event.values[1]
                    val az = event.values[2]
                    rawX = atan2(ax, ay).coerceIn(-0.55f, 0.55f)
                    rawY = atan2(-az, ay).coerceIn(-0.55f, 0.55f)
                }
                fx += (rawX - fx) * 0.12f
                fy += (rawY - fy) * 0.12f
                state.value = Offset(fx, fy)
            }

            override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
        }
        manager.registerListener(listener, sensor, SensorManager.SENSOR_DELAY_GAME)
        onDispose { manager.unregisterListener(listener) }
    }
    return state
}
