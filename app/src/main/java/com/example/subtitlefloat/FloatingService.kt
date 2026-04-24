package com.example.subtitlefloat

import android.app.*
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.util.Log
import android.view.*
import android.widget.ImageView
import android.widget.Toast
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.*
import kotlin.math.abs

class FloatingService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var floatView: View
    private lateinit var floatButton: ImageView
    private var lastClipboardText: String? = null
    private var hasValidLink = false
    private val scope = CoroutineScope(Dispatchers.Main + SupervisorJob())

    private val clipboardListener = ClipboardManager.OnPrimaryClipChangedListener {
        checkClipboard()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        startForegroundNotification()
        createFloatingView()
        registerClipboardListener()
    }

    private fun startForegroundNotification() {
        val channelId = "subtitle_float_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId, "字幕悬浮球",
                NotificationManager.IMPORTANCE_LOW
            )
            (getSystemService(NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("字幕悬浮球运行中")
            .setContentText("复制视频链接后点击悬浮球")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
        startForeground(1, notification)
    }

    private fun createFloatingView() {
        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        floatView = LayoutInflater.from(this).inflate(R.layout.float_button, null)
        floatButton = floatView.findViewById(R.id.floatImg)

        val layoutType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            layoutType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        )
        params.gravity = Gravity.TOP or Gravity.START
        params.x = 0
        params.y = 300

        floatView.setOnTouchListener(object : View.OnTouchListener {
            var initX = 0
            var initY = 0
            var touchX = 0f
            var touchY = 0f
            var isDragging = false

            override fun onTouch(v: View, e: MotionEvent): Boolean {
                when (e.action) {
                    MotionEvent.ACTION_DOWN -> {
                        initX = params.x; initY = params.y
                        touchX = e.rawX; touchY = e.rawY
                        isDragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = (e.rawX - touchX).toInt()
                        val dy = (e.rawY - touchY).toInt()
                        if (abs(dx) > 10 || abs(dy) > 10) isDragging = true
                        params.x = initX + dx
                        params.y = initY + dy
                        windowManager.updateViewLayout(floatView, params)
                    }
                    MotionEvent.ACTION_UP -> {
                        if (!isDragging) onFloatClick()
                    }
                }
                return true
            }
        })

        windowManager.addView(floatView, params)
    }

    private fun registerClipboardListener() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.addPrimaryClipChangedListener(clipboardListener)
    }

    private fun checkClipboard() {
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        val text = cm.primaryClip?.getItemAt(0)?.text?.toString() ?: return
        if (text == lastClipboardText) return
        lastClipboardText = text

        if (isVideoLink(text)) {
            hasValidLink = true
            floatButton.setImageResource(R.drawable.ic_ball_ready)
            Toast.makeText(this, "检测到视频链接，点悬浮球开始识别", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isVideoLink(text: String): Boolean {
        return text.contains("douyin.com") || text.contains("v.douyin.com") ||
                text.contains("iesdouyin.com") || text.contains("kuaishou.com") ||
                text.contains("v.kuaishou.com") || text.contains("xhslink.com") ||
                text.contains("xiaohongshu.com") || text.contains("bilibili.com") ||
                text.contains("b23.tv") || text.contains("weixin.qq.com")
        // 微信视频号分享通常走这个域，实际还得看具体字段
    }

    private fun onFloatClick() {
        if (!hasValidLink || lastClipboardText == null) {
            Toast.makeText(this, "先在抖音/微信里点「复制链接」", Toast.LENGTH_SHORT).show()
            return
        }
        val url = lastClipboardText!!
        floatButton.setImageResource(R.drawable.ic_ball_working)
        Toast.makeText(this, "开始处理...", Toast.LENGTH_SHORT).show()

        scope.launch {
            try {
                val apiKey = getSharedPreferences("config", MODE_PRIVATE)
                    .getString("api_key", "") ?: ""
                if (apiKey.isBlank()) {
                    Toast.makeText(this@FloatingService, "请先在主界面填写 API Key", Toast.LENGTH_LONG).show()
                    resetBall()
                    return@launch
                }

                // 1. 解析视频直链
                val videoUrl = withContext(Dispatchers.IO) {
                    VideoParser.parse(url)
                }
                if (videoUrl == null) {
                    Toast.makeText(this@FloatingService, "解析视频失败", Toast.LENGTH_SHORT).show()
                    resetBall()
                    return@launch
                }

                // 2. 送通义听悟识别
                Toast.makeText(this@FloatingService, "正在识别字幕...", Toast.LENGTH_SHORT).show()
                val subtitle = withContext(Dispatchers.IO) {
                    TingwuApi(apiKey).recognize(videoUrl)
                }

                if (subtitle != null) {
                    showSubtitle(subtitle)
                } else {
                    Toast.makeText(this@FloatingService, "识别失败", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Exception) {
                Log.e("FloatingService", "处理失败", e)
                Toast.makeText(this@FloatingService, "出错: ${e.message}", Toast.LENGTH_LONG).show()
            } finally {
                resetBall()
            }
        }
    }

    private fun resetBall() {
        hasValidLink = false
        floatButton.setImageResource(R.drawable.ic_ball_idle)
    }

    private fun showSubtitle(text: String) {
        val intent = Intent(this, SubtitleDisplayActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        intent.putExtra("subtitle", text)
        startActivity(intent)
    }

    override fun onDestroy() {
        super.onDestroy()
        if (::floatView.isInitialized) windowManager.removeView(floatView)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.removePrimaryClipChangedListener(clipboardListener)
        scope.cancel()
    }
}
