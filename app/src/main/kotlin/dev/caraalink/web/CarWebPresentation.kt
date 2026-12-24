package dev.caraalink.web

import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.Lang
import android.Manifest
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.webkit.CookieManager
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.TextView
import dev.caraalink.R

/** Web pages on the car screen. While the car moves the picture is covered and only the sound goes on. */
class CarWebPresentation(
    context: Context,
    display: Display,
    private val startUrl: String,
    private val onUrl: (String) -> Unit,
    private val onOpenAa: () -> Unit,
) : Presentation(context, display) {

    private lateinit var web: WebView
    private lateinit var cover: View
    private lateinit var coverText: TextView
    private lateinit var keyboard: CarKeyboard
    private lateinit var root: FrameLayout
    private val guard = ParkGuard()
    private var fullscreen: View? = null
    private var fullscreenDone: WebChromeClient.CustomViewCallback? = null
    private var listening = false

    private val locations = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            if (location.hasSpeed()) { guard.onSpeed(location.speed); applyGuard() }
        }
        // Not defaulted before Android 11, where a missing one crashes.
        override fun onProviderEnabled(provider: String) = applyGuard()
        override fun onProviderDisabled(provider: String) = applyGuard()
        @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        web = WebView(context).apply {
            setBackgroundColor(Color.BLACK)
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.allowFileAccess = false
            settings.allowContentAccess = false
            // The music buttons on the cover start playback from outside the page.
            settings.mediaPlaybackRequiresUserGesture = false
            setOnTouchListener { _, ev ->
                // Pages move the focus a moment after the tap; some open a search box first.
                if (ev.actionMasked == android.view.MotionEvent.ACTION_UP) for (wait in longArrayOf(300, 900)) postDelayed({ showKeyboardIfEditing() }, wait)
                false
            }
            webViewClient = object : WebViewClient() {
                // Only https pages: "open in app" links would leave the car screen for the phone.
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) = request.url.scheme != "https"
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = onUrl(url)
                override fun onPageFinished(view: WebView, url: String) { CookieManager.getInstance().flush(); applyGuard() }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { onOpenAa(); return true }
            }
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (fullscreen != null) { callback.onCustomViewHidden(); return }
                    fullscreen = view
                    fullscreenDone = callback
                    root.addView(view, root.indexOfChild(cover), fill())
                }
                override fun onHideCustomView() {
                    fullscreen?.let(root::removeView)
                    fullscreen = null
                    fullscreenDone = null
                }
            }
        }
        keyboard = CarKeyboard(
            context,
            CarKeyboard.languages(Lang.current(context), AppSettings.kurdishKeyboard(context)),
            onText = { queue.type(it); typed.append(it); typedChanged() },
            onBackspace = {
                queue.backspace()
                if (typed.isNotEmpty()) typed.setLength(typed.offsetByCodePoints(typed.length, -1))
                typedChanged()
            },
            onEnter = {
                // Whatever is still waiting goes first, in the same step.
                run(queue.take() + ";" + PageScripts.ENTER)
                setKeyboard(false)
            },
            onHide = { setKeyboard(false) },
        ).apply { visibility = View.GONE }
        coverText = TextView(context).apply {
            textSize = 24f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        cover = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.parseColor("#090D16"))
            isClickable = true
            addView(coverText)
            addView(LinearLayout(context).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(28), 0, 0)
                addView(big("⏯", "#2563EB") { run(PageScripts.PLAY_PAUSE) })
                addView(big("⏭", "#1F2C44") { run(PageScripts.NEXT) })
                addView(big("Android Auto", "#1F2C44") { onOpenAa() })
            })
        }
        root = FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            addView(LinearLayout(context).apply {
                orientation = LinearLayout.VERTICAL
                addView(bar())
                addView(web, LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
                addView(keyboard)
            }, fill())
            addView(cover, fill())
        }
        setContentView(root)
        applyGuard()
        web.loadUrl(startUrl)
    }

    override fun onStart() {
        super.onStart()
        if (listening || !hasLocation()) return
        runCatching {
            context.getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locations, Looper.getMainLooper())
            listening = true
        }
        applyGuard()
    }

    override fun onStop() {
        if (listening) context.getSystemService(LocationManager::class.java).removeUpdates(locations)
        listening = false
        fullscreenDone?.onCustomViewHidden()
        web.stopLoading()
        (web.parent as? ViewGroup)?.removeView(web)
        web.destroy()
        super.onStop()
    }

    private fun showKeyboardIfEditing() {
        if (guard.moving || !isShowing) return
        web.evaluateJavascript(PageScripts.EDITING) { kind ->
            password = kind == "2"
            setKeyboard(kind == "1" || kind == "2")
        }
    }

    private fun setKeyboard(show: Boolean) {
        val target = if (show) View.VISIBLE else View.GONE
        if (keyboard.visibility == target) return
        keyboard.visibility = target
        typed.setLength(0)
        keyboard.showTyped("")
        // The page just got shorter; bring the field back into view.
        if (show) web.postDelayed({ if (isShowing) run(PageScripts.REVEAL) }, 200)
    }

    private val queue = TypingQueue()
    private val typed = StringBuilder()
    private var password = false
    private var sending = false

    private fun typedChanged() {
        keyboard.showTyped(if (password) "•".repeat(typed.length) else typed)
        send()
    }

    /** One update in the page at a time, then a short pause; letters pressed meanwhile go together in the next one. */
    private fun send() {
        if (sending || queue.isEmpty || !isShowing) return
        sending = true
        web.evaluateJavascript(queue.take()) {
            web.postDelayed({ sending = false; send() }, 90)
        }
    }

    private fun run(script: String) = web.evaluateJavascript(script, null)

    fun load(url: String) = web.loadUrl(url)

    /** The car screen has no keyboard, so the phone types into the field that was tapped on it. */
    fun type(text: String) = run(PageScripts.insert(text))

    private fun hasLocation() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Without GPS there is no telling whether the car moves, so the picture is covered then too. The sound is never touched. */
    private fun applyGuard() {
        val gps = hasLocation() && context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
        val covered = !gps || guard.moving
        coverText.text = Lang.text(context, if (gps) R.string.web_moving else R.string.web_needs_gps)
        cover.visibility = if (covered) View.VISIBLE else View.GONE
        if (covered) setKeyboard(false)
    }

    private fun big(label: String, color: String, onClick: () -> Unit) = chip(label, color, onClick).apply {
        textSize = 26f
        setPadding(dp(30), dp(16), dp(30), dp(16))
    }

    private fun bar() = HorizontalScrollView(context).apply {
        setBackgroundColor(Color.parseColor("#111827"))
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(chip("Android Auto", "#2563EB") { onOpenAa() })
            addView(chip("⌨", "#1F2C44") { setKeyboard(keyboard.visibility != View.VISIBLE) })
            addView(chip(Lang.text(context, R.string.web_back), "#1F2C44") { if (web.canGoBack()) web.goBack() })
            for (site in CarWeb.Site.values()) addView(chip(site.label, "#172338") { web.loadUrl(site.url) })
        })
    }

    private fun chip(label: String, color: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        textSize = 15f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(14), dp(8), dp(14), dp(8))
        background = GradientDrawable().apply { setColor(Color.parseColor(color)); cornerRadius = dp(18).toFloat() }
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { marginEnd = dp(8) }
        setOnClickListener { onClick() }
    }

    private fun fill() = FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)

    private fun dp(v: Int) = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics).toInt()
}
