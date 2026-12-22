package com.github.yohannestz.geoforge.map

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import kotlin.math.roundToInt

/** Programmatically drawn, theme-coloured marker icons (no bitmap assets needed). */
class MarkerIcons(private val context: Context) {
    private val density = context.resources.displayMetrics.density
    private val cache = HashMap<String, Drawable>()

    private fun dp(v: Float) = v * density

    private fun bitmap(wDp: Float, hDp: Float, draw: Canvas.() -> Unit): Drawable {
        val bmp = Bitmap.createBitmap(dp(wDp).roundToInt(), dp(hDp).roundToInt(), Bitmap.Config.ARGB_8888)
        Canvas(bmp).draw()
        return BitmapDrawable(context.resources, bmp)
    }

    private fun paint(color: Int, style: Paint.Style = Paint.Style.FILL) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color; this.style = style }

    /** Classic drop pin; anchor at bottom-centre. */
    fun pin(color: Int): Drawable = cache.getOrPut("pin-$color") {
        bitmap(36f, 48f) {
            val cx = dp(18f)
            val cy = dp(17f)
            val r = dp(14f)
            val shadow = paint(Color.argb(60, 0, 0, 0))
            drawOval(cx - dp(6f), dp(44f), cx + dp(6f), dp(48f), shadow)
            val body = Path().apply {
                addCircle(cx, cy, r, Path.Direction.CW)
                moveTo(cx - r * 0.62f, cy + r * 0.78f)
                lineTo(cx, dp(46f))
                lineTo(cx + r * 0.62f, cy + r * 0.78f)
                close()
            }
            drawPath(body, paint(color))
            drawPath(body, paint(Color.WHITE, Paint.Style.STROKE).apply { strokeWidth = dp(2f) })
            drawCircle(cx, cy, dp(5.5f), paint(Color.WHITE))
        }
    }

    /** Pickup-style start: filled circle with a hollow centre; anchor at centre. */
    fun start(color: Int, inner: Int): Drawable = cache.getOrPut("start-$color-$inner") {
        bitmap(26f, 26f) {
            val c = dp(13f)
            drawCircle(c, c, dp(12f), paint(Color.argb(45, 0, 0, 0)))
            drawCircle(c, c, dp(11f), paint(color))
            drawCircle(c, c, dp(4f), paint(inner))
        }
    }

    /** Destination: filled square with a hollow centre; anchor at centre. */
    fun destination(color: Int, inner: Int): Drawable = cache.getOrPut("dest-$color-$inner") {
        bitmap(26f, 26f) {
            val pad = dp(2f)
            drawRect(pad - dp(1f), pad - dp(1f), dp(25f), dp(25f), paint(Color.argb(45, 0, 0, 0)))
            drawRect(pad, pad, dp(24f), dp(24f), paint(color))
            val c = dp(13f)
            drawRect(c - dp(4f), c - dp(4f), c + dp(4f), c + dp(4f), paint(inner))
        }
    }

    /** Round badge with a short label (A, 1, 2, B…); anchor at centre. */
    fun badge(color: Int, label: String): Drawable = cache.getOrPut("badge-$color-$label") {
        bitmap(28f, 28f) {
            val c = dp(14f)
            drawCircle(c, c, dp(12.5f), paint(Color.argb(50, 0, 0, 0)))
            drawCircle(c, c, dp(11.5f), paint(color))
            drawCircle(c, c, dp(11.5f), paint(Color.WHITE, Paint.Style.STROKE).apply { strokeWidth = dp(2.5f) })
            val text = paint(Color.WHITE).apply {
                textSize = dp(if (label.length > 1) 10f else 12f)
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
                textAlign = Paint.Align.CENTER
            }
            drawText(label, c, c - (text.descent() + text.ascent()) / 2, text)
        }
    }

    /** Simulated position: halo + dot, with a heading arrow when [bearing] is non-null. */
    fun position(color: Int, bearing: Float?): Drawable {
        val q = bearing?.let { ((it / 5f).roundToInt() * 5) % 360 }
        return cache.getOrPut("pos-$color-$q") {
            bitmap(56f, 56f) {
                val c = dp(28f)
                drawCircle(c, c, dp(24f), paint(color).apply { alpha = 46 })
                if (q != null) {
                    save()
                    rotate(q.toFloat(), c, c)
                    val arrow = Path().apply {
                        moveTo(c, c - dp(22f))
                        lineTo(c - dp(8f), c - dp(9f))
                        lineTo(c + dp(8f), c - dp(9f))
                        close()
                    }
                    drawPath(arrow, paint(color))
                    restore()
                }
                drawCircle(c, c, dp(11f), paint(Color.WHITE))
                drawCircle(c, c, dp(8f), paint(color))
            }
        }
    }
}
