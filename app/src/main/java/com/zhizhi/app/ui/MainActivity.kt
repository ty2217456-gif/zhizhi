package com.zhizhi.app.ui

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.text.TextUtils
import android.view.Gravity
import android.widget.CheckBox
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.lifecycleScope
import com.zhizhi.app.R
import com.zhizhi.app.ZhiZhiApp
import com.zhizhi.app.databinding.ActivityMainBinding
import com.zhizhi.app.service.VideoMonitorService
import com.zhizhi.app.util.TimeFormat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding

    private val knownApps = listOf(
        "com.ss.android.ugc.aweme" to "抖音",
        "tv.danmaku.bili" to "哔哩哔哩",
        "com.smile.gifmaker" to "快手",
        "com.xingin.xhs" to "小红书",
        "com.tencent.mm" to "微信（含视频号）"
    )

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)

        setupSwitches()
        setupPermissionButtons()
        setupMonitoredApps()
    }

    override fun onResume() {
        super.onResume()
        refreshPermissionStatus()
        refreshStats()
    }

    private fun setupSwitches() {
        val prefs = ZhiZhiApp.instance.prefs
        binding.switchRemind10Min.isChecked = prefs.remindEvery10Min
        binding.switchRemindColor.isChecked = prefs.remindColorChange
        binding.switchRemindVibrate.isChecked = prefs.remindVibrate
        binding.switchRemindColor.isEnabled = prefs.remindEvery10Min
        binding.switchRemindVibrate.isEnabled = prefs.remindEvery10Min

        binding.switchRemind10Min.setOnCheckedChangeListener { _, checked ->
            prefs.remindEvery10Min = checked
            binding.switchRemindColor.isEnabled = checked
            binding.switchRemindVibrate.isEnabled = checked
        }
        binding.switchRemindColor.setOnCheckedChangeListener { _, checked ->
            prefs.remindColorChange = checked
        }
        binding.switchRemindVibrate.setOnCheckedChangeListener { _, checked ->
            prefs.remindVibrate = checked
        }
    }

    private fun setupPermissionButtons() {
        binding.btnOpenAccessibility.setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        binding.btnOpenOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
        binding.btnOpenAppSettings.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }
    }

    private fun setupMonitoredApps() {
        val prefs = ZhiZhiApp.instance.prefs
        val current = prefs.getMonitoredPackages().toMutableSet()
        binding.layoutMonitoredApps.removeAllViews()

        for ((pkg, label) in knownApps) {
            val cb = CheckBox(this).apply {
                text = "$label ($pkg)"
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                isChecked = current.contains(pkg)
                setOnCheckedChangeListener { _, checked ->
                    val updated = prefs.getMonitoredPackages().toMutableSet()
                    if (checked) updated.add(pkg) else updated.remove(pkg)
                    prefs.setMonitoredPackages(updated)
                }
            }
            binding.layoutMonitoredApps.addView(cb)
        }
    }

    private fun refreshPermissionStatus() {
        val accEnabled = isAccessibilityServiceEnabled()
        val overlayEnabled = Settings.canDrawOverlays(this)

        binding.tvAccessibilityStatus.text = if (accEnabled) "无障碍服务：已开启" else "无障碍服务：未开启"
        binding.tvAccessibilityStatus.setTextColor(
            ContextCompat.getColor(this, if (accEnabled) R.color.status_ok else R.color.status_warn)
        )

        binding.tvOverlayStatus.text = if (overlayEnabled) "悬浮窗权限：已开启" else "悬浮窗权限：未开启"
        binding.tvOverlayStatus.setTextColor(
            ContextCompat.getColor(this, if (overlayEnabled) R.color.status_ok else R.color.status_warn)
        )
    }

    private fun refreshStats() {
        val today = TimeFormat.todayKey()
        val dao = ZhiZhiApp.instance.database.watchSessionDao()

        lifecycleScope.launch {
            val (count, totalMs, summaries, records) = withContext(Dispatchers.IO) {
                Quad(
                    dao.getCountByDate(today),
                    dao.getTotalDurationByDate(today),
                    dao.getPurposeSummaryByDate(today),
                    dao.getByDate(today)
                )
            }

            binding.tvTodayCount.text = count.toString()
            binding.tvTodayDuration.text = TimeFormat.formatHumanDuration(totalMs)

            binding.layoutPurposeBreakdown.removeAllViews()
            if (summaries.isEmpty()) {
                binding.layoutPurposeBreakdown.addView(emptyHint("今天还没有记录"))
            } else {
                for (item in summaries) {
                    binding.layoutPurposeBreakdown.addView(
                        buildRow(
                            left = "${item.purpose}（${item.count}次）",
                            right = TimeFormat.formatHumanDuration(item.totalDurationMs)
                        )
                    )
                }
            }

            binding.layoutTodayRecords.removeAllViews()
            if (records.isEmpty()) {
                binding.layoutTodayRecords.addView(emptyHint("打开监控的视频 App 并完成后，记录会出现在这里"))
            } else {
                for (r in records) {
                    val range = "${TimeFormat.formatClock(r.startTimeMs)} - ${TimeFormat.formatClock(r.endTimeMs)}"
                    binding.layoutTodayRecords.addView(
                        buildRow(
                            left = "${r.purpose} · ${r.appName} ($range)",
                            right = TimeFormat.formatHumanDuration(r.durationMs)
                        )
                    )
                }
            }
        }
    }

    private fun buildRow(left: String, right: String): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, 8, 0, 8)
            addView(
                TextView(this@MainActivity).apply {
                    text = left
                    textSize = 13f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_primary))
                    layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                }
            )
            addView(
                TextView(this@MainActivity).apply {
                    text = right
                    textSize = 13f
                    setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
                }
            )
        }
    }

    private fun emptyHint(text: String): TextView {
        return TextView(this).apply {
            this.text = text
            textSize = 13f
            setTextColor(ContextCompat.getColor(this@MainActivity, R.color.text_secondary))
            setPadding(0, 6, 0, 6)
        }
    }

    private fun isAccessibilityServiceEnabled(): Boolean {
        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val expected = "$packageName/${VideoMonitorService::class.java.name}"
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            if (splitter.next().equals(expected, ignoreCase = true)) {
                return true
            }
        }
        return false
    }

    private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
