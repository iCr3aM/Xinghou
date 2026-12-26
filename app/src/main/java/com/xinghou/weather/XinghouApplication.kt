package com.xinghou.weather

import android.app.Application

class XinghouApplication : Application() {
    lateinit var container: XinghouContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = XinghouContainer(this)
    }
}
