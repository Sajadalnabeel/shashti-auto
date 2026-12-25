package dev.caraalink.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView

/** Arabic, English and Kurdish keyboard drawn by the app: Android shows its own keyboard only on the phone, never on the car screen. */
@SuppressLint("ViewConstructor")
class CarKeyboard(
    context: Context,
    /** Letter layouts in switching order; the first one opens. */
    private val languages: List<Layer>,
    private val onText: (String) -> Unit,
    private val onBackspace: () -> Unit,
    private val onEnter: () -> Unit,
    private val onHide: () -> Unit,
    /** Speech in this language, as a tag such as ar-IQ; null leaves the key out. */
    private val onVoice: ((language: String) -> Unit)? = null,
) : LinearLayout(context) {

    enum class Layer(val rows: List<String>, val label: String = "", val speech: String? = null) {
        ARABIC(listOf("ضصثقفغعهخحجد", "شسيبلاتنمكط", "ئءؤرىةوزظذأإ"), "عربي", "ar-IQ"),
        ENGLISH(listOf("qwertyuiop", "asdfghjkl", "zxcvbnm"), "English", "en-US"),
        /** Sorani in the usual computer order, which runs left to right, with the second letters beside the first. */
        KURDISH(listOf("قوەرڕتیێئحۆپ", "اسشدفگغهژکلڵع", "زخجچڤبنم"), "کوردی"),
        NUMBERS(listOf("1234567890", "@#%&*-+()/", "_=:;!?\"'")),
    }

    var layer = languages.first()
        private set
    private var letters = languages.first()
    private val nextLanguage get() = languages[(languages.indexOf(letters) + 1) % languages.size]
    private var shift = false
    private val repeat = Handler(Looper.getMainLooper())

    /** What was just typed, shown here without waiting for the page. */
    private val echo = TextView(context).apply {
        textSize = 20f
        setTextColor(Color.WHITE)
        gravity = Gravity.CENTER
        isSingleLine = true
        ellipsize = android.text.TextUtils.TruncateAt.START
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(34))
    }

    fun showTyped(text: CharSequence) { echo.text = text }

    init {
        orientation = VERTICAL
        // Key rows keep their printed order in both languages; the Arabic rows are reversed below.
        layoutDirection = View.LAYOUT_DIRECTION_LTR
        setBackgroundColor(Color.parseColor("#0B1220"))
        setPadding(dp(8), dp(4), dp(8), dp(6))
        build()
    }

    override fun onDetachedFromWindow() {
        repeat.removeCallbacksAndMessages(null)
        super.onDetachedFromWindow()
    }

    private fun build() {
        repeat.removeCallbacksAndMessages(null)
        removeAllViews()
        addView(echo)
        layer.rows.forEachIndexed { i, chars ->
            val row = row()
            if (i == 2 && layer == Layer.ENGLISH) row.addView(key("⇧", 1.5f, if (shift) ACTIVE else SPECIAL) { shift = !shift; post { build() } })
            for (c in if (layer == Layer.ARABIC) chars.reversed() else chars) {
                val text = if (shift && layer == Layer.ENGLISH) c.uppercase() else c.toString()
                // Alone, Kurdish "h" looks just like the vowel beside it; the joined form tells them apart.
                val label = if (layer == Layer.KURDISH && c == '\u0647') "هـ" else text
                row.addView(key(label, 1f, KEY) { onText(text); if (shift) { shift = false; post { build() } } })
            }
            if (i == 2) row.addView(backspace())
            addView(row)
        }
        addView(row().apply {
            addView(key("▼", 1f, SPECIAL, onHide))
            addView(key(if (layer == Layer.NUMBERS) "أ ب ت / abc" else "123", 1.5f, SPECIAL) {
                layer = if (layer == Layer.NUMBERS) letters else Layer.NUMBERS
                post { build() }
            })
            addView(key(nextLanguage.label, 1.7f, ACTIVE) {
                letters = nextLanguage
                layer = letters
                post { build() }
            })
            addView(key(comma(), 0.8f, KEY) { onText(comma()) })
            val speech = letters.speech
            if (speech != null && onVoice != null) addView(key("🎤", 1.2f, SPECIAL) { onVoice.invoke(speech) })
            addView(key(" ", 5f, KEY) { onText(" ") }.apply { contentDescription = "space" })
            addView(key(".", 0.8f, KEY) { onText(".") })
            addView(key("⏎", 1.7f, ACTIVE, onEnter))
        })
    }

    private fun comma() = if (layer == Layer.ARABIC || layer == Layer.KURDISH) "،" else ","

    private fun row() = LinearLayout(context).apply {
        orientation = HORIZONTAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(50))
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun key(label: String, weight: Float, color: Int, onPress: () -> Unit) = TextView(context).apply {
        text = label
        textSize = 21f
        gravity = Gravity.CENTER
        typeface = Typeface.DEFAULT_BOLD
        setTextColor(Color.WHITE)
        background = GradientDrawable().apply { setColor(color); cornerRadius = dp(8).toFloat() }
        layoutParams = LayoutParams(0, LayoutParams.MATCH_PARENT, weight).apply { setMargins(dp(3), dp(3), dp(3), dp(3)) }
        // Acts when the finger lands, not when it lifts, and lights up at once.
        setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { light(v, true); onPress() }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> light(v, false)
            }
            true
        }
    }

    private fun light(v: View, on: Boolean) { v.alpha = if (on) 0.45f else 1f }

    @SuppressLint("ClickableViewAccessibility")
    private fun backspace() = key("⌫", 1.5f, SPECIAL) {}.apply {
        val again = object : Runnable { override fun run() { onBackspace(); repeat.postDelayed(this, 80) } }
        setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { light(v, true); onBackspace(); repeat.postDelayed(again, 450) }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> { light(v, false); repeat.removeCallbacks(again) }
            }
            true
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()

    companion object {
        fun languages(app: dev.caraalink.settings.Lang, kurdish: Boolean): List<Layer> {
            val all = if (kurdish) listOf(Layer.ARABIC, Layer.ENGLISH, Layer.KURDISH) else listOf(Layer.ARABIC, Layer.ENGLISH)
            val first = when (app) {
                dev.caraalink.settings.Lang.ENGLISH -> Layer.ENGLISH
                dev.caraalink.settings.Lang.KURDISH -> if (kurdish) Layer.KURDISH else Layer.ARABIC
                else -> Layer.ARABIC
            }
            return listOf(first) + (all - first)
        }

        private val KEY = Color.parseColor("#22304A")
        private val SPECIAL = Color.parseColor("#16203A")
        private val ACTIVE = Color.parseColor("#2563EB")
    }
}
