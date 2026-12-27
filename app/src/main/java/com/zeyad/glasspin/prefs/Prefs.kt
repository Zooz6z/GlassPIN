package com.zeyad.glasspin.prefs

import android.content.Context
import android.content.SharedPreferences
import de.robv.android.xposed.XSharedPreferences

data class GlassPinConfig(
    val enabled: Boolean = true,
    val unblurBackground: Boolean = true,
    val springRebound: Boolean = true,
    val springStrength: Float = 1.0f, // 0.5 .. 1.6
    val iosHaptics: Boolean = true,
    val hapticStrength: Int = 1, // 0 = Light, 1 = Balanced, 2 = Strong
    val touchGlow: Boolean = true,
    val glassAlpha: Float = 0.22f, // 0.08 .. 0.45
    val rimHighlight: Float = 0.78f, // 0.20 .. 1.0
    val cornerRadiusDp: Float = 999f, // 999f = Full Circle (iOS)
    val nativeBlurRadius: Int = 68, // HyperOS MiBlur radius (px)
    val dragDistanceDp: Float = 9f
)

object Prefs {
    const val PKG_NAME = "com.zeyad.glasspin"
    const val PREFS_NAME = "glasspin_prefs"

    const val KEY_ENABLED = "enabled"
    const val KEY_UNBLUR = "unblur_bg"
    const val KEY_SPRING = "spring_rebound"
    const val KEY_SPRING_STRENGTH = "spring_strength"
    const val KEY_HAPTICS = "ios_haptics"
    const val KEY_HAPTIC_STRENGTH = "haptic_strength"
    const val KEY_TOUCH_GLOW = "touch_glow"
    const val KEY_GLASS_ALPHA = "glass_alpha"
    const val KEY_RIM_HIGHLIGHT = "rim_highlight"
    const val KEY_CORNER_RADIUS = "corner_radius_dp"
    const val KEY_BLUR_RADIUS = "native_blur_radius"
    const val KEY_DRAG_DISTANCE = "drag_distance_dp"

    @Suppress("DEPRECATION")
    fun getAppPrefs(context: Context): SharedPreferences {
        return try {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_WORLD_READABLE)
        } catch (_: SecurityException) {
            context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        }
    }

    fun readAppConfig(context: Context): GlassPinConfig {
        val p = getAppPrefs(context)
        return GlassPinConfig(
            enabled = p.getBoolean(KEY_ENABLED, true),
            unblurBackground = p.getBoolean(KEY_UNBLUR, true),
            springRebound = p.getBoolean(KEY_SPRING, true),
            springStrength = p.getFloat(KEY_SPRING_STRENGTH, 1.0f),
            iosHaptics = p.getBoolean(KEY_HAPTICS, true),
            hapticStrength = p.getInt(KEY_HAPTIC_STRENGTH, 1),
            touchGlow = p.getBoolean(KEY_TOUCH_GLOW, true),
            glassAlpha = p.getFloat(KEY_GLASS_ALPHA, 0.22f),
            rimHighlight = p.getFloat(KEY_RIM_HIGHLIGHT, 0.78f),
            cornerRadiusDp = p.getFloat(KEY_CORNER_RADIUS, 999f),
            nativeBlurRadius = p.getInt(KEY_BLUR_RADIUS, 68),
            dragDistanceDp = p.getFloat(KEY_DRAG_DISTANCE, 9f)
        )
    }

    @Volatile
    private var xPrefs: XSharedPreferences? = null

    fun readXposedConfig(): GlassPinConfig {
        return runCatching {
            val prefs = xPrefs ?: XSharedPreferences(PKG_NAME, PREFS_NAME).also {
                it.makeWorldReadable()
                xPrefs = it
            }
            prefs.reload()
            GlassPinConfig(
                enabled = prefs.getBoolean(KEY_ENABLED, true),
                unblurBackground = prefs.getBoolean(KEY_UNBLUR, true),
                springRebound = prefs.getBoolean(KEY_SPRING, true),
                springStrength = prefs.getFloat(KEY_SPRING_STRENGTH, 1.0f),
                iosHaptics = prefs.getBoolean(KEY_HAPTICS, true),
                hapticStrength = prefs.getInt(KEY_HAPTIC_STRENGTH, 1),
                touchGlow = prefs.getBoolean(KEY_TOUCH_GLOW, true),
                glassAlpha = prefs.getFloat(KEY_GLASS_ALPHA, 0.22f),
                rimHighlight = prefs.getFloat(KEY_RIM_HIGHLIGHT, 0.78f),
                cornerRadiusDp = prefs.getFloat(KEY_CORNER_RADIUS, 999f),
                nativeBlurRadius = prefs.getInt(KEY_BLUR_RADIUS, 68),
                dragDistanceDp = prefs.getFloat(KEY_DRAG_DISTANCE, 9f)
            )
        }.getOrElse { GlassPinConfig() }
    }
}
