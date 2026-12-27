package com.zeyad.glasspin.ui

import android.view.Choreographer
import android.view.MotionEvent
import android.view.View
import com.zeyad.glasspin.prefs.GlassPinConfig
import kotlin.math.abs
import kotlin.math.tanh

/**
 * Pure 120Hz Choreographer-driven iOS Spring & Drag Rebound physics controller.
 * Uses zero external AndroidX physics classes so it runs with 0 classloader risk inside SystemUI.
 *
 * Never consumes MotionEvents (always returns false) so native PIN key entry works 100% reliably.
 */
class PinSpringTouchController(
    private val view: View,
    private val glassDrawable: LiquidGlassPinDrawable,
    private var configProvider: () -> GlassPinConfig
) : View.OnTouchListener, Choreographer.FrameCallback {

    private var downRawX = 0f
    private var downRawY = 0f
    private var isPressed = false

    // Spring state: scale, tx, ty, glow
    private var curScale = 1f
    private var velScale = 0f
    private var targetScale = 1f

    private var curTx = 0f
    private var velTx = 0f
    private var targetTx = 0f

    private var curTy = 0f
    private var velTy = 0f
    private var targetTy = 0f

    private var curGlow = 0f
    private var targetGlow = 0f
    private var lastTouchX = -1f
    private var lastTouchY = -1f

    private var running = false
    private var lastFrameNanos = 0L

    override fun onTouch(v: View, event: MotionEvent): Boolean {
        val cfg = configProvider()
        if (!cfg.enabled) return false

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                isPressed = true
                downRawX = event.rawX
                downRawY = event.rawY
                lastTouchX = event.x
                lastTouchY = event.y

                if (cfg.iosHaptics) {
                    IosHaptics.tapKey(v, cfg.hapticStrength)
                }

                if (cfg.springRebound) {
                    // Authentic iOS / HyperLight subtle inflate on press
                    targetScale = 1.0f + (0.095f * cfg.springStrength.coerceIn(0.4f, 1.6f))
                } else {
                    targetScale = 1.0f
                }
                targetTx = 0f
                targetTy = 0f
                targetGlow = if (cfg.touchGlow) 1.0f else 0f
                startLoop()
            }

            MotionEvent.ACTION_MOVE -> {
                if (!isPressed) return false
                lastTouchX = event.x
                lastTouchY = event.y

                if (cfg.springRebound) {
                    val density = v.resources.displayMetrics.density
                    val maxDragPx = cfg.dragDistanceDp * density * cfg.springStrength.coerceIn(0.4f, 1.6f)
                    val dx = event.rawX - downRawX
                    val dy = event.rawY - downRawY
                    // Smooth rubber-band resistance curve (iOS feel)
                    targetTx = (maxDragPx * tanh((dx / (maxDragPx * 2.4f)).toDouble())).toFloat()
                    targetTy = (maxDragPx * tanh((dy / (maxDragPx * 2.4f)).toDouble())).toFloat()
                }
                glassDrawable.setTouchGlow(lastTouchX, lastTouchY, curGlow)
                startLoop()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                isPressed = false
                targetScale = 1.0f
                targetTx = 0f
                targetTy = 0f
                targetGlow = 0f
                startLoop()
            }
        }
        // CRITICAL: Never consume the event so HyperOS PIN input registers every tap!
        return false
    }

    private fun startLoop() {
        if (!running) {
            running = true
            lastFrameNanos = 0L
            Choreographer.getInstance().postFrameCallback(this)
        }
    }

    override fun doFrame(frameTimeNanos: Long) {
        if (!running) return
        val dt = if (lastFrameNanos == 0L) {
            1f / 120f
        } else {
            ((frameTimeNanos - lastFrameNanos) / 1_000_000_000f).coerceIn(0.001f, 0.033f)
        }
        lastFrameNanos = frameTimeNanos

        // Underdamped iOS spring constants (snappy with crisp subtle overshoot on release)
        val stiffness = if (isPressed) 520f else 410f
        val damping = if (isPressed) 32f else 22.5f // zeta ~= 0.55 on release

        // Step scale
        val fScale = (targetScale - curScale) * stiffness - velScale * damping
        velScale += fScale * dt
        curScale += velScale * dt

        // Step translation X
        val fTx = (targetTx - curTx) * stiffness - velTx * damping
        velTx += fTx * dt
        curTx += velTx * dt

        // Step translation Y
        val fTy = (targetTy - curTy) * stiffness - velTy * damping
        velTy += fTy * dt
        curTy += velTy * dt

        // Smooth exponential glow decay/rise
        val glowSpeed = if (targetGlow > curGlow) 24f else 11f
        curGlow += (targetGlow - curGlow) * (glowSpeed * dt).coerceAtMost(1f)

        view.scaleX = curScale
        view.scaleY = curScale
        view.translationX = curTx
        view.translationY = curTy
        glassDrawable.setTouchGlow(lastTouchX, lastTouchY, curGlow)

        val settled = !isPressed &&
            abs(curScale - targetScale) < 0.001f && abs(velScale) < 0.005f &&
            abs(curTx) < 0.15f && abs(velTx) < 0.5f &&
            abs(curTy) < 0.15f && abs(velTy) < 0.5f &&
            abs(curGlow - targetGlow) < 0.005f

        if (settled) {
            curScale = 1f; velScale = 0f
            curTx = 0f; velTx = 0f
            curTy = 0f; velTy = 0f
            curGlow = 0f
            view.scaleX = 1f
            view.scaleY = 1f
            view.translationX = 0f
            view.translationY = 0f
            glassDrawable.setTouchGlow(lastTouchX, lastTouchY, 0f)
            running = false
        } else {
            Choreographer.getInstance().postFrameCallback(this)
        }
    }
}
