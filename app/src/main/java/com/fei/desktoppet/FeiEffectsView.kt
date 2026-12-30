package com.fei.desktoppet

import android.content.Context
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.sin

/** Soft aura and drifting particles, rendered behind the pet artwork. */
class FeiEffectsView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val start = System.currentTimeMillis()
    private var burstUntil = 0L
    init { isClickable = false; isFocusable = false; setLayerType(View.LAYER_TYPE_SOFTWARE, null) }

    fun triggerBurst() { burstUntil = System.currentTimeMillis() + 850; invalidate() }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val now = System.currentTimeMillis()
        val t = (now - start) / 1000f
        val cx = width * .5f
        val cy = height * .46f
        val burst = if (now < burstUntil) ((burstUntil - now) / 850f) else 0f
        val radius = width * (.30f + .012f * sin(t * 1.5f) + .055f * burst)
        paint.shader = RadialGradient(cx, cy, radius,
            intArrayOf(0x20F7D98B, 0x14A9D9FF, 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
        for (i in 0 until 12) {
            val phase = t * (.55f + (i % 3) * .08f) + i * .71f
            val x = cx + sin(phase * 1.13f) * width * (.25f + (i % 4) * .025f)
            val y = cy + sin(phase * .83f + i) * height * .25f - (phase % 2f) * 8f
            val alpha = (38 + 48 * (0.5f + 0.5f * sin(phase * 2f)) + 55 * burst).toInt().coerceIn(0, 125)
            paint.color = (alpha shl 24) or if (i % 2 == 0) 0x00F5D78C else 0x009ADFFF
            val r = (if (i % 3 == 0) 3f else 1.8f) + 1.2f * burst
            canvas.drawCircle(x, y, r, paint)
        }
        postInvalidateDelayed(40)
    }
}
