package com.zeyad.glasspin.xposed

import android.graphics.Color
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.ViewOutlineProvider
import android.widget.LinearLayout
import com.zeyad.glasspin.prefs.GlassPinConfig
import com.zeyad.glasspin.prefs.Prefs
import com.zeyad.glasspin.ui.IosHaptics
import com.zeyad.glasspin.ui.LiquidGlassPinDrawable
import com.zeyad.glasspin.ui.PinSpringTouchController
import de.robv.android.xposed.IXposedHookLoadPackage
import de.robv.android.xposed.XC_MethodHook
import de.robv.android.xposed.XC_MethodReplacement
import de.robv.android.xposed.XposedBridge
import de.robv.android.xposed.XposedHelpers
import de.robv.android.xposed.callbacks.XC_LoadPackage
import kotlin.math.min
import kotlin.math.roundToInt

class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "GlassPIN"
        private const val TAG_KEY_DRAWABLE = 0x7A474C50
    }

    override fun handleLoadPackage(lpparam: XC_LoadPackage.LoadPackageParam) {
        // 1. Self-hook to report active module status inside GlassPIN app
        if (lpparam.packageName == Prefs.PKG_NAME) {
            runCatching {
                XposedHelpers.findAndHookMethod(
                    "com.zeyad.glasspin.MainActivity",
                    lpparam.classLoader,
                    "isModuleActive",
                    XC_MethodReplacement.returnConstant(true)
                )
            }
            return
        }

        // 2. Strictly scope to SystemUI ONLY (zero hooks in Launcher, Settings, or Framework)
        if (lpparam.packageName != "com.android.systemui") return

        XposedBridge.log("$TAG: Initializing HyperOS 4 iPhone Circular Liquid Glass PIN hooks")
        hookNumPadKey(lpparam.classLoader)
        hookKeyguardPinView(lpparam.classLoader)
    }

    private fun hookNumPadKey(cl: ClassLoader) {
        val numPadClass = runCatching {
            XposedHelpers.findClass("com.android.keyguard.NumPadKey", cl)
        }.getOrNull() ?: return

        XposedBridge.hookAllConstructors(numPadClass, object : XC_MethodHook() {
            override fun afterHookedMethod(param: MethodHookParam) {
                val view = param.thisObject as? View ?: return
                view.post { applyLiquidGlassToButton(view, forceCircularSize = true) }
            }
        })

        for (methodName in listOf("onFinishInflate", "reloadColors", "updateView", "onAttachedToWindow")) {
            runCatching {
                XposedBridge.hookAllMethods(numPadClass, methodName, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val view = param.thisObject as? View ?: return
                        applyLiquidGlassToButton(view, forceCircularSize = true)
                    }
                })
            }
        }
    }

    private fun hookKeyguardPinView(cl: ClassLoader) {
        val pinClasses = listOf(
            "com.android.keyguard.KeyguardPINView",
            "com.android.keyguard.KeyguardPinBasedInputView"
        )

        for (className in pinClasses) {
            val clazz = runCatching { XposedHelpers.findClass(className, cl) }.getOrNull() ?: continue

            for (lifecycleMethod in listOf("onFinishInflate", "onAttachedToWindow")) {
                runCatching {
                    XposedBridge.hookAllMethods(clazz, lifecycleMethod, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val root = param.thisObject as? ViewGroup ?: return
                            root.post { stylePinContainer(root) }
                        }
                    })
                }
            }

            // Authentic iPhone double-thud haptic when wrong PIN is entered
            for (errMethod in listOf("startWrongPasswordAnimation", "onWrongPassword", "resetPasswordText")) {
                runCatching {
                    XposedBridge.hookAllMethods(clazz, errMethod, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val root = param.thisObject as? View ?: return
                            val cfg = Prefs.readXposedConfig()
                            if (!cfg.enabled || !cfg.iosHaptics) return
                            if (errMethod == "resetPasswordText") {
                                val animate = param.args.getOrNull(0) as? Boolean ?: false
                                val announce = param.args.getOrNull(1) as? Boolean ?: false
                                if (animate && announce) IosHaptics.errorDoubleTap(root)
                            } else {
                                IosHaptics.errorDoubleTap(root)
                            }
                        }
                    })
                }
            }
        }
    }

    private fun stylePinContainer(root: ViewGroup) {
        val cfg = Prefs.readXposedConfig()
        if (!cfg.enabled) return

        runCatching {
            val density = root.resources.displayMetrics.density
            // Authentic iPhone PIN keypad geometry: 78dp circles, 22dp horizontal gap, 16dp vertical gap
            val circlePx = (78f * density).roundToInt()
            val hMarginPx = (11f * density).roundToInt()
            val rowGapPx = (15f * density).roundToInt()

            disableClippingRecursively(root)

            if (cfg.unblurBackground) {
                clearPinBackgroundBlur(root)
            }

            val styledRows = HashSet<ViewGroup>()
            val queue = ArrayDeque<View>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val v = queue.removeFirst()
                val clsName = v.javaClass.name
                val idName = runCatching {
                    if (v.id != View.NO_ID) v.resources.getResourceEntryName(v.id) else ""
                }.getOrDefault("")

                val isNumKey = clsName.contains("NumPadKey") || clsName.contains("NumPadButton")
                val isActionKey = idName == "delete_button" || idName == "key_enter"

                if (isNumKey || isActionKey) {
                    // Enforce exact square iPhone circle dimensions & spacing on NumPadKey
                    if (isNumKey) {
                        enforceIosCircleLayout(v, circlePx, hMarginPx)
                        (v.parent as? ViewGroup)?.let { parentRow ->
                            if (styledRows.add(parentRow)) {
                                stylePinRow(parentRow, rowGapPx)
                            }
                        }
                    }
                    applyLiquidGlassToButton(v, forceCircularSize = isNumKey)
                }

                if (v is ViewGroup) {
                    for (i in 0 until v.childCount) {
                        queue.add(v.getChildAt(i))
                    }
                }
            }
        }.onFailure {
            XposedBridge.log("$TAG: stylePinContainer safe-caught: ${it.message}")
        }
    }

    private fun enforceIosCircleLayout(view: View, circlePx: Int, hMarginPx: Int) {
        runCatching {
            val lp = view.layoutParams ?: return
            lp.width = circlePx
            lp.height = circlePx
            if (lp is LinearLayout.LayoutParams) {
                lp.weight = 0f
                lp.gravity = Gravity.CENTER
                lp.setMargins(hMarginPx, 0, hMarginPx, 0)
            } else if (lp is ViewGroup.MarginLayoutParams) {
                lp.setMargins(hMarginPx, 0, hMarginPx, 0)
            }
            view.layoutParams = lp
            view.requestLayout()
        }
    }

    private fun stylePinRow(row: ViewGroup, rowGapPx: Int) {
        runCatching {
            row.clipChildren = false
            row.clipToPadding = false
            if (row is LinearLayout) {
                row.gravity = Gravity.CENTER
            }
            val lp = row.layoutParams
            if (lp is ViewGroup.MarginLayoutParams) {
                lp.height = ViewGroup.LayoutParams.WRAP_CONTENT
                lp.topMargin = rowGapPx / 2
                lp.bottomMargin = rowGapPx / 2
                row.layoutParams = lp
            }
        }
    }

    private fun applyLiquidGlassToButton(view: View, forceCircularSize: Boolean) {
        val cfg = Prefs.readXposedConfig()
        if (!cfg.enabled) return

        runCatching {
            val density = view.resources.displayMetrics.density
            if (forceCircularSize) {
                val circlePx = (78f * density).roundToInt()
                val hMarginPx = (11f * density).roundToInt()
                enforceIosCircleLayout(view, circlePx, hMarginPx)
            }

            val existing = view.getTag(TAG_KEY_DRAWABLE) as? LiquidGlassPinDrawable
            val drawable = if (existing != null) {
                existing.updateConfig(cfg)
                existing
            } else {
                val created = LiquidGlassPinDrawable(cfg, density)
                view.setTag(TAG_KEY_DRAWABLE, created)
                val controller = PinSpringTouchController(view, created) { Prefs.readXposedConfig() }
                attachChainedTouchListener(view, controller)
                created
            }

            // Force a true circular hardware outline so MiBlur & ripple NEVER render as a rectangle
            view.outlineProvider = object : ViewOutlineProvider() {
                override fun getOutline(v: View, outline: Outline) {
                    val size = min(v.width, v.height)
                    val left = (v.width - size) / 2
                    val top = (v.height - size) / 2
                    outline.setOval(left, top, left + size, top + size)
                }
            }
            view.clipToOutline = true
            view.background = drawable

            applyHyperOsNativeBlur(view, cfg, density)
        }.onFailure {
            XposedBridge.log("$TAG: applyLiquidGlassToButton safe-caught: ${it.message}")
        }
    }

    private fun applyHyperOsNativeBlur(view: View, cfg: GlassPinConfig, density: Float) {
        runCatching {
            val viewClass = View::class.java
            viewClass.getMethod("setMiBackgroundBlurMode", Int::class.javaPrimitiveType)
                .invoke(view, 1)
            viewClass.getMethod("setMiBackgroundBlurRadius", Int::class.javaPrimitiveType)
                .invoke(view, cfg.nativeBlurRadius.coerceIn(24, 140))
            // Also pass circular corner radius to HyperOS MiBlur if available
            runCatching {
                val circleRadius = 40f * density
                viewClass.getMethod("setMiBackgroundBlurCornerRadius", Float::class.javaPrimitiveType)
                    .invoke(view, circleRadius)
            }
        }
    }

    private fun clearPinBackgroundBlur(root: ViewGroup) {
        runCatching {
            if (root.background is ColorDrawable) {
                root.setBackgroundColor(Color.TRANSPARENT)
            }
            View::class.java.getMethod("setMiBackgroundBlurMode", Int::class.javaPrimitiveType)
                .invoke(root, 0)
        }
    }

    private fun disableClippingRecursively(vg: ViewGroup) {
        vg.clipChildren = false
        vg.clipToPadding = false
        for (i in 0 until vg.childCount) {
            val child = vg.getChildAt(i)
            if (child is ViewGroup) {
                child.clipChildren = false
                child.clipToPadding = false
            }
        }
    }

    private fun attachChainedTouchListener(view: View, newListener: View.OnTouchListener) {
        val existing = runCatching {
            val info = XposedHelpers.callMethod(view, "getListenerInfo")
            XposedHelpers.getObjectField(info, "mOnTouchListener") as? View.OnTouchListener
        }.getOrNull()

        view.setOnTouchListener { v, event ->
            newListener.onTouch(v, event)
            existing?.onTouch(v, event) ?: false
        }
    }
}
