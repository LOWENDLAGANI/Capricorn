package com.capricorn.chat

import android.app.Application
import com.capricorn.chat.data.Backend

class CapricornApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Backend.init(this)
    }
}
