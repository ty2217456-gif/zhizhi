package com.zhizhi.app.service

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.Gravity
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.EditText
import android.widget.TextView
import androidx.core.content.ContextCompat
import com.zhizhi.app.R
import com.zhizhi.app.util.TimeFormat
import kotlin.math.abs

class OverlayController(private val context: Context) {

    private val windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop

    private var promptView: View? = null
    private var capsuleView: View? = null
    private var capsuleParams: WindowManager.LayoutParams? = null
    private var capsuleTv: TextView? = null
    private var capsuleActions: View? = null

    private val stageColors = listOf(
        R.color.capsule_stage_0,
        R.color.capsule_stage_1,
        R.color.capsule_stage_2,
        R.color.capsule_stage_3
    )

    fun showPrompt(
        appName: String,
        initialText: String = "",
        onConfirm: (String) -> Unit,
        onCancel: () -> Unit
    ) {
        hidePrompt()

        val view = LayoutInflater.from(context).inflate(R.layout.overlay_prompt, null)
        val tvAppName = view.findViewById<TextView>(R.id.tvPromptAppName)
        val etPurpose = view.findViewById<EditText>(R.id.etPurpose)
        val chip1 = view.findViewById<Button>(R.id.chip1)
        val chip2 = view.findViewById<Button>(R.id.chip2)
        val chip3 = view.findViewById<Button>(R.id.chip3)
        val btnCancel = view.findViewById<Button>(R.id.btnPromptCancel)
        val btnConfirm = view.findViewById<Button>(R.id.btnPromptConfirm)

        tvAppName.text = "即将进入 · $appName"
        if (initialText.isNotEmpty()) {
            etPurpose.setText(initialText)
            etPurpose.setSelection(initialText.length)
        }

        val quickSelect = { text: String ->
            hideKeyboard(etPurpose)
            onConfirm(text)
        }
        chip1.setOnClickListener { quickSelect(chip1.text.toString()) }
        chip2.setOnClickListener { quickSelect(chip2.text.toString()) }
        chip3.setOnClickListener { quickSelect(chip3.text.toString()) }

        btnCancel.setOnClickListener {
            hideKeyboard(etPurpose)
            onCancel()
        }
        btnConfirm.setOnClickListener {
            hideKeyboard(etPurpose)
            onConfirm(etPurpose.text.toString().trim())
        }
        etPurpose.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                hideKeyboard(etPurpose)
                onConfirm(etPurpose.text.toString().trim())
                true
            } else {
                false
            }
        }

        // Do NOT set FLAG_NOT_FOCUSABLE so the soft keyboard can appear.
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            softInputMode = WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE or
                WindowManager.LayoutParams.SOFT_INPUT_STATE_VISIBLE
        }

        promptView = view
        try {
            windowManager.addView(view, params)
            etPurpose.requestFocus()
        } catch (_: Exception) {
            promptView = null
        }
    }

    fun hidePrompt() {
        val view = promptView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        promptView = null
    }

    @SuppressLint("ClickableViewAccessibility")
    fun showCapsule(
        purpose: String,
        elapsedMs: Long,
        onDone: () -> Unit,
        onChangePurpose: () -> Unit
    ) {
        hideCapsule()

        val view = LayoutInflater.from(context).inflate(R.layout.overlay_capsule, null)
        val tv = view.findViewById<TextView>(R.id.tvCapsule)
        val actions = view.findViewById<View>(R.id.layoutCapsuleActions)
        val btnDone = view.findViewById<Button>(R.id.btnCapsuleDone)
        val btnEdit = view.findViewById<Button>(R.id.btnCapsuleEdit)

        tv.text = formatCapsuleText(purpose, elapsedMs)

        btnDone.setOnClickListener {
            actions.visibility = View.GONE
            onDone()
        }
        btnEdit.setOnClickListener {
            actions.visibility = View.GONE
            onChangePurpose()
        }

        val density = context.resources.displayMetrics.density
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.CENTER_HORIZONTAL
            x = 0
            y = (42 * density).toInt()
        }

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f
        var isDragging = false

        tv.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = params.x
                    initialY = params.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    isDragging = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = (event.rawX - initialTouchX).toInt()
                    val dy = (event.rawY - initialTouchY).toInt()
                    if (!isDragging && (abs(dx) > touchSlop || abs(dy) > touchSlop)) {
                        isDragging = true
                    }
                    if (isDragging) {
                        params.x = initialX + dx
                        params.y = (initialY + dy).coerceAtLeast(0)
                        try {
                            windowManager.updateViewLayout(view, params)
                        } catch (_: Exception) {
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!isDragging) {
                        actions.visibility = if (actions.visibility == View.VISIBLE) {
                            View.GONE
                        } else {
                            View.VISIBLE
                        }
                    }
                    true
                }
                else -> false
            }
        }

        capsuleView = view
        capsuleParams = params
        capsuleTv = tv
        capsuleActions = actions

        try {
            windowManager.addView(view, params)
        } catch (_: Exception) {
            capsuleView = null
        }
    }

    fun updateCapsule(
        purpose: String,
        elapsedMs: Long,
        colorStage: Int,
        shouldVibrate: Boolean
    ) {
        val tv = capsuleTv ?: return
        tv.text = formatCapsuleText(purpose, elapsedMs)

        val colorRes = stageColors[colorStage.coerceIn(0, stageColors.lastIndex)]
        val bg = tv.background?.mutate() as? GradientDrawable
        bg?.setColor(ContextCompat.getColor(context, colorRes))

        if (shouldVibrate) {
            gentleVibrate()
        }
    }

    fun hideCapsule() {
        val view = capsuleView ?: return
        try {
            windowManager.removeView(view)
        } catch (_: Exception) {
        }
        capsuleView = null
        capsuleParams = null
        capsuleTv = null
        capsuleActions = null
    }

    private fun formatCapsuleText(purpose: String, elapsedMs: Long): String {
        val shortPurpose = if (purpose.length > 6) purpose.take(6) + "…" else purpose
        return "$shortPurpose · ${TimeFormat.formatElapsed(elapsedMs)}"
    }

    private fun hideKeyboard(view: View) {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.hideSoftInputFromWindow(view.windowToken, 0)
    }

    private fun gentleVibrate() {
        try {
            val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
                vm?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            vibrator?.vibrate(VibrationEffect.createOneShot(80L, VibrationEffect.DEFAULT_AMPLITUDE))
        } catch (_: Exception) {
        }
    }
}
