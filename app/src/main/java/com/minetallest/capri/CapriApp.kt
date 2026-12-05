package com.minetallest.capri

import android.app.ActivityManager
import android.app.Application
import android.app.UiModeManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import com.minetallest.capri.data.Device
import com.minetallest.capri.data.Store

class CapriApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Before anything can read them: after process death Android restores the activity with saved state,
        // which skips the code path that creates them.
        Store.init(this)
        Device.isTv = getSystemService(UiModeManager::class.java)?.currentModeType == Configuration.UI_MODE_TYPE_TELEVISION ||
            packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK)
        val am = getSystemService(ActivityManager::class.java)
        Device.lowEnd = am.isLowRamDevice || ActivityManager.MemoryInfo().also(am::getMemoryInfo).totalMem < 4L * 1024 * 1024 * 1024
    }
}
