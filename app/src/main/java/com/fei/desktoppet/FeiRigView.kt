package com.fei.desktoppet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapDrawable
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.os.SystemClock
import android.util.AttributeSet
import android.widget.ImageView
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

/** 2D cut-out rig with a mesh-deformed tail and independent limb channels. */
class FeiRigView @JvmOverloads constructor(
    context: Context, attrs: AttributeSet? = null
) : ImageView(context, attrs) {
    private val partPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val fullRect = Rect(0, 0, 1200, 1200)
    private val targetRect = RectF()
    private val layers = linkedMapOf<String, Bitmap>()
    private var rigEnabled = false
    private var motionMode = MotionMode.IDLE
    private var startedAt = SystemClock.uptimeMillis()
    private var nextBlinkAt = startedAt + 2100L
    private var blinkStartedAt = 0L
    private var blinkDuration = 145L
    private var blinkAmount = 0f
    private var lookTargetX = 0f
    private var lookTargetY = 0f
    private var lookX = 0f
    private var lookY = 0f
    private var nextEarFlickAt = startedAt + 4200L
    private var earFlickStartedAt = 0L
    private val meshW = 18
    private val meshH = 18
    private val tailVertices = FloatArray((meshW + 1) * (meshH + 1) * 2)

    private enum class MotionMode { IDLE, WALK, RUN, HAPPY, JUMP, SLEEP, TRANSFORM, REACT }
    private enum class Emotion { NEUTRAL, HAPPY, CURIOUS, SURPRISED, SLEEPY }
    private var emotion = Emotion.NEUTRAL
    private var emotionStartedAt = SystemClock.uptimeMillis()
    private var talkingUntil = 0L
    private var talkingStartedAt = 0L

    init {
        scaleType = ScaleType.FIT_CENTER
        loadRigLayers()
    }

    private fun loadRigLayers() {
        listOf("tail", "ear_left", "ear_right", "arm_left", "arm_right", "leg_left", "leg_right").forEach { name ->
            runCatching {
                context.assets.open("rig_$name.webp").use { input ->
                    BitmapFactory.decodeStream(input)?.let { layers[name] = it }
                }
            }
        }
    }

    fun setRigEnabled(enabled: Boolean) {
        rigEnabled = enabled && layers.isNotEmpty()
        if (rigEnabled) {
            startedAt = SystemClock.uptimeMillis()
            nextBlinkAt = startedAt + Random.nextLong(1200L, 3200L)
            invalidate()
        }
    }

    /** Set a subtle gaze direction in normalized coordinates (-1..1). */
    fun setLookTarget(x: Float, y: Float = 0f) {
        lookTargetX = x.coerceIn(-1f, 1f)
        lookTargetY = y.coerceIn(-1f, 1f)
        invalidate()
    }

    fun setMotionMode(mode: String) {
        motionMode = when (mode.lowercase()) {
            "walk", "walking" -> MotionMode.WALK
            "run", "running" -> MotionMode.RUN
            "happy", "joy" -> MotionMode.HAPPY
            "jump" -> MotionMode.JUMP
            "sleep" -> MotionMode.SLEEP
            "transform" -> MotionMode.TRANSFORM
            "react", "reaction" -> MotionMode.REACT
            else -> MotionMode.IDLE
        }
        setEmotion(when (motionMode) {
            MotionMode.HAPPY -> "happy"
            MotionMode.JUMP -> "surprised"
            MotionMode.SLEEP -> "sleepy"
            MotionMode.WALK, MotionMode.RUN -> "curious"
            MotionMode.TRANSFORM, MotionMode.REACT -> "surprised"
            MotionMode.IDLE -> "neutral"
        })
        invalidate()
    }

    /** Trigger a short mouth-speaking animation without changing the selected body motion. */
    fun triggerTalk(durationMs: Long = 1200L) {
        val now = SystemClock.uptimeMillis()
        talkingStartedAt = now
        talkingUntil = now + durationMs.coerceIn(180L, 5000L)
        invalidate()
    }

    fun stopTalking() {
        talkingUntil = 0L
        invalidate()
    }

    /** Select a face expression independently from the body motion. */
    fun setEmotion(value: String) {
        emotion = when (value.lowercase()) {
            "happy", "joy" -> Emotion.HAPPY
            "curious", "look" -> Emotion.CURIOUS
            "surprised", "shock" -> Emotion.SURPRISED
            "sleepy", "sleep" -> Emotion.SLEEPY
            else -> Emotion.NEUTRAL
        }
        emotionStartedAt = SystemClock.uptimeMillis()
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (!rigEnabled) return
        val base = (drawable as? BitmapDrawable)?.bitmap ?: return
        val now = SystemClock.uptimeMillis()
        val t = (now - startedAt) / 1000f
        updateBlink(now)
        updateEarFlick(now)
        lookX += (lookTargetX - lookX) * .14f
        lookY += (lookTargetY - lookY) * .14f
        val scale = minOf(width.toFloat() / base.width.toFloat(),height.toFloat() / base.height.toFloat())
        val left = (width.toFloat() - base.width.toFloat() * scale) * .5f
        val top = (height.toFloat() - base.height.toFloat() * scale) * .5f
        targetRect.set(left, top, left + 1200f * scale, top + 1200f * scale)

        val gaitSpeed = when (motionMode) {
            MotionMode.WALK -> 8.2f
            MotionMode.RUN -> 13.5f
            MotionMode.HAPPY -> 5.7f
            MotionMode.JUMP -> 3.0f
            MotionMode.SLEEP -> 1.0f
            MotionMode.TRANSFORM -> 4.0f
            MotionMode.REACT -> 6.5f
            MotionMode.IDLE -> 2.4f
        }
        val gait = sin(t * gaitSpeed)
        val secondary = sin(t * gaitSpeed * .5f + .7f)
        val amplitude = when (motionMode) {
            MotionMode.WALK -> 1f
            MotionMode.RUN -> 1.65f
            MotionMode.HAPPY -> 1.35f
            MotionMode.JUMP -> .35f
            MotionMode.SLEEP -> .12f
            MotionMode.TRANSFORM -> .7f
            MotionMode.REACT -> 1.15f
            MotionMode.IDLE -> .22f
        }

        // Tail is drawn as a deforming mesh: the base stays anchored while the tip follows.
        val tailStrength = when (motionMode) {
            MotionMode.SLEEP -> .22f
            MotionMode.WALK -> 1.0f
            MotionMode.RUN -> 1.65f
            MotionMode.HAPPY -> 1.45f
            MotionMode.JUMP -> .55f
            MotionMode.REACT -> 1.25f
            MotionMode.TRANSFORM -> .75f
            MotionMode.IDLE -> .55f
        }
        drawTailMesh(canvas, left, top, scale, t, tailStrength)

        fun drawPart(name: String, pivotX: Float, pivotY: Float, angle: Float, dx: Float = 0f, dy: Float = 0f) {
            val bitmap = layers[name] ?: return
            val px = left + pivotX * scale
            val py = top + pivotY * scale
            canvas.save()
            canvas.rotate(angle, px, py)
            canvas.translate(dx * scale, dy * scale)
            canvas.drawBitmap(bitmap, fullRect, targetRect, partPaint)
            canvas.restore()
        }

        // Ear movement is intentionally asynchronous, with tiny recoil flicks.
        val flick = earFlickAmount(now)
        val emotionEarBoost = when (emotion) {
            Emotion.HAPPY -> 1.35f
            Emotion.CURIOUS -> 1.55f
            Emotion.SURPRISED -> 1.8f
            Emotion.SLEEPY -> .35f
            Emotion.NEUTRAL -> 1f
        }
        val earL = sin(t * 1.7f + .25f) * 1.45f * amplitude * emotionEarBoost + sin(t * 4.1f) * .28f + flick * 2.2f
        val earR = sin(t * 1.53f + 1.0f) * 1.65f * amplitude * emotionEarBoost + sin(t * 3.6f + .8f) * .25f - flick * 1.7f
        drawPart("ear_left", 355f, 475f, earL)
        drawPart("ear_right", 850f, 475f, earR)

        // Shoulder and hip joints use opposite phases for a readable gait.
        val armSwing = gait * when (motionMode) {
            MotionMode.WALK -> 5.2f
            MotionMode.RUN -> 9.0f
            else -> 1.8f * amplitude
        }
        drawPart("arm_left", 455f, 820f, armSwing + secondary * .8f)
        drawPart("arm_right", 755f, 820f, -armSwing + secondary * .8f)
        drawPart("leg_left", 520f, 970f, -gait * when (motionMode) { MotionMode.WALK -> 7f; MotionMode.RUN -> 12f; else -> 1.5f * amplitude }, dy = abs(gait) * when (motionMode) { MotionMode.WALK -> -2.2f; MotionMode.RUN -> -4.2f; else -> 0f })
        drawPart("leg_right", 675f, 970f, gait * when (motionMode) { MotionMode.WALK -> 7f; MotionMode.RUN -> 12f; else -> 1.5f * amplitude }, dy = abs(-gait) * when (motionMode) { MotionMode.WALK -> -2.2f; MotionMode.RUN -> -4.2f; else -> 0f })

        if (motionMode != MotionMode.SLEEP) {
            drawIndependentPupils(canvas, left, top, scale)
            drawGazeGlints(canvas, left, top, scale)
        }
        drawExpressionMouth(canvas, left, top, scale, now)
        if (blinkAmount > 0f && motionMode != MotionMode.SLEEP) drawBlink(canvas, left, top, scale, blinkAmount)
        if (motionMode == MotionMode.SLEEP || emotion == Emotion.SLEEPY) drawSleepLids(canvas, left, top, scale)
        postInvalidateOnAnimation()
    }

    private fun drawTailMesh(canvas: Canvas, left: Float, top: Float, scale: Float, t: Float, strength: Float) {
        val bitmap = layers["tail"] ?: return
        var k = 0
        for (row in 0..meshH) {
            val y = 1200f * row / meshH
            for (col in 0..meshW) {
                val x = 1200f * col / meshW
                val progress = ((x - 690f) / 430f).coerceIn(0f, 1f)
                val verticalWeight = exp(-((y - 885f) / 145f) * ((y - 885f) / 145f))
                val curve = sin(t * 2.35f - progress * 2.4f) * 13f * progress * verticalWeight * strength
                val lift = sin(t * 1.2f + progress * 2.0f) * 3.5f * progress * verticalWeight * strength
                tailVertices[k++] = left + (x + curve * .18f) * scale
                tailVertices[k++] = top + (y + curve + lift) * scale
            }
        }
        canvas.drawBitmapMesh(bitmap, meshW, meshH, tailVertices, 0, null, 0, partPaint)
    }


    private fun updateEarFlick(now: Long) {
        if (earFlickStartedAt == 0L && now >= nextEarFlickAt) earFlickStartedAt = now
        if (earFlickStartedAt != 0L && now - earFlickStartedAt > 420L) {
            earFlickStartedAt = 0L
            nextEarFlickAt = now + Random.nextLong(3800L, 8200L)
        }
    }

    private fun earFlickAmount(now: Long): Float {
        if (earFlickStartedAt == 0L) return 0f
        val p = ((now - earFlickStartedAt) / 420f).coerceIn(0f, 1f)
        return (sin(p * Math.PI).toFloat() * (1f - p) * 1.7f)
    }

    /** Repaints only the dark pupil cores, allowing true iris-relative gaze movement. */
    private fun drawIndependentPupils(canvas: Canvas, left: Float, top: Float, scale: Float) {
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        val iris = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFD94F.toInt(); style = Paint.Style.FILL }
        val pupil = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF302A19.toInt(); style = Paint.Style.FILL }
        val dx = lookX * 5.0f
        val dy = lookY * 3.0f
        // Small iris-colored patches cover the original pupil cores; the new pupils stay inside each iris.
        canvas.drawOval(508f, 523f, 528f, 550f, iris)
        canvas.drawOval(680f, 523f, 700f, 550f, iris)
        val pupilOffsetX = dx * .55f
        val pupilOffsetY = dy * .55f
        canvas.drawOval(512f + pupilOffsetX, 525f + pupilOffsetY, 524f + pupilOffsetX, 548f + pupilOffsetY, pupil)
        canvas.drawOval(684f + pupilOffsetX, 525f + pupilOffsetY, 696f + pupilOffsetX, 548f + pupilOffsetY, pupil)
        canvas.restoreToCount(save)
    }

    /** Small catchlights reinforce the direction of the independently moving pupils. */
    private fun drawGazeGlints(canvas: Canvas, left: Float, top: Float, scale: Float) {
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFFFFDF0.toInt(); style = Paint.Style.FILL }
        val dx = lookX * 3.0f
        val dy = lookY * 1.8f
        canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        canvas.drawCircle(517f + dx, 530f + dy, 2.6f, p)
        canvas.drawCircle(689f + dx, 530f + dy, 2.6f, p)
        canvas.restore()
    }

    /** Covers the static mouth line and draws a small expression matched to the current emotion. */
    private fun drawExpressionMouth(canvas: Canvas, left: Float, top: Float, scale: Float, now: Long) {
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        val muzzle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFDDF2F8.toInt(); style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF26394F.toInt(); style = Paint.Style.STROKE; strokeWidth = 4.5f
            strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
        }
        val fill = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF26394F.toInt(); style = Paint.Style.FILL }
        val elapsed = (now - emotionStartedAt) / 1000f
        canvas.drawOval(579f, 651f, 653f, 691f, muzzle)
        if (now < talkingUntil && emotion != Emotion.SLEEPY) {
            val talkTime = (now - talkingStartedAt) / 1000f
            val pulse = (0.5f + 0.5f * sin(talkTime * 13.5f)).coerceIn(0f, 1f)
            val mouthHeight = 5f + pulse * 19f
            canvas.drawOval(596f, 661f, 637f, 661f + mouthHeight, fill)
            if (pulse > .42f) {
                val tongue = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFE98A91.toInt(); style = Paint.Style.FILL }
                canvas.drawOval(605f, 674f, 628f, 661f + mouthHeight - 1f, tongue)
            }
            canvas.restoreToCount(save)
            return
        }
        when (emotion) {
            Emotion.HAPPY -> {
                val path = Path().apply { moveTo(579f, 660f); quadTo(615f, 690f + sin(elapsed * 5f) * 1.5f, 653f, 660f) }
                canvas.drawPath(path, line)
            }
            Emotion.CURIOUS -> {
                canvas.drawCircle(617f, 670f, 5.5f, line)
            }
            Emotion.SURPRISED -> {
                canvas.drawOval(601f, 657f, 630f, 684f, fill)
                val inner = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFFB85E65.toInt(); style = Paint.Style.FILL }
                canvas.drawOval(607f, 668f, 624f, 681f, inner)
            }
            Emotion.SLEEPY -> {
                val path = Path().apply { moveTo(590f, 670f); quadTo(616f, 679f, 642f, 670f) }
                canvas.drawPath(path, line)
            }
            Emotion.NEUTRAL -> {
                val path = Path().apply { moveTo(590f, 672f); quadTo(616f, 663f, 642f, 672f) }
                canvas.drawPath(path, line)
            }
        }
        canvas.restoreToCount(save)
    }

    private fun updateBlink(now: Long) {
        if (blinkStartedAt == 0L && now >= nextBlinkAt) {
            blinkStartedAt = now
            blinkDuration = if (Random.nextInt(6) == 0) 230L else 140L
        }
        if (blinkStartedAt != 0L) {
            val p = ((now - blinkStartedAt).toFloat() / blinkDuration).coerceIn(0f, 1f)
            blinkAmount = if (p < .5f) p * 2f else (1f - p) * 2f
            if (p >= 1f) {
                blinkStartedAt = 0L
                blinkAmount = 0f
                nextBlinkAt = now + Random.nextLong(1800L, 5200L)
            }
        } else blinkAmount = 0f
    }

    private fun drawBlink(canvas: Canvas, left: Float, top: Float, scale: Float, amount: Float) {
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        val patch = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0xFF83CBE8.toInt(); style = Paint.Style.FILL }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF172D43.toInt(); style = Paint.Style.STROKE; strokeWidth = 5f; strokeCap = Paint.Cap.ROUND
        }
        val h = 5f + amount * 29f
        canvas.drawOval(465f, 514f, 568f, 514f + h, patch)
        canvas.drawOval(638f, 514f, 741f, 514f + h, patch)
        val leftLid = Path().apply { moveTo(474f, 540f); quadTo(516f, 555f, 560f, 540f) }
        val rightLid = Path().apply { moveTo(647f, 540f); quadTo(689f, 555f, 732f, 540f) }
        canvas.drawPath(leftLid, line)
        canvas.drawPath(rightLid, line)
        canvas.restoreToCount(save)
    }

    private fun drawSleepLids(canvas: Canvas, left: Float, top: Float, scale: Float) {
        val save = canvas.save()
        canvas.translate(left, top)
        canvas.scale(scale, scale)
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF172D43.toInt(); style = Paint.Style.STROKE; strokeWidth = 6f; strokeCap = Paint.Cap.ROUND
        }
        canvas.drawLine(478f, 540f, 555f, 540f, line)
        canvas.drawLine(650f, 540f, 727f, 540f, line)
        canvas.restoreToCount(save)
    }
}
