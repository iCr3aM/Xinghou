package com.xinghou.weather

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.xinghou.core.designsystem.theme.XinghouTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val container = (application as XinghouApplication).container
        setContent {
            XinghouTheme {
                XinghouNavHost(container = container)
            }
        }
    }
}