package com.zeyad.glasspin.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.drawable.Drawable
import com.zeyad.glasspin.prefs.GlassPinConfig
import kotlin.math.max
import kotlin.math.min

/**
 * Optical iOS 26/27 Liquid Glass Drawable for Lock Screen PIN buttons.
 * Combines:
 *  - Translucent frosted glass body with vertical optical luminosity gradient
 *  - Curved top-left specular bevel & bottom-right chromatic caustic rim highlight
 *  - Real-time finger-tracked Touch Glow (core specular flare + rim caustic boost)
 */
class LiquidGlassPinDrawable(
    private var config: GlassPinConfig,
    private val density: Float
) : Drawable() {

    private val rectF = RectF()
    private val innerRectF = RectF()

    private val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val sheenPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val rimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val innerRimPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }

    private var touchX: Float = -1f
    private var touchY: Float = -1f
    private var glowProgress: Float = 0f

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

        val strokeW = max(1.25f * density, 2.0f)
        val inset = strokeW * 0.5f
        rectF.set(b.left + inset, b.top + inset, b.right - inset, b.bottom - inset)
        innerRectF.set(
            rectF.left + strokeW,
            rectF.top + strokeW,
            rectF.right - strokeW,
            rectF.bottom - strokeW
        )

        val baseAlpha = (config.glassAlpha.coerceIn(0.06f, 0.50f) * 255).toInt()
        val topAlpha = min(255, (baseAlpha * 1.45f).toInt())
        val midAlpha = baseAlpha
        val botAlpha = min(255, (baseAlpha * 1.25f).toInt())

        // Main optical glass body fill
        bodyPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(topAlpha, 255, 255, 255),
                Color.argb(midAlpha, 232, 240, 255),
                Color.argb(botAlpha, 215, 228, 250)
            ),
            floatArrayOf(0f, 0.52f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle curved top lens sheen
        val sheenAlpha = (config.rimHighlight.coerceIn(0.15f, 1f) * 62).toInt()
        sheenPaint.shader = LinearGradient(
            rectF.centerX(), rectF.top, rectF.centerX(), rectF.top + h * 0.52f,
            Color.argb(sheenAlpha, 255, 255, 255),
            Color.TRANSPARENT,
            Shader.TileMode.CLAMP
        )

        // Outer Liquid Glass refraction rim stroke (bright top-left + subtle cool bottom-right caustic)
        val rimPeak = (config.rimHighlight.coerceIn(0.15f, 1f) * 235).toInt()
        val rimMid = (config.rimHighlight.coerceIn(0.15f, 1f) * 42).toInt()
        val rimBot = (config.rimHighlight.coerceIn(0.15f, 1f) * 155).toInt()
        rimPaint.strokeWidth = strokeW
        rimPaint.shader = LinearGradient(
            rectF.left, rectF.top, rectF.right, rectF.bottom,
            intArrayOf(
                Color.argb(rimPeak, 255, 255, 255),
                Color.argb(rimMid, 220, 235, 255),
                Color.argb(rimBot, 210, 232, 255)
            ),
            floatArrayOf(0f, 0.48f, 1f),
            Shader.TileMode.CLAMP
        )

        // Subtle dark inner depth shadow to make the glass edge pop on light wallpapers too
        innerRimPaint.strokeWidth = max(0.75f * density, 1f)
        innerRimPaint.color = Color.argb(28, 0, 12, 32)
    }

    override fun draw(canvas: Canvas) {
        val w = bounds.width().toFloat()
        val h = bounds.height().toFloat()
        if (w <= 0f || h <= 0f) return

        val maxRadius = min(rectF.width(), rectF.height()) * 0.5f
        val radius = if (config.cornerRadiusDp >= 100f) {
            maxRadius
        } else {
            min(config.cornerRadiusDp * density, maxRadius)
        }

        // 1. Frosted liquid glass body
        canvas.drawRoundRect(rectF, radius, radius, bodyPaint)

        // 2. Curved top optical sheen
        canvas.drawRoundRect(rectF, radius, radius, sheenPaint)

        // 3. Dynamic finger-tracked specular touch glow
        if (config.touchGlow && glowProgress > 0.01f) {
            val gx = if (touchX >= 0f) touchX else rectF.centerX()
            val gy = if (touchY >= 0f) touchY else rectF.centerY()
            val glowRadius = max(w, h) * 0.72f
            val coreAlpha = (glowProgress * 165).toInt().coerceIn(0, 220)
            val edgeAlpha = (glowProgress * 70).toInt().coerceIn(0, 120)

            glowPaint.shader = RadialGradient(
                gx, gy, glowRadius,
                intArrayOf(
                    Color.argb(coreAlpha, 255, 255, 255),
                    Color.argb(edgeAlpha, 210, 234, 255),
                    Color.TRANSPARENT
                ),
                floatArrayOf(0f, 0.55f, 1f),
                Shader.TileMode.CLAMP
            )
            canvas.drawRoundRect(rectF, radius, radius, glowPaint)
        }

        // 4. Inner depth hairline + Outer specular Liquid Glass rim
        canvas.drawRoundRect(innerRectF, max(0f, radius - 1f), max(0f, radius - 1f), innerRimPaint)
        canvas.drawRoundRect(rectF, radius, radius, rimPaint)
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
