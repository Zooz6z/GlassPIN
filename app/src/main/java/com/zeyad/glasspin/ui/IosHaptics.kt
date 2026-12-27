package com.zeyad.glasspin.ui

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View

/**
 * Authentic iOS Taptic Engine micro-tap haptic feedback for Android 13–17.
 * Uses Composition primitives (PRIMITIVE_CLICK / PRIMITIVE_LOW_TICK) for a crisp,
 * short mechanical click without Android's long mushy buzz.
 */
object IosHaptics {

    private fun getVibrator(context: Context): Vibrator? {
        return runCatching {
            val vm = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
            vm?.defaultVibrator
        }.getOrNull()
    }

    /**
     * Fires an iPhone-like crisp Taptic tap on PIN digit press.
     * @param strength 0 = Light, 1 = Balanced (iOS Default), 2 = Strong
     */
    fun tapKey(view: View, strength: Int) {
        val vibrator = getVibrator(view.context)
        if (vibrator != null && vibrator.hasVibrator()) {
            val fired = runCatching {
                val effect = buildIosTapEffect(vibrator, strength)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    val attrs = VibrationAttributes.Builder()
                        .setUsage(VibrationAttributes.USAGE_TOUCH)
                        .build()
                    vibrator.vibrate(effect, attrs)
                } else {
                    @Suppress("DEPRECATION")
                    vibrator.vibrate(effect)
                }
                true
            }.getOrDefault(false)
            if (fired) return
        }
        // Graceful fallback if Vibrator permission/service is restricted
        runCatching {
            view.performHapticFeedback(
                HapticFeedbackConstants.KEYBOARD_TAP,
                HapticFeedbackConstants.FLAG_IGNORE_GLOBAL_SETTING
            )
        }
    }

    /**
     * Fires an iPhone-like crisp double-thud haptic on wrong PIN entry.
     */
    fun errorDoubleTap(view: View) {
        val vibrator = getVibrator(view.context) ?: return
        if (!vibrator.hasVibrator()) return
        runCatching {
            val comp = VibrationEffect.startComposition()
            val supported = vibrator.areAllPrimitivesSupported(
                VibrationEffect.Composition.PRIMITIVE_CLICK
            )
            val effect = if (supported) {
                comp.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f)
                    .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f, 75)
                    .compose()
            } else {
                VibrationEffect.createWaveform(longArrayOf(0, 14, 65, 18), intArrayOf(0, 180, 0, 220), -1)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val attrs = VibrationAttributes.Builder()
                    .setUsage(VibrationAttributes.USAGE_TOUCH)
                    .build()
                vibrator.vibrate(effect, attrs)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(effect)
            }
        }
    }

    private fun buildIosTapEffect(vibrator: Vibrator, strength: Int): VibrationEffect {
        val hasLowTick = vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_LOW_TICK)
        val hasClick = vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK)

        return when (strength.coerceIn(0, 2)) {
            0 -> { // Light Taptic
                when {
                    hasLowTick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.60f)
                        .compose()
                    hasClick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.35f)
                        .compose()
                    else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK)
                }
            }
            2 -> { // Strong Taptic
                when {
                    hasClick && hasLowTick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.95f)
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.40f, 6)
                        .compose()
                    hasClick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1.0f)
                        .compose()
                    else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_HEAVY_CLICK)
                }
            }
            else -> { // Balanced (iPhone Default)
                when {
                    hasClick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.65f)
                        .compose()
                    hasLowTick -> VibrationEffect.startComposition()
                        .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.85f)
                        .compose()
                    else -> VibrationEffect.createPredefined(VibrationEffect.EFFECT_CLICK)
                }
            }
        }
    }
}
