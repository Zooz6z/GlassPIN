package com.zeyad.glasspin

import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.materialswitch.MaterialSwitch
import com.google.android.material.slider.Slider
import com.zeyad.glasspin.prefs.GlassPinConfig
import com.zeyad.glasspin.prefs.Prefs
import com.zeyad.glasspin.ui.LiquidGlassPinDrawable
import com.zeyad.glasspin.ui.PinSpringTouchController
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var config: GlassPinConfig
    private val previewDrawables = mutableListOf<LiquidGlassPinDrawable>()

    // Hooked by MainHook to return true when active in Vector / LSPosed
    @androidx.annotation.Keep
    fun isModuleActive(): Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WindowCompat.setDecorFitsSystemWindows(window, true)
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL

        config = Prefs.readAppConfig(this)
        setContentView(buildRootView())
    }

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).roundToInt()

    private fun buildRootView(): View {
        val bgGradient = GradientDrawable(
            GradientDrawable.Orientation.TL_BR,
            intArrayOf(
                Color.parseColor("#0B1220"),
                Color.parseColor("#13233F"),
                Color.parseColor("#0A101D")
            )
        )

        val scroll = ScrollView(this).apply {
            background = bgGradient
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(22), dp(18), dp(36))
        }

        // Header
        container.addView(TextView(this).apply {
            text = "GlassPIN"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        container.addView(TextView(this).apply {
            text = "تأثير Liquid Glass وحركة واهتزاز iOS لأزرار الباسورد فقط — وباقي الجهاز يفضل على Soft Glass الأصلي"
            textSize = 13.5f
            setTextColor(Color.parseColor("#B8C7E0"))
            setPadding(0, dp(4), 0, dp(14))
        })

        // Module status badge
        val active = isModuleActive()
        container.addView(buildGlassCard().apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), dp(12), dp(16), dp(12))
            addView(TextView(this@MainActivity).apply {
                text = if (active) "● الموديول مفعّل وجاهز (SystemUI فقط)" else "● الموديول غير مفعّل بعد — فعّله في Vector على SystemUI"
                textSize = 13.5f
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (active) Color.parseColor("#6EE7B7") else Color.parseColor("#FCD34D"))
            })
        })

        // Interactive live Liquid Glass PIN Preview Card
        container.addView(buildPreviewCard())

        // Main switches card
        val switchesCard = buildGlassCard()
        switchesCard.addView(sectionTitle("التحكم الأساسي"))
        switchesCard.addView(buildSwitchRow(
            title = "تفعيل أزرار الزجاج السائل",
            subtitle = "تطبيق Liquid Glass على لوحة أرقام شاشة القفل فقط",
            checked = config.enabled
        ) { saveConfig { it.copy(enabled = this) } })

        switchesCard.addView(buildSwitchRow(
            title = "إزالة التضبيب والتعتيم خلف الأرقام",
            subtitle = "إظهار خلفية شاشة القفل واضحة ورا أزرار الزجاج",
            checked = config.unblurBackground
        ) { saveConfig { it.copy(unblurBackground = this) } })

        switchesCard.addView(buildSwitchRow(
            title = "حركة ارتداد وسحب iOS (Spring)",
            subtitle = "تكبير ناعم عند اللمس مع تتبع الإصبع وارتداد نابضي",
            checked = config.springRebound
        ) { saveConfig { it.copy(springRebound = this) } })

        switchesCard.addView(buildSwitchRow(
            title = "توهج اللمس الزجاجي (Touch Glow)",
            subtitle = "إضاءة بصرية تتبع مكان لمس الإصبع على الزر",
            checked = config.touchGlow
        ) { saveConfig { it.copy(touchGlow = this) } })

        switchesCard.addView(buildSwitchRow(
            title = "اهتزاز الآيفون (Taptic Engine)",
            subtitle = "نقرة قصيرة وحادة مثل iOS مع اهتزاز مزدوج عند الخطأ",
            checked = config.iosHaptics
        ) { saveConfig { it.copy(iosHaptics = this) } })
        container.addView(switchesCard)

        // Tuning sliders card
        val tuneCard = buildGlassCard()
        tuneCard.addView(sectionTitle("ضبط الزجاج والاهتزاز"))

        tuneCard.addView(buildSliderRow(
            title = "قوة اهتزاز iOS (0 خفيف · 1 متوازن · 2 قوي)",
            value = config.hapticStrength.toFloat(),
            from = 0f, to = 2f, step = 1f
        ) { v -> saveConfig { it.copy(hapticStrength = v.roundToInt()) } })

        tuneCard.addView(buildSliderRow(
            title = "قوة حركة السبرنج والارتداد",
            value = config.springStrength,
            from = 0.5f, to = 1.6f, step = 0.1f
        ) { v -> saveConfig { it.copy(springStrength = v) } })

        tuneCard.addView(buildSliderRow(
            title = "شفافية جسم الزجاج",
            value = config.glassAlpha,
            from = 0.08f, to = 0.45f, step = 0.01f
        ) { v -> saveConfig { it.copy(glassAlpha = v) } })

        tuneCard.addView(buildSliderRow(
            title = "لمعة حواف الزجاج (Rim Highlight)",
            value = config.rimHighlight,
            from = 0.20f, to = 1.0f, step = 0.05f
        ) { v -> saveConfig { it.copy(rimHighlight = v) } })

        tuneCard.addView(buildSliderRow(
            title = "تضبيب الزجاج الداخلي (HyperOS MiBlur)",
            value = config.nativeBlurRadius.toFloat(),
            from = 20f, to = 130f, step = 4f
        ) { v -> saveConfig { it.copy(nativeBlurRadius = v.roundToInt()) } })

        tuneCard.addView(buildSliderRow(
            title = "شكل الأزرار (100 = دائري iOS كامل)",
            value = config.cornerRadiusDp.coerceAtMost(100f),
            from = 14f, to = 100f, step = 2f
        ) { v ->
            val radius = if (v >= 98f) 999f else v
            saveConfig { it.copy(cornerRadiusDp = radius) }
        })
        container.addView(tuneCard)

        // One-tap SystemUI Restart button
        val restartBtn = MaterialButton(this).apply {
            text = "إعادة تشغيل SystemUI لتطبيق التغييرات"
            textSize = 15f
            setTextColor(Color.WHITE)
            setBackgroundColor(Color.parseColor("#2563EB"))
            cornerRadius = dp(18)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
            setOnClickListener { restartSystemUi() }
        }
        container.addView(restartBtn)

        scroll.addView(container)
        return scroll
    }

    private fun buildPreviewCard(): LinearLayout {
        val card = buildGlassCard().apply {
            clipChildren = false
            clipToPadding = false
        }
        card.addView(sectionTitle("معاينة حية (اضغط واسحب الأزرار للتجربة)"))

        val previewBg = FrameLayout(this).apply {
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(
                    Color.parseColor("#1D4ED8"),
                    Color.parseColor("#0F766E"),
                    Color.parseColor("#1E1B4B")
                )
            ).apply { cornerRadius = dp(20).toFloat() }
            setPadding(dp(16), dp(18), dp(16), dp(18))
            clipChildren = false
            clipToPadding = false
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { topMargin = dp(8) }
        }

        val grid = GridLayout(this).apply {
            columnCount = 3
            rowCount = 2
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val digits = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO")
        val btnSize = dp(74)
        for ((num, letters) in digits) {
            val btn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                layoutParams = GridLayout.LayoutParams().apply {
                    width = btnSize
                    height = btnSize
                    setMargins(dp(9), dp(7), dp(9), dp(7))
                }
                addView(TextView(this@MainActivity).apply {
                    text = num
                    textSize = 26f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                })
                if (letters.isNotEmpty()) {
                    addView(TextView(this@MainActivity).apply {
                        text = letters
                        textSize = 9.5f
                        letterSpacing = 0.14f
                        setTextColor(Color.parseColor("#D8E6FF"))
                        gravity = Gravity.CENTER
                    })
                }
            }
            val drawable = LiquidGlassPinDrawable(config, resources.displayMetrics.density)
            previewDrawables.add(drawable)
            btn.background = drawable
            btn.setOnTouchListener(PinSpringTouchController(btn, drawable) { config })
            grid.addView(btn)
        }

        previewBg.addView(grid)
        card.addView(previewBg)
        return card
    }

    private fun buildGlassCard(): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(14), dp(16), dp(14))
            background = GradientDrawable().apply {
                setColor(Color.argb(34, 255, 255, 255))
                setStroke(dp(1), Color.argb(55, 255, 255, 255))
                cornerRadius = dp(22).toFloat()
            }
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(12) }
        }
    }

    private fun sectionTitle(label: String): TextView {
        return TextView(this).apply {
            text = label
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.parseColor("#93C5FD"))
            setPadding(0, 0, 0, dp(6))
        }
    }

    private fun buildSwitchRow(
        title: String,
        subtitle: String,
        checked: Boolean,
        onToggle: Boolean.() -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(0, dp(8), 0, dp(8))

            val textCol = LinearLayout(this@MainActivity).apply {
                orientation = LinearLayout.VERTICAL
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f)
                addView(TextView(this@MainActivity).apply {
                    text = title
                    textSize = 15f
                    setTextColor(Color.WHITE)
                    typeface = Typeface.DEFAULT_BOLD
                })
                addView(TextView(this@MainActivity).apply {
                    text = subtitle
                    textSize = 12f
                    setTextColor(Color.parseColor("#B8C7E0"))
                })
            }

            val sw = MaterialSwitch(this@MainActivity).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> isChecked.onToggle() }
            }

            addView(textCol)
            addView(sw)
        }
    }

    private fun buildSliderRow(
        title: String,
        value: Float,
        from: Float,
        to: Float,
        step: Float,
        onChange: (Float) -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(6), 0, dp(4))

            val valueText = TextView(this@MainActivity).apply {
                text = "$title: ${formatVal(value, step)}"
                textSize = 13.5f
                setTextColor(Color.WHITE)
            }
            val slider = Slider(this@MainActivity).apply {
                valueFrom = from
                valueTo = to
                stepSize = step
                this.value = value.coerceIn(from, to)
                addOnChangeListener { _, v, _ ->
                    valueText.text = "$title: ${formatVal(v, step)}"
                    onChange(v)
                }
            }
            addView(valueText)
            addView(slider)
        }
    }

    private fun formatVal(v: Float, step: Float): String {
        return if (step >= 1f) v.roundToInt().toString() else String.format(java.util.Locale.US, "%.2f", v)
    }

    private fun saveConfig(transform: (GlassPinConfig) -> GlassPinConfig) {
        config = transform(config)
        val p = Prefs.getAppPrefs(this)
        p.edit()
            .putBoolean(Prefs.KEY_ENABLED, config.enabled)
            .putBoolean(Prefs.KEY_UNBLUR, config.unblurBackground)
            .putBoolean(Prefs.KEY_SPRING, config.springRebound)
            .putFloat(Prefs.KEY_SPRING_STRENGTH, config.springStrength)
            .putBoolean(Prefs.KEY_HAPTICS, config.iosHaptics)
            .putInt(Prefs.KEY_HAPTIC_STRENGTH, config.hapticStrength)
            .putBoolean(Prefs.KEY_TOUCH_GLOW, config.touchGlow)
            .putFloat(Prefs.KEY_GLASS_ALPHA, config.glassAlpha)
            .putFloat(Prefs.KEY_RIM_HIGHLIGHT, config.rimHighlight)
            .putFloat(Prefs.KEY_CORNER_RADIUS, config.cornerRadiusDp)
            .putInt(Prefs.KEY_BLUR_RADIUS, config.nativeBlurRadius)
            .putFloat(Prefs.KEY_DRAG_DISTANCE, config.dragDistanceDp)
            .apply()

        previewDrawables.forEach { it.updateConfig(config) }
    }

    private fun restartSystemUi() {
        runCatching {
            val proc = Runtime.getRuntime().exec(arrayOf("su", "-c", "killall com.android.systemui"))
            val code = proc.waitFor()
            if (code == 0) {
                Toast.makeText(this, "تمت إعادة تشغيل SystemUI بنجاح", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "تأكد من منح صلاحية Root أو أعد تشغيل SystemUI من Vector", Toast.LENGTH_LONG).show()
            }
        }.onFailure {
            Toast.makeText(this, "تأكد من منح صلاحية Root أو أعد تشغيل SystemUI من Vector", Toast.LENGTH_LONG).show()
        }
    }
}
