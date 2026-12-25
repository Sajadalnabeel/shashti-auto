package dev.caraalink.web

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import dev.caraalink.R
import dev.caraalink.settings.Lang
import java.net.HttpURLConnection
import java.net.URL

/** What the car shows instead of a moving picture while driving: the song, big buttons and the songs before it. */
@SuppressLint("ViewConstructor")
class DriveScreen(
    context: Context,
    onPrevious: () -> Unit,
    onPlayPause: () -> Unit,
    onNext: () -> Unit,
    onVoice: () -> Unit,
    onOpenAa: () -> Unit,
    onResize: () -> Unit,
    /** Beside Android Auto: no picture, fewer and larger choices. */
    private val narrow: Boolean = false,
) : LinearLayout(context) {

    class Choice(val label: String, val onPick: () -> Unit)

    private val art = ImageView(context).apply {
        scaleType = ImageView.ScaleType.CENTER_CROP
        background = GradientDrawable().apply { setColor(Color.parseColor("#1F2C44")); cornerRadius = dp(18).toFloat() }
        clipToOutline = true
    }
    private val title = label(27f, Color.WHITE).apply { maxLines = 2 }
    private val note = label(16f, Color.parseColor("#8FA3C0")).apply { maxLines = 2 }
    private val player = LinearLayout(context)
    private val controls = LinearLayout(context)
    private val choices = LinearLayout(context).apply { orientation = VERTICAL }
    private var artId: String? = null
    private var playing = false
    private val playPause = button("", "#2563EB") {
        // Answers at once; the page confirms within a second.
        setPlaying(!playing)
        onPlayPause()
    }.apply { textSize = 20f }

    init {
        orientation = VERTICAL
        setBackgroundColor(Color.parseColor("#090D16"))
        if (narrow) setPadding(dp(8), dp(12), dp(8), dp(10)) else setPadding(dp(24), dp(20), dp(24), dp(16))
        // Swallows touches meant for the page underneath.
        isClickable = true
        setPlaying(false)
        addView(player.apply {
            addView(art, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 4f))
            addView(LinearLayout(context).apply {
                orientation = VERTICAL
                gravity = Gravity.CENTER
                if (!narrow) setPadding(dp(20), 0, dp(20), 0)
                addView(title)
                addView(note, wide().apply { topMargin = dp(6) })
                addView(controls.apply {
                    layoutDirection = View.LAYOUT_DIRECTION_LTR
                    addView(button("", "#1F2C44", onPrevious).apply { textSize = 20f; setIconText(context, R.drawable.ic_car_previous, R.string.car_previous) })
                    addView(playPause)
                    addView(button("", "#1F2C44", onNext).apply { textSize = 20f; setIconText(context, R.drawable.ic_car_next, R.string.car_next) })
                }, wide().apply { topMargin = dp(18) })
                addView(LinearLayout(context).apply {
                    addView(button("", "#1F2C44", onVoice).apply { textSize = if (narrow) 15f else 18f; setIconText(context, R.drawable.ic_car_mic, R.string.drive_voice) })
                    addView(button("", "#1F2C44", onResize).apply {
                        textSize = 18f
                        if (narrow) setIconText(context, R.drawable.ic_car_full, R.string.car_full) else setIconText(context, R.drawable.ic_car_half, R.string.web_beside)
                    })
                    addView(button("", "#1F2C44", onOpenAa).apply {
                        textSize = 18f
                        setIconText(context, R.drawable.ic_car_close, R.string.car_close)
                    })
                }, wide().apply { topMargin = dp(4) })
            }, LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 6f))
        }, LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        addView(choices, wide().apply { topMargin = dp(14) })
    }

    /** [others] are the songs played before this one, newest first. */
    fun showSong(videoId: String?, name: String, message: String, others: List<Choice>) {
        title.text = name
        note.text = message
        controls.visibility = View.VISIBLE
        // Sites without a picture of the song, such as radio, get the whole width for the buttons.
        art.visibility = if (videoId == null || narrow) View.GONE else View.VISIBLE
        share(player, choices)
        fill(others.take(if (narrow) 2 else 3), dp(66))
        if (videoId != artId) {
            artId = videoId
            art.setImageBitmap(null)
            if (videoId != null && !narrow) loadArt(videoId)
        }
    }

    /** Nothing is playing yet: big things to tap instead of an empty player. */
    fun showChoices(question: String, message: String, all: List<Choice>) {
        title.text = question
        note.text = message
        controls.visibility = View.GONE
        art.visibility = View.GONE
        share(choices, player)
        fill(all.take(6), null)
    }

    /** [big] takes the height the other leaves, so nothing is pushed off a short screen. */
    private fun share(big: View, small: View) {
        big.layoutParams = (big.layoutParams as LayoutParams).apply { height = 0; weight = 1f }
        small.layoutParams = (small.layoutParams as LayoutParams).apply { height = ViewGroup.LayoutParams.WRAP_CONTENT; weight = 0f }
    }

    /** Rows of two or three; a null [height] shares what there is. */
    private fun fill(all: List<Choice>, height: Int?) {
        choices.removeAllViews()
        for (row in all.chunked(if (narrow) 2 else 3)) choices.addView(LinearLayout(context).apply {
            for (choice in row) addView(button(choice.label, "#16233D", choice.onPick).apply {
                textSize = if (height == null) 21f else 16f
                maxLines = 2
                layoutParams.height = height ?: ViewGroup.LayoutParams.MATCH_PARENT
            })
        }, if (height == null) LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f) else wide())
    }

    /** The button says what a press will do. */
    fun setPlaying(now: Boolean) {
        if (now == playing && playPause.text.isNotEmpty()) return
        playing = now
        playPause.setIconText(context, if (now) R.drawable.ic_car_pause else R.drawable.ic_car_play, if (now) R.string.car_pause else R.string.car_play)
    }

    fun message(text: String) { note.text = text }

    /** The still picture YouTube shows in its own lists. */
    private fun loadArt(id: String) = Thread({
        val picture: Bitmap? = runCatching {
            val c = URL("https://i.ytimg.com/vi/$id/hqdefault.jpg").openConnection() as HttpURLConnection
            c.connectTimeout = 5000
            c.readTimeout = 5000
            try { c.inputStream.use(BitmapFactory::decodeStream) } finally { c.disconnect() }
        }.getOrNull()
        post { if (artId == id) art.setImageBitmap(picture) }
    }, "DriveArt").start()

    private fun label(size: Float, color: Int) = TextView(context).apply {
        textSize = size
        setTextColor(color)
        typeface = Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        ellipsize = TextUtils.TruncateAt.END
        layoutParams = wide()
    }

    private fun button(text: String, color: String, onClick: () -> Unit) = label(30f, Color.WHITE).apply {
        this.text = text
        maxLines = 1
        setPadding(dp(12), 0, dp(12), 0)
        background = GradientDrawable().apply { setColor(Color.parseColor(color)); cornerRadius = dp(18).toFloat() }
        layoutParams = LayoutParams(0, dp(66), 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
        setOnClickListener { onClick() }
    }

    private fun wide() = LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
