package com.fei.desktoppet

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RadialGradient
import android.graphics.Shader
import android.view.View
import kotlin.math.sin

/** Lightweight decorative aura; drawn behind the pet's touch target. */
class FeiEffectsView(context: Context) : View(context) {
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val start = System.currentTimeMillis()
    init { isClickable = false; isFocusable = false; setLayerType(View.LAYER_TYPE_SOFTWARE, null) }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = (System.currentTimeMillis() - start) / 1000f
        val cx = width * .5f
        val cy = height * .43f
        val radius = width * (.31f + .012f * sin(t * 1.7f))
        paint.shader = RadialGradient(cx, cy, radius,
            intArrayOf(0x22F7D98B, 0x11A9D9FF, 0x00000000), null, Shader.TileMode.CLAMP)
        canvas.drawCircle(cx, cy, radius, paint)
        paint.shader = null
        paint.style = Paint.Style.FILL
        for (i in 0 until 9) {
            val phase = t * .75f + i * .71f
            val x = cx + sin(phase * 1.13f) * width * (.27f + (i % 3) * .025f)
            val y = cy + sin(phase * .83f + i) * height * .27f
            val alpha = (70 + 80 * (0.5f + 0.5f * sin(phase * 2f))).toInt().coerceIn(0, 150)
            paint.color = (alpha shl 24) or 0x00F5D78C
            canvas.drawCircle(x, y, if (i % 3 == 0) 3.2f else 1.8f, paint)
            if (i % 3 == 0) {
                canvas.drawLine(x - 5, y, x + 5, y, paint)
                canvas.drawLine(x, y - 5, x, y + 5, paint)
            }
        }
        postInvalidateDelayed(32)
    }
}
