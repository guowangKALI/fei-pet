package com.fei.desktoppet

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.Color
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.animation.AccelerateDecelerateInterpolator
import android.animation.AnimatorSet
import android.animation.ObjectAnimator
import android.view.animation.LinearInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.abs
import kotlin.random.Random

class FeiOverlayService : Service() {
    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var pet: ImageView
    private lateinit var params: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())
    private var transformed = false
    private var lastTap = 0L
    private var downX = 0f
    private var downY = 0f
    private var startX = 0
    private var startY = 0
    private var downAt = 0L
    private var longPressed = false
    private var lastX = 0f
    private var lastY = 0f
    private var longPressTask: Runnable? = null
    private var idleTask: Runnable? = null
    private var idleMotion: AnimatorSet? = null
    private lateinit var effects: FeiEffectsView

    override fun onCreate() {
        super.onCreate()
        createNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildOverlay()
        scheduleIdle()
    }

    private fun createNotification() {
        val channelId = "fei_pet_running"
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) nm.createNotificationChannel(NotificationChannel(channelId, "蜚桌宠运行状态", NotificationManager.IMPORTANCE_LOW))
        val notification = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, channelId) else Notification.Builder(this)
        notification.setSmallIcon(android.R.drawable.star_on)
            .setContentTitle("蜚桌宠正在运行")
            .setContentText("蜚正在屏幕上陪伴你 · 返回应用可关闭")
            .setOngoing(true)
        if (Build.VERSION.SDK_INT >= 29) startForeground(1001, notification.build(), android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(1001, notification.build())
    }

    private fun buildOverlay() {
        val density = resources.displayMetrics.density
        val width = (220 * density).toInt()
        val height = (270 * density).toInt()
        root = FrameLayout(this)
        root.setBackgroundColor(Color.TRANSPARENT)
        pet = ImageView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageFromAsset("fei_idle.webp")
            contentDescription = "蜚桌宠，可拖动、点击或上滑互动"
        }
        root.addView(pet, FrameLayout.LayoutParams(width, height - (38 * density).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        effects = FeiEffectsView(this)
        root.addView(effects, FrameLayout.LayoutParams(width, height - (38 * density).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL))

        val controls = FrameLayout(this)
        val bar = android.widget.LinearLayout(this).apply {
            orientation = android.widget.LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setBackgroundColor(0xCC17284B.toInt())
            background = android.graphics.drawable.GradientDrawable().apply {
                setColor(0xDD17284B.toInt()); cornerRadius = 28 * density
                setStroke((1 * density).toInt(), 0x99F1C66F.toInt())
            }
        }
        fun chip(label: String, action: () -> Unit) {
            val t = TextView(this).apply {
                text = label; textSize = 12f; setTextColor(Color.WHITE)
                gravity = Gravity.CENTER; setPadding((10*density).toInt(), (8*density).toInt(), (10*density).toInt(), (8*density).toInt())
                setOnClickListener { action() }
            }
            bar.addView(t)
        }
        chip("形态") { toggleForm() }
        chip("睡觉") { sleepPet() }
        chip("关闭") { stopSelf() }
        controls.addView(bar, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER))
        root.addView(controls, FrameLayout.LayoutParams(width, (38*density).toInt(), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL))

        val type = if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE
        params = WindowManager.LayoutParams(width, height, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT).apply {
            gravity = Gravity.TOP or Gravity.START
            x = (resources.displayMetrics.widthPixels - width) / 2
            y = (resources.displayMetrics.heightPixels * 0.18f).toInt()
        }
        wm.addView(root, params)
        startIdleMotion()
        pet.setOnTouchListener { _, event -> handleTouch(event); true }
    }

    private fun ImageView.setImageFromAsset(file: String) {
        assets.open(file).use { input -> setImageDrawable(android.graphics.drawable.Drawable.createFromStream(input, null)) }
    }

    private fun handleTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = e.rawX; downY = e.rawY; lastX = e.rawX; lastY = e.rawY
                startX = params.x; startY = params.y
                downAt = System.currentTimeMillis(); longPressed = false
                longPressTask?.let(handler::removeCallbacks)
                longPressTask = Runnable {
                    if (downAt != 0L && abs(lastX - downX) < 12 && abs(lastY - downY) < 12) {
                        longPressed = true
                        toggleForm()
                    }
                }
                handler.postDelayed(longPressTask!!, 650)
            }
            MotionEvent.ACTION_MOVE -> {
                lastX = e.rawX; lastY = e.rawY
                val dx = (e.rawX - downX).toInt(); val dy = (e.rawY - downY).toInt()
                if (abs(dx) > 5 || abs(dy) > 5) {
                    params.x = startX + dx; params.y = startY + dy
                    runCatching { wm.updateViewLayout(root, params) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                longPressTask?.let(handler::removeCallbacks)
                val dx = e.rawX - downX; val dy = e.rawY - downY
                val duration = System.currentTimeMillis() - downAt
                downAt = 0L
                if (longPressed) return
                if (dy < -55 && abs(dy) > abs(dx)) jump()
                else if (abs(dx) < 18 && abs(dy) < 18 && duration < 600) {
                    val now = System.currentTimeMillis()
                    if (now - lastTap < 330) { happy(); lastTap = 0L } else { lastTap = now; happy() }
                }
            }
        }
    }

    private fun stopIdleMotion() {
        idleMotion?.cancel()
        idleMotion = null
    }

    /** Continuous breathing and gentle weight shift while Fei is resting. */
    private fun startIdleMotion() {
        if (!::pet.isInitialized) return
        stopIdleMotion()
        val bob = ObjectAnimator.ofFloat(pet, View.TRANSLATION_Y, 0f, -5f, 0f).apply { duration = 2600; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator() }
        val sway = ObjectAnimator.ofFloat(pet, View.ROTATION, -1.0f, 1.0f, -1.0f).apply { duration = 4200; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator() }
        val breathe = ObjectAnimator.ofFloat(pet, View.SCALE_Y, 1f, 1.018f, 1f).apply { duration = 3100; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator() }
        idleMotion = AnimatorSet().apply { playTogether(bob, sway, breathe); start() }
    }

    private fun sleepPet() {
        stopIdleMotion()
        if (transformed) {
            toggleForm()
        }
        setPose("fei_sleep.webp")
        pet.animate().cancel()
        pet.animate().translationY(4f).rotation(1f).setDuration(700)
            .withEndAction { startIdleMotion() }.start()
        scheduleIdle(7000)
    }

    private fun happy() {
        stopIdleMotion()
        if (transformed) { setPose("fei_transform.webp"); pulse() }
        else setPose("fei_happy.webp")
        pet.animate().cancel()
        pet.animate().translationY(-24f).setDuration(220).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
            pet.animate().translationY(0f).setDuration(260).withEndAction { startIdleMotion() }.start()
        }.start()
        scheduleIdle(2400)
    }

    private fun jump() {
        stopIdleMotion()
        if (transformed) setPose("fei_transform.webp") else setPose("fei_happy.webp")
        pet.animate().cancel()
        pet.animate().translationY(-90f).setDuration(350).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
            pet.animate().translationY(0f).setDuration(400).withEndAction { startIdleMotion() }.start()
        }.start()
        scheduleIdle(1800)
    }

    private fun toggleForm() {
        stopIdleMotion()
        transformed = !transformed
        setPose(if (transformed) "fei_transform.webp" else "fei_idle.webp")
        pulse()
        pet.animate().withEndAction { startIdleMotion() }
        scheduleIdle(3000)
    }

    private fun setPose(asset: String) { runCatching { pet.setImageFromAsset(asset) } }

    private fun pulse() {
        pet.animate().cancel()
        pet.scaleX = .82f; pet.scaleY = .82f; pet.alpha = .65f
        pet.animate().scaleX(1.06f).scaleY(1.06f).alpha(1f).setDuration(430).withEndAction {
            pet.animate().scaleX(1f).scaleY(1f).setDuration(260).start()
        }.start()
        // A soft halo is applied as a drawable shadow only; it never draws lines over the character.
        pet.elevation = 12f
    }

    private fun scheduleIdle(delay: Long = 5000) {
        idleTask?.let(handler::removeCallbacks)
        val task = Runnable {
            if (!::pet.isInitialized) return@Runnable
            if (!transformed && Random.nextInt(4) == 0) setPose("fei_proud.webp") else setPose(if (transformed) "fei_transform.webp" else "fei_idle.webp")
            stopIdleMotion()
            pet.animate().cancel()
            pet.animate().translationY(-7f).rotation(0f).setDuration(650).withEndAction { startIdleMotion() }.start()
            scheduleIdle(6500)
        }
        idleTask = task
        handler.postDelayed(task, delay)
    }

    override fun onDestroy() {
        idleTask?.let(handler::removeCallbacks)
        stopIdleMotion()
        longPressTask?.let(handler::removeCallbacks)
        handler.removeCallbacksAndMessages(null)
        if (::root.isInitialized) runCatching { wm.removeView(root) }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
