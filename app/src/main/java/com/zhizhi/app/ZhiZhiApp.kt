package com.zhizhi.app

import android.app.Application
import com.zhizhi.app.data.AppDatabase
import com.zhizhi.app.data.AppPrefs

class ZhiZhiApp : Application() {
    lateinit var database: AppDatabase
        private set
    lateinit var prefs: AppPrefs
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = AppDatabase.getInstance(this)
        prefs = AppPrefs(this)
    }

    companion object {
        lateinit var instance: ZhiZhiApp
            private set
    }
}
