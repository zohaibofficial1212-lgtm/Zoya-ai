package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlin.math.abs

class ZoyaFloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private var rootContainer: FrameLayout? = null
    private var expandedPanel: LinearLayout? = null
    private var orbView: TextView? = null
    private var params: WindowManager.LayoutParams? = null
    private var isExpanded = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (!Settings.canDrawOverlays(this)) {
            stopSelf()
            return
        }
        startForegroundNotification()
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        createFloatingBubble()
        _isRunning.value = true
    }

    override fun onDestroy() {
        super.onDestroy()
        rootContainer?.let {
            try {
                windowManager.removeView(it)
            } catch (_: Exception) {
            }
        }
        rootContainer = null
        _isRunning.value = false
    }

    private fun startForegroundNotification() {
        val channelId = "zoya_floating_channel"
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                getString(R.string.zoya_floating_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.zoya_floating_channel_desc)
            }
            nm.createNotificationChannel(channel)
        }

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pi = PendingIntent.getActivity(
            this,
            0,
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_zoya_notification)
            .setContentTitle("Zoya AI Floating Core")
            .setContentText("Tap bubble to open voice assistant or expand HUD")
            .setContentIntent(pi)
            .setOngoing(true)
            .build()

        startForeground(1042, notification)
    }

    private fun dp(value: Int): Int =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics).toInt()

    private fun createFloatingBubble() {
        val layoutFlag = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val windowLayoutParams = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutFlag,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = dp(18)
            y = dp(180)
        }
        params = windowLayoutParams

        val container = FrameLayout(this)

        val orb = TextView(this).apply {
            text = "Z"
            setTextColor(Color.parseColor("#00E5FF"))
            textSize = 20f
            gravity = Gravity.CENTER
            background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                setColor(Color.parseColor("#E6071124"))
                setStroke(dp(2), Color.parseColor("#00E5FF"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(58), dp(58))
        }
        orbView = orb

        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            visibility = View.GONE
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(18).toFloat()
                setColor(Color.parseColor("#F2071124"))
                setStroke(dp(1), Color.parseColor("#00E5FF"))
            }
            layoutParams = FrameLayout.LayoutParams(dp(220), FrameLayout.LayoutParams.WRAP_CONTENT)

            addView(TextView(context).apply {
                text = "ZOYA AI • READY"
                setTextColor(Color.parseColor("#00E5FF"))
                textSize = 13f
                setPadding(0, 0, 0, dp(8))
            })

            addView(buildActionChip("Voice Assistant") {
                openZoyaScreen("voice")
            })
            addView(buildActionChip("Camera Vision") {
                openZoyaScreen("vision")
            })
            addView(buildActionChip("Dashboard") {
                openZoyaScreen("dashboard")
            })
            addView(buildActionChip("Minimize Bubble") {
                toggleExpanded(false)
            })
            addView(buildActionChip("Close Floating Orb", "#FF5252") {
                stopSelf()
            })
        }
        expandedPanel = panel

        container.addView(orb)
        container.addView(panel)

        var initialX = 0
        var initialY = 0
        var initialTouchX = 0f
        var initialTouchY = 0f

        orb.setOnTouchListener { _, event ->
            val lp = params ?: return@setOnTouchListener false
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    initialX = lp.x
                    initialY = lp.y
                    initialTouchX = event.rawX
                    initialTouchY = event.rawY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = initialX + (event.rawX - initialTouchX).toInt()
                    lp.y = initialY + (event.rawY - initialTouchY).toInt()
                    windowManager.updateViewLayout(container, lp)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val moved = abs(event.rawX - initialTouchX) + abs(event.rawY - initialTouchY)
                    if (moved < dp(8)) {
                        toggleExpanded(!isExpanded)
                    }
                    true
                }
                else -> false
            }
        }

        rootContainer = container
        windowManager.addView(container, windowLayoutParams)
    }

    private fun buildActionChip(label: String, textColorHex: String = "#E6F4FF", onClick: () -> Unit): TextView {
        return TextView(this).apply {
            text = label
            setTextColor(Color.parseColor(textColorHex))
            textSize = 13f
            setPadding(dp(10), dp(8), dp(10), dp(8))
            background = GradientDrawable().apply {
                shape = GradientDrawable.RECTANGLE
                cornerRadius = dp(10).toFloat()
                setColor(Color.parseColor("#1A00E5FF"))
            }
            val lp = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply {
                bottomMargin = dp(6)
            }
            layoutParams = lp
            setOnClickListener { onClick() }
        }
    }

    private fun toggleExpanded(expand: Boolean) {
        isExpanded = expand
        orbView?.visibility = if (expand) View.GONE else View.VISIBLE
        expandedPanel?.visibility = if (expand) View.VISIBLE else View.GONE
    }

    private fun openZoyaScreen(target: String) {
        toggleExpanded(false)
        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_ZOYA_ROUTE, target)
        }
        startActivity(intent)
    }

    companion object {
        const val EXTRA_ZOYA_ROUTE = "extra_zoya_route"
        private val _isRunning = MutableStateFlow(false)
        val isRunning: StateFlow<Boolean> = _isRunning.asStateFlow()
    }
}
