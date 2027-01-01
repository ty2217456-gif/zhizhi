package com.zhizhi.app.data

import android.content.Context

class AppPrefs(context: Context) {
    private val sp = context.getSharedPreferences("zhizhi_prefs", Context.MODE_PRIVATE)

    var remindEvery10Min: Boolean
        get() = sp.getBoolean(KEY_REMIND_10_MIN, true)
        set(value) = sp.edit().putBoolean(KEY_REMIND_10_MIN, value).apply()

    var remindColorChange: Boolean
        get() = sp.getBoolean(KEY_REMIND_COLOR, true)
        set(value) = sp.edit().putBoolean(KEY_REMIND_COLOR, value).apply()

    var remindVibrate: Boolean
        get() = sp.getBoolean(KEY_REMIND_VIBRATE, true)
        set(value) = sp.edit().putBoolean(KEY_REMIND_VIBRATE, value).apply()

    fun getMonitoredPackages(): Set<String> {
        val saved = sp.getStringSet(KEY_MONITORED_PACKAGES, null)
        return saved?.toSet() ?: DEFAULT_VIDEO_PACKAGES
    }

    fun setMonitoredPackages(packages: Set<String>) {
        sp.edit().putStringSet(KEY_MONITORED_PACKAGES, packages).apply()
    }

    fun isMonitored(packageName: String): Boolean {
        return getMonitoredPackages().contains(packageName)
    }

    companion object {
        private const val KEY_REMIND_10_MIN = "remind_10_min"
        private const val KEY_REMIND_COLOR = "remind_color"
        private const val KEY_REMIND_VIBRATE = "remind_vibrate"
        private const val KEY_MONITORED_PACKAGES = "monitored_packages"

        val DEFAULT_VIDEO_PACKAGES = setOf(
            "com.ss.android.ugc.aweme",   // 抖音
            "tv.danmaku.bili",            // 哔哩哔哩
            "com.smile.gifmaker",         // 快手
            "com.xingin.xhs"              // 小红书
        )

        val DEFAULT_QUICK_PURPOSES = listOf("查资料", "回消息", "放松")
    }
}
