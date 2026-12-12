package com.smartmacro.app

import android.app.Application
import com.smartmacro.app.engine.Logger

class SmartMacroApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Logger.init(this)
        val prev = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            Logger.e("CRASH บน thread ${t.name}", e)
            prev?.uncaughtException(t, e)
        }
        Logger.i("แอปเริ่มทำงาน (Android API ${android.os.Build.VERSION.SDK_INT})")
    }
}
