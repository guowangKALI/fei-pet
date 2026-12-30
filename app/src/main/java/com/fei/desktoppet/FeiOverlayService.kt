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
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import kotlin.math.abs
import kotlin.random.Random

class FeiOverlayService : Service() {
    /** Central action state: only one body action owns the rig at a time. */
    private enum class PetAction { IDLE, WALK, RUN, HAPPY, JUMP, SLEEP, TRANSFORM, REACT }
    private var currentAction = PetAction.IDLE
    private var lastMoveAt = 0L
    private var lastMoveX = 0f
    private var lastMoveY = 0f

    private lateinit var wm: WindowManager
    private lateinit var root: FrameLayout
    private lateinit var pet: FeiRigView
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
    private var dragTilt = 0f
    private var lastInteractionAt = System.currentTimeMillis()
    private var moodTask: Runnable? = null
    private var sleeping = false
    private var transformedBeforeSleep = false
    private var dragging = false
    private var velocityX = 0f
    private var velocityY = 0f
    private var flingTask: Runnable? = null
    private var lastFrameAt = 0L
    private lateinit var effects: FeiEffectsView

    override fun onCreate() {
        super.onCreate()
        createNotification()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        buildOverlay()
        scheduleIdle()
        scheduleMoodCycle()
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
        pet = FeiRigView(this).apply {
            scaleType = ImageView.ScaleType.FIT_CENTER
            setImageFromAsset("fei_idle_rig_base.webp")
            contentDescription = "蜚桌宠，可拖动、点击或上滑互动"
        }
        // Effects are deliberately placed BELOW the character so particles never cover Fei.
        effects = FeiEffectsView(this)
        root.addView(effects, FrameLayout.LayoutParams(width, height - (38 * density).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        pet.setRigEnabled(true)
        root.addView(pet, FrameLayout.LayoutParams(width, height - (38 * density).toInt(), Gravity.TOP or Gravity.CENTER_HORIZONTAL))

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
                contentDescription = when (label) {
                    "形态" -> "切换蜚的普通形态与变身形态"
                    "睡觉" -> "让蜚进入睡眠，再次触摸可唤醒"
                    "关闭" -> "关闭蜚桌宠悬浮窗"
                    else -> label
                }
                isFocusable = true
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

    /** Route every interaction through one action controller to avoid competing animations. */
    private fun setAction(action: PetAction) {
        currentAction = action
        val mode = when (action) {
            PetAction.IDLE -> "idle"
            PetAction.WALK -> "walk"
            PetAction.RUN -> "run"
            PetAction.HAPPY -> "happy"
            PetAction.JUMP -> "jump"
            PetAction.SLEEP -> "sleep"
            PetAction.TRANSFORM -> "transform"
            PetAction.REACT -> "react"
        }
        pet.setMotionMode(mode)
        when (action) {
            PetAction.IDLE -> pet.setEmotion("neutral")
            PetAction.WALK, PetAction.RUN -> pet.setEmotion("curious")
            PetAction.HAPPY -> pet.setEmotion("happy")
            PetAction.JUMP, PetAction.TRANSFORM, PetAction.REACT -> pet.setEmotion("surprised")
            PetAction.SLEEP -> pet.setEmotion("sleepy")
        }
    }

    private fun handleTouch(e: MotionEvent) {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                stopFling()
                val wokeFromSleep = sleeping
                if (sleeping) {
                    sleeping = false
                    transformed = transformedBeforeSleep
                    setPose(if (transformed) "fei_transform.webp" else "fei_idle.webp")
                    setAction(PetAction.REACT)
                    pet.animate().rotation(0f).translationY(0f).setDuration(240).start()
                    lastInteractionAt = System.currentTimeMillis()
                    scheduleIdle(2200)
                }
                dragging = false
                velocityX = 0f; velocityY = 0f
                downX = e.rawX; downY = e.rawY; lastX = e.rawX; lastY = e.rawY
                startX = params.x; startY = params.y
                downAt = System.currentTimeMillis(); longPressed = false
                lastInteractionAt = downAt
                sleeping = false
                lastMoveAt = downAt
                lastMoveX = e.rawX; lastMoveY = e.rawY
                if (!wokeFromSleep) setAction(PetAction.REACT)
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
                if (abs(dx) > 7 || abs(dy) > 7) {
                    dragging = true
                    params.x = (startX + dx).coerceIn(0, maxX())
                    params.y = (startY + dy).coerceIn(0, maxY())
                    dragTilt = (dx / 18f).coerceIn(-9f, 9f)
                    pet.setLookTarget((dx / 90f).coerceIn(-1f, 1f), (dy / 120f).coerceIn(-1f, 1f))
                    pet.rotation = dragTilt
                    val now = System.currentTimeMillis()
                    val dt = (now - lastMoveAt).coerceAtLeast(1L)
                    val step = kotlin.math.hypot((e.rawX - lastMoveX).toDouble(), (e.rawY - lastMoveY).toDouble())
                    val speed = step * 1000.0 / dt
                    val instantX = ((e.rawX - lastMoveX) * 1000f / dt).coerceIn(-2600f, 2600f)
                    val instantY = ((e.rawY - lastMoveY) * 1000f / dt).coerceIn(-2600f, 2600f)
                    velocityX = velocityX * .35f + instantX * .65f
                    velocityY = velocityY * .35f + instantY * .65f
                    setAction(if (speed > 1050.0) PetAction.RUN else PetAction.WALK)
                    lastMoveAt = now; lastMoveX = e.rawX; lastMoveY = e.rawY
                    runCatching { wm.updateViewLayout(root, params) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                longPressTask?.let(handler::removeCallbacks)
                val dx = e.rawX - downX; val dy = e.rawY - downY
                val duration = System.currentTimeMillis() - downAt
                downAt = 0L
                lastMoveAt = 0L
                if (longPressed) return
                pet.setLookTarget(0f, 0f)
                pet.animate().rotation(0f).setDuration(260).setInterpolator(AccelerateDecelerateInterpolator()).start()
                if (dy < -55 && abs(dy) > abs(dx)) jump()
                else if (dragging) {
                    startFling()
                } else if (abs(dx) < 18 && abs(dy) < 18 && duration < 600) {
                    val now = System.currentTimeMillis()
                    if (now - lastTap < 330) { happy(); lastTap = 0L } else { lastTap = now; happy() }
                }
            }
        }
    }

    private fun maxX(): Int = (resources.displayMetrics.widthPixels - params.width).coerceAtLeast(0)
    private fun maxY(): Int = (resources.displayMetrics.heightPixels - params.height).coerceAtLeast(0)

    private fun stopFling() {
        flingTask?.let(handler::removeCallbacks)
        flingTask = null
    }

    /** Decelerating, edge-bounded glide after a drag; no physics loop runs while idle. */
    private fun startFling() {
        stopFling()
        var vx = velocityX.coerceIn(-2200f, 2200f)
        var vy = velocityY.coerceIn(-2200f, 2200f)
        if (kotlin.math.hypot(vx.toDouble(), vy.toDouble()) < 260.0) {
            setAction(PetAction.IDLE)
            scheduleIdle(1800)
            return
        }
        lastFrameAt = android.os.SystemClock.uptimeMillis()
        val task = object : Runnable {
            override fun run() {
                val now = android.os.SystemClock.uptimeMillis()
                val dt = ((now - lastFrameAt).coerceIn(8L, 32L)) / 1000f
                lastFrameAt = now
                params.x = (params.x + vx * dt).toInt().coerceIn(0, maxX())
                params.y = (params.y + vy * dt).toInt().coerceIn(0, maxY())
                if (params.x == 0 || params.x == maxX()) vx = 0f
                if (params.y == 0 || params.y == maxY()) vy = 0f
                runCatching { wm.updateViewLayout(root, params) }
                vx *= .90f; vy *= .90f
                if (kotlin.math.hypot(vx.toDouble(), vy.toDouble()) > 75.0) {
                    handler.postDelayed(this, 16L)
                } else {
                    flingTask = null
                    setAction(PetAction.IDLE)
                    scheduleIdle(1800)
                }
            }
        }
        flingTask = task
        handler.post(task)
    }

    /** Autonomous idle mood loop; user actions always take priority. */
    private fun scheduleMoodCycle() {
        moodTask?.let(handler::removeCallbacks)
        val task = Runnable {
            if (!::pet.isInitialized) return@Runnable
            val idleFor = System.currentTimeMillis() - lastInteractionAt
            if (!transformed && !sleeping && idleFor > 6500L) {
                when {
                    idleFor > 45000L -> {
                        pet.setEmotion("sleepy")
                        pet.setLookTarget(0f, 0.15f)
                    }
                    idleFor > 18000L -> {
                        pet.setEmotion(if (Random.nextBoolean()) "curious" else "neutral")
                        pet.setLookTarget(if (Random.nextBoolean()) .22f else -.22f, 0f)
                    }
                    else -> {
                        pet.setEmotion(listOf("neutral", "curious", "happy").random())
                        pet.setLookTarget(if (Random.nextBoolean()) .12f else -.12f, 0f)
                    }
                }
            }
            scheduleMoodCycleLater()
        }
        moodTask = task
        handler.postDelayed(task, Random.nextLong(6500L, 11000L))
    }

    private fun scheduleMoodCycleLater() {
        val task = Runnable { scheduleMoodCycle() }
        moodTask = task
        handler.postDelayed(task, Random.nextLong(6500L, 11000L))
    }

    private fun stopIdleMotion() {
        idleMotion?.cancel()
        idleMotion = null
    }

    /** Continuous idle loop: soft breathing, floating and a tiny side-to-side weight shift. */
    private fun startIdleMotion() {
        if (!::pet.isInitialized) return
        setAction(PetAction.IDLE)
        stopIdleMotion()
        val bob = ObjectAnimator.ofFloat(pet, View.TRANSLATION_Y, 0f, -4.5f, 0f, 2f, 0f).apply {
            duration = 3600; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator()
        }
        val sway = ObjectAnimator.ofFloat(pet, View.ROTATION, -0.8f, 0.8f, -0.8f).apply {
            duration = 4800; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator()
        }
        val breathe = ObjectAnimator.ofFloat(pet, View.SCALE_Y, 1f, 1.012f, 1f).apply {
            duration = 3000; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator()
        }
        val widthBreath = ObjectAnimator.ofFloat(pet, View.SCALE_X, 1f, 0.995f, 1f).apply {
            duration = 3000; repeatCount = ObjectAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator()
        }
        idleMotion = AnimatorSet().apply { playTogether(bob, sway, breathe, widthBreath); start() }
    }

    private fun animateFormChange() {
        pet.animate().cancel()
        pet.animate().alpha(0.25f).scaleX(0.88f).scaleY(0.88f).setDuration(130)
            .withEndAction {
                pet.alpha = 0f
                pet.animate().alpha(1f).scaleX(1.05f).scaleY(1.05f).setDuration(260)
                    .setInterpolator(OvershootInterpolator(1.15f)).withEndAction {
                        pet.animate().scaleX(1f).scaleY(1f).setDuration(180).start()
                    }.start()
            }.start()
        effects.triggerBurst()
    }

    private fun sleepPet() {
        sleeping = true
        lastInteractionAt = System.currentTimeMillis()
        idleTask?.let(handler::removeCallbacks)
        idleTask = null
        stopFling()
        setAction(PetAction.SLEEP)
        stopIdleMotion()
        pet.stopTalking()
        pet.setMotionMode("sleep")
        transformedBeforeSleep = transformed
        // Sleep uses its own pose but preserves the selected form for wake-up.
        setPose("fei_sleep.webp")
        pet.animate().cancel()
        pet.animate().translationY(4f).rotation(1f).setDuration(700).start()
        // Sleep is persistent: the next touch wakes Fei. No timer silently interrupts sleep.
    }

    private fun happy() {
        sleeping = false
        lastInteractionAt = System.currentTimeMillis()
        setAction(PetAction.HAPPY)
        pet.setLookTarget(0f, -0.15f)
        stopIdleMotion()
        pet.triggerTalk(1450L)
        pet.setMotionMode("happy")
        if (transformed) { setPose("fei_transform.webp"); pulse() }
        else setPose("fei_happy.webp")
        pet.animate().cancel()
        pet.animate().translationY(-24f).scaleX(1.035f).scaleY(1.035f).setDuration(220).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
            pet.animate().translationY(0f).scaleX(1f).scaleY(1f).setDuration(300).withEndAction { startIdleMotion() }.start()
        }.start()
        scheduleIdle(2400)
    }

    private fun jump() {
        sleeping = false
        lastInteractionAt = System.currentTimeMillis()
        setAction(PetAction.JUMP)
        pet.setLookTarget(0f, -0.5f)
        stopIdleMotion()
        pet.triggerTalk(650L)
        pet.setMotionMode("jump")
        if (transformed) setPose("fei_transform.webp") else setPose("fei_happy.webp")
        pet.animate().cancel()
        pet.animate().translationY(-90f).scaleY(1.07f).scaleX(0.96f).setDuration(340).setInterpolator(AccelerateDecelerateInterpolator()).withEndAction {
            pet.animate().translationY(0f).scaleY(0.94f).scaleX(1.04f).setDuration(300).withEndAction {
                pet.animate().scaleX(1f).scaleY(1f).setDuration(180).withEndAction { startIdleMotion() }.start()
            }.start()
        }.start()
        scheduleIdle(1800)
    }

    private fun toggleForm() {
        sleeping = false
        lastInteractionAt = System.currentTimeMillis()
        setAction(PetAction.TRANSFORM)
        stopIdleMotion()
        pet.stopTalking()
        transformed = !transformed
        pet.setRigEnabled(!transformed)
        setPose(if (transformed) "fei_transform.webp" else "fei_idle.webp")
        animateFormChange()
        scheduleIdle(3000)
    }

    private fun setPose(asset: String) {
        val useRig = asset == "fei_idle.webp"
        pet.setRigEnabled(useRig)
        val actualAsset = if (useRig) "fei_idle_rig_base.webp" else asset
        runCatching { pet.setImageFromAsset(actualAsset) }
    }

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
            if (!::pet.isInitialized || sleeping || dragging || flingTask != null) return@Runnable
            if (!transformed && Random.nextInt(4) == 0) setPose("fei_proud.webp") else setPose(if (transformed) "fei_transform.webp" else "fei_idle.webp")
            stopIdleMotion()
            setAction(PetAction.IDLE)
            pet.animate().cancel()
            pet.animate().translationY(-7f).rotation(0f).setDuration(650).withEndAction { startIdleMotion() }.start()
            scheduleIdle(6500)
        }
        idleTask = task
        handler.postDelayed(task, delay)
    }

    override fun onDestroy() {
        idleTask?.let(handler::removeCallbacks)
        moodTask?.let(handler::removeCallbacks)
        stopFling()
        stopIdleMotion()
        longPressTask?.let(handler::removeCallbacks)
        handler.removeCallbacksAndMessages(null)
        if (::root.isInitialized) runCatching { wm.removeView(root) }
        super.onDestroy()
    }
    override fun onBind(intent: Intent?): IBinder? = null
}
