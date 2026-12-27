package com.zeyad.glasspin

import android.graphics.Color
import android.graphics.Outline
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.view.ViewOutlineProvider
import android.widget.FrameLayout
import android.widget.GridLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.annotation.Keep
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import com.zeyad.glasspin.prefs.GlassPinConfig
import com.zeyad.glasspin.prefs.Prefs
import com.zeyad.glasspin.ui.LiquidGlassPinDrawable
import com.zeyad.glasspin.ui.PinSpringTouchController
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var config: GlassPinConfig
    private val previewDrawables = mutableListOf<LiquidGlassPinDrawable>()

    @Keep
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
                Color.parseColor("#08101E"),
                Color.parseColor("#112340"),
                Color.parseColor("#070D19")
            )
        )

        val scroll = ScrollView(this).apply {
            background = bgGradient
            isFillViewport = true
        }

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(18), dp(24), dp(18), dp(36))
        }

        // Header
        container.addView(TextView(this).apply {
            text = "GlassPIN"
            textSize = 28f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        })
        container.addView(TextView(this).apply {
            text = "أزرار باسورد دائرية بـ Liquid Glass وحركة واهتزاز iOS — وباقي الجهاز يفضل على Soft Glass الأصلي"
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

        // Interactive live iPhone Circular Liquid Glass PIN Preview Card
        container.addView(buildPreviewCard())

        // Main switches card
        val switchesCard = buildGlassCard()
        switchesCard.addView(sectionTitle("التحكم الأساسي"))
        switchesCard.addView(buildSwitchRow(
            title = "تفعيل أزرار الزجاج السائل الدائرية",
            subtitle = "تطبيق Liquid Glass وتباعد الآيفون على لوحة الباسورد فقط",
            checked = config.enabled
        ) { saveConfig { it.copy(enabled = this) } })

        switchesCard.addView(buildSwitchRow(
            title = "إزالة التضبيب والتعتيم خلف الأرقام",
            subtitle = "إظهار خلفية شاشة القفل واضحة ورا الأزرار الزجاجية",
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

        // Tuning SeekBars card (crash-proof integer SeekBars!)
        val tuneCard = buildGlassCard()
        tuneCard.addView(sectionTitle("ضبط الزجاج والاهتزاز"))

        tuneCard.addView(buildSeekRow(
            title = "قوة اهتزاز iOS (0 خفيف · 1 متوازن · 2 قوي)",
            max = 2,
            current = config.hapticStrength.coerceIn(0, 2),
            formatter = { listOf("خفيف", "متوازن (iOS)", "قوي")[it.coerceIn(0, 2)] }
        ) { p -> saveConfig { it.copy(hapticStrength = p) } })

        tuneCard.addView(buildSeekRow(
            title = "قوة حركة السبرنج والارتداد",
            max = 11,
            current = ((config.springStrength - 0.5f) * 10f).roundToInt().coerceIn(0, 11),
            formatter = { String.format(Locale.US, "%.1fx", 0.5f + it * 0.1f) }
        ) { p -> saveConfig { it.copy(springStrength = 0.5f + p * 0.1f) } })

        tuneCard.addView(buildSeekRow(
            title = "شفافية جسم الزجاج",
            max = 37,
            current = ((config.glassAlpha - 0.08f) * 100f).roundToInt().coerceIn(0, 37),
            formatter = { "${8 + it}%" }
        ) { p -> saveConfig { it.copy(glassAlpha = (8 + p) / 100f) } })

        tuneCard.addView(buildSeekRow(
            title = "لمعة حواف الزجاج (Rim Highlight)",
            max = 16,
            current = ((config.rimHighlight - 0.20f) / 0.05f).roundToInt().coerceIn(0, 16),
            formatter = { "${20 + it * 5}%" }
        ) { p -> saveConfig { it.copy(rimHighlight = 0.20f + p * 0.05f) } })

        tuneCard.addView(buildSeekRow(
            title = "تضبيب الزجاج الداخلي (HyperOS MiBlur)",
            max = 28,
            current = ((config.nativeBlurRadius - 24) / 4).coerceIn(0, 28),
            formatter = { "${24 + it * 4}px" }
        ) { p -> saveConfig { it.copy(nativeBlurRadius = 24 + p * 4) } })

        container.addView(tuneCard)

        // One-tap SystemUI Restart button
        val restartBtn = TextView(this).apply {
            text = "إعادة تشغيل SystemUI لتطبيق التغييرات"
            textSize = 15.5f
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#2563EB"))
                cornerRadius = dp(18).toFloat()
            }
            setPadding(dp(16), dp(15), dp(16), dp(15))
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
            ).apply { cornerRadius = dp(22).toFloat() }
            setPadding(dp(16), dp(20), dp(16), dp(20))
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
            layoutDirection = View.LAYOUT_DIRECTION_LTR
            clipChildren = false
            clipToPadding = false
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT,
                FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.CENTER
            )
        }

        val digits = listOf("1" to "", "2" to "ABC", "3" to "DEF", "4" to "GHI", "5" to "JKL", "6" to "MNO")
        val btnSize = dp(78)
        for ((num, letters) in digits) {
            val btn = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                gravity = Gravity.CENTER
                isClickable = true
                outlineProvider = object : ViewOutlineProvider() {
                    override fun getOutline(v: View, outline: Outline) {
                        val s = min(v.width, v.height)
                        outline.setOval(0, 0, s, s)
                    }
                }
                clipToOutline = true
                layoutParams = GridLayout.LayoutParams().apply {
                    width = btnSize
                    height = btnSize
                    setMargins(dp(11), dp(8), dp(11), dp(8))
                }
                addView(TextView(this@MainActivity).apply {
                    text = num
                    textSize = 28f
                    setTextColor(Color.WHITE)
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-light", Typeface.NORMAL)
                })
                if (letters.isNotEmpty()) {
                    addView(TextView(this@MainActivity).apply {
                        text = letters
                        textSize = 9.5f
                        letterSpacing = 0.14f
                        setTextColor(Color.parseColor("#E2EEFF"))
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

    @Suppress("UseSwitchCompatOrMaterialCode")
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

            val sw = Switch(this@MainActivity).apply {
                isChecked = checked
                setOnCheckedChangeListener { _, isChecked -> isChecked.onToggle() }
            }

            addView(textCol)
            addView(sw)
        }
    }

    private fun buildSeekRow(
        title: String,
        max: Int,
        current: Int,
        formatter: (Int) -> String,
        onChange: (Int) -> Unit
    ): LinearLayout {
        return LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(0, dp(8), 0, dp(6))

            val valueText = TextView(this@MainActivity).apply {
                text = "$title: ${formatter(current)}"
                textSize = 13.5f
                setTextColor(Color.WHITE)
            }
            val seek = SeekBar(this@MainActivity).apply {
                this.max = max
                progress = current.coerceIn(0, max)
                setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(sb: SeekBar?, p: Int, fromUser: Boolean) {
                        valueText.text = "$title: ${formatter(p)}"
                        if (fromUser) onChange(p)
                    }
                    override fun onStartTrackingTouch(sb: SeekBar?) {}
                    override fun onStopTrackingTouch(sb: SeekBar?) {}
                })
            }
            addView(valueText)
            addView(seek)
        }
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
