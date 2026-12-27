package com.zeyad.glasspin.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.drawable.Drawable
import com.zeyad.glasspin.prefs.GlassPinConfig
import kotlin.math.max
import kotlin.math.min

/**
 * True circular iOS 26/27 Liquid Glass Drawable for Lock Screen PIN buttons.
 * Always draws a mathematically perfect centered circle (never a stretched rectangle),
 * with dual-arc specular SweepGradient refraction rim, chromatic glass edge,
 * curved lens sheen, and authentic iPhone press bloom + finger-tracked touch glow.
 */
class LiquidGlassPinDrawable(
    private var config: GlassPinConfig,
    private val density: Float
) : Drawable() {

    private var cx = 0f
    private var cy = 0f
    private var radius = 0f

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val topLensPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val innerShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val pressBloomPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private var touchX: Float = -1f
    private var touchY: Float = -1f
    private var glowProgress: Float = 0f

    fun getCircleDiameterPx(): Float = radius * 2f

    fun updateConfig(newConfig: GlassPinConfig) {
        config = newConfig
        rebuildShaders(bounds)
        invalidateSelf()
    }

    fun setTouchGlow(x: Float, y: Float, progress: Float) {
        touchX = x
        touchY = y
        glowProgress = progress.coerceIn(0f, 1f)
        invalidateSelf()
    }

    override fun onBoundsChange(bounds: Rect) {
        super.onBoundsChange(bounds)
        rebuildShaders(bounds)
    }

    private fun rebuildShaders(b: Rect) {
        val w = b.width().toFloat()
        val h = b.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val strokeW = max(1.35f * density, 2.2f)
        cx = b.exactCenterX()
        cy = b.exactCenterY()
        // Always a perfect circle inscribed inside the view bounds
        radius = (min(w, h) * 0.5f) - strokeW
        if (radius <= 2f) return

        val baseAlpha = (config.glassAlpha.coerceIn(0.08f, 0.50f) * 255).toInt()
        val topAlpha = min(255, (baseAlpha * 1.45f).toInt())
        val botAlpha = min(255, (baseAlpha * 1.15f).toInt())

        // 1. Translucent Liquid Glass body with subtle optical depth gradient
        bodyPaint.shader = LinearGradient(
            cx - radius * 0.6f, cy - radius,
            cx + radius * 0.6f, cy + radius,
            intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(baseAlpha, 236, 244, 255),
                Color.argb(botAlpha, 215, 230, 252)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // 2. Curved upper glass dome sheen
        val sheenAlpha = (config.rimHighlight.coerceIn(0.2f, 1f) * 76).toInt()
        topLensPaint.shader = RadialGradient(
            cx - radius * 0.25f, cy - radius * 0.55f,
            radius * 1.15f,
            intArrayOf(
                Color.argb(sheenAlpha, 255, 255, 255),
                Color.argb((sheenAlpha * 0.25f).toInt(), 220, 238, 255),
                Color.TRANSPARENT
            ),
            floatArrayOf(0f, 0.45f, 1f),
            Shader.TileMode.CLAMP
        )

        // 3. Signature iOS 26/27 Liquid Glass dual-arc specular SweepGradient rim
        // Bright top-left white refraction + subtle prismatic cyan/ice caustic at bottom-right
        val rimPeak = (config.rimHighlight.coerceIn(0.2f, 1f) * 245).toInt()
        val rimMid = (config.rimHighlight.coerceIn(0.2f, 1f) * 45).toInt()
        val rimCaustic = (config.rimHighlight.coerceIn(0.2f, 1f) * 185).toInt()
        val sweep = SweepGradient(
            cx, cy,
            intArrayOf(
                Color.argb(rimMid, 210, 230, 255),      // 0 deg (right)
                Color.argb(rimCaustic, 210, 236, 255),  // 45 deg (bottom-right caustic)
                Color.argb(rimMid, 200, 224, 255),      // 135 deg (bottom-left)
                Color.argb(rimPeak, 255, 255, 255),     // 225 deg (top-left bright specular)
                Color.argb(rimMid, 210, 230, 255)       // 360 deg
            ),
            floatArrayOf(0f, 0.14f, 0.38f, 0.64f, 1f)
        )
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = sweep

        // 4. Subtle dark outer/inner hairline for legibility on bright wallpapers
        innerShadowPaint.strokeWidth = max(0.8f * density, 1f)
        innerShadowPaint.color = Color.argb(32, 0, 14, 38)
    }

    override fun draw(canvas: Canvas) {
        if (radius <= 2f) return

        // 1. Frosted liquid glass circular lens
        canvas.drawCircle(cx, cy, radius, bodyPaint)

        // 2. Curved dome specular sheen
        canvas.drawCircle(cx, cy, radius, topLensPaint)

        // 3. Authentic iOS press bloom + finger-tracked optical touch glow
        if (glowProgress > 0.01f) {
            // Whole-button iPhone frosted white flash on press
            val bloomAlpha = (glowProgress * 135).toInt().coerceIn(0, 185)
            pressBloomPaint.color = Color.argb(bloomAlpha, 255, 255, 255)
            canvas.drawCircle(cx, cy, radius, pressBloomPaint)

            if (config.touchGlow) {
                val gx = if (touchX >= 0f) touchX else cx
                val gy = if (touchY >= 0f) touchY else cy
                val coreAlpha = (glowProgress * 175).toInt().coerceIn(0, 220)
                val edgeAlpha = (glowProgress * 75).toInt().coerceIn(0, 120)
                glowPaint.shader = RadialGradient(
                    gx, gy, radius * 1.35f,
                    intArrayOf(
                        Color.argb(coreAlpha, 255, 255, 255),
                        Color.argb(edgeAlpha, 200, 232, 255),
                        Color.TRANSPARENT
                    ),
                    floatArrayOf(0f, 0.52f, 1f),
                    Shader.TileMode.CLAMP
                )
                canvas.drawCircle(cx, cy, radius, glowPaint)
            }
        }

        // 4. Inner depth hairline + Outer Liquid Glass dual-arc specular rim
        canvas.drawCircle(cx, cy, max(1f, radius - rimPaint.strokeWidth), innerShadowPaint)
        canvas.drawCircle(cx, cy, radius, rimPaint)
    }

    override fun setAlpha(alpha: Int) {
        bodyPaint.alpha = alpha
        invalidateSelf()
    }

    override fun setColorFilter(colorFilter: ColorFilter?) {
        bodyPaint.colorFilter = colorFilter
        invalidateSelf()
    }

    @Deprecated("Deprecated in Java")
    override fun getOpacity(): Int = PixelFormat.TRANSLUCENT
}
