package com.zeyad.glasspin.xposed

import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewGroup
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

class MainHook : IXposedHookLoadPackage {

    companion object {
        private const val TAG = "GlassPIN"
        private const val TAG_KEY_DRAWABLE = 0x7A474C50 // Unique tag ID for styled views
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

        XposedBridge.log("$TAG: Initializing HyperOS 4 Lock Screen PIN Liquid Glass hooks")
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
                view.post { applyLiquidGlassToButton(view) }
            }
        })

        // Re-apply if HyperOS reloads theme/colors on NumPadKey
        for (methodName in listOf("onFinishInflate", "reloadColors", "updateView", "onAttachedToWindow")) {
            runCatching {
                XposedBridge.hookAllMethods(numPadClass, methodName, object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val view = param.thisObject as? View ?: return
                        applyLiquidGlassToButton(view)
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

            runCatching {
                XposedBridge.hookAllMethods(clazz, "onFinishInflate", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val root = param.thisObject as? ViewGroup ?: return
                        root.post { stylePinContainer(root) }
                    }
                })
            }

            runCatching {
                XposedBridge.hookAllMethods(clazz, "onAttachedToWindow", object : XC_MethodHook() {
                    override fun afterHookedMethod(param: MethodHookParam) {
                        val root = param.thisObject as? ViewGroup ?: return
                        root.post { stylePinContainer(root) }
                    }
                })
            }

            // Optional iPhone double-thud haptic when wrong PIN is entered
            for (errMethod in listOf("startWrongPasswordAnimation", "onWrongPassword", "resetPasswordText")) {
                runCatching {
                    XposedBridge.hookAllMethods(clazz, errMethod, object : XC_MethodHook() {
                        override fun afterHookedMethod(param: MethodHookParam) {
                            val root = param.thisObject as? View ?: return
                            val cfg = Prefs.readXposedConfig()
                            if (!cfg.enabled || !cfg.iosHaptics) return
                            // resetPasswordText(animate=true, announce=true) -> trigger only on animated wrong-PIN reset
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
            // Allow iOS spring scale & drag rebound to expand slightly outside button bounds without clipping
            disableClippingRecursively(root)

            // Optional: remove heavy dark scrim/blur behind the PIN pad
            if (cfg.unblurBackground) {
                clearPinBackgroundBlur(root)
            }

            // Find all NumPadKey buttons + delete/ok buttons inside PIN container
            val queue = ArrayDeque<View>()
            queue.add(root)
            while (queue.isNotEmpty()) {
                val v = queue.removeFirst()
                val clsName = v.javaClass.name
                val idName = runCatching {
                    if (v.id != View.NO_ID) v.resources.getResourceEntryName(v.id) else ""
                }.getOrDefault("")

                if (clsName.contains("NumPadKey") ||
                    clsName.contains("NumPadButton") ||
                    idName == "delete_button" ||
                    idName == "key_enter"
                ) {
                    applyLiquidGlassToButton(v)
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

    private fun applyLiquidGlassToButton(view: View) {
        val cfg = Prefs.readXposedConfig()
        if (!cfg.enabled) return

        runCatching {
            val existing = view.getTag(TAG_KEY_DRAWABLE) as? LiquidGlassPinDrawable
            val drawable = if (existing != null) {
                existing.updateConfig(cfg)
                existing
            } else {
                val created = LiquidGlassPinDrawable(cfg, view.resources.displayMetrics.density)
                view.setTag(TAG_KEY_DRAWABLE, created)
                val controller = PinSpringTouchController(view, created) { Prefs.readXposedConfig() }
                attachChainedTouchListener(view, controller)
                created
            }

            // Apply optical Liquid Glass surface
            view.background = drawable
            view.clipToOutline = true

            // Try enabling HyperOS native hardware backdrop blur on this PIN button only
            applyHyperOsNativeBlur(view, cfg)
        }.onFailure {
            XposedBridge.log("$TAG: applyLiquidGlassToButton safe-caught: ${it.message}")
        }
    }

    /**
     * Enables Xiaomi HyperOS hardware pass-through blur strictly on the PIN button view
     * via safe reflection so other system views remain 100% untouched.
     */
    private fun applyHyperOsNativeBlur(view: View, cfg: GlassPinConfig) {
        runCatching {
            val viewClass = View::class.java
            val setMode = viewClass.getMethod("setMiBackgroundBlurMode", Int::class.javaPrimitiveType)
            val setRadius = viewClass.getMethod("setMiBackgroundBlurRadius", Int::class.javaPrimitiveType)
            // Mode 1 = background blur behind view (HyperOS 2/3/4 MiBlur)
            setMode.invoke(view, 1)
            setRadius.invoke(view, cfg.nativeBlurRadius.coerceIn(20, 140))
        }
    }

    /**
     * Clears heavy dimming/blur directly on the PIN view container (PinKeyUnblur)
     * without touching global keyguard or notification shade blur.
     */
    private fun clearPinBackgroundBlur(root: ViewGroup) {
        runCatching {
            if (root.background is ColorDrawable) {
                root.setBackgroundColor(Color.TRANSPARENT)
            }
            val setMode = View::class.java.getMethod("setMiBackgroundBlurMode", Int::class.javaPrimitiveType)
            setMode.invoke(root, 0)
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

    /**
     * Safely chains our non-consuming touch listener with any existing OnTouchListener on the view.
     */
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
