package dev.caraalink.web

import dev.caraalink.settings.AppSettings
import dev.caraalink.settings.Lang
import android.Manifest
import android.annotation.SuppressLint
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

/**
 * Web pages on the car screen, over all of it or beside Android Auto. While the car moves the picture is covered
 * and only the sound goes on. Keeps its page and song while it is resized or moved to another window; [close] ends it.
 */
@SuppressLint("ViewConstructor")
class WebPanel(
    context: Context,
    startUrl: String,
    /** Beside Android Auto rather than over the whole screen. */
    beside: Boolean,
    private val onUrl: (String) -> Unit,
    /** Away with the page, back to Android Auto alone. */
    private val onOpenAa: () -> Unit,
    /** From beside to the whole screen, or the other way round. */
    private val onResize: () -> Unit,
    private val onKeyboard: (shown: Boolean) -> Unit = {},
    /** The edge towards Android Auto is dragged: how far, and whether the finger is up. */
    private val onEdge: (dx: Float, dy: Float, done: Boolean) -> Unit = { _, _, _ -> },
) : FrameLayout(context) {

    var beside = beside
        set(value) {
            if (field == value) return
            field = value
            column.removeViewAt(0)
            column.addView(bar(), 0)
            // The driving screen is laid out for one of the two widths.
            val old = cover
            cover = driveScreen().apply { visibility = old.visibility }
            addView(cover, indexOfChild(old))
            removeView(old)
            if (cover.visibility == View.VISIBLE) { showSong(); cover.setPlaying(watch.playing) }
            sizeChip.visibility = View.GONE
            showGrip()
        }

    /** Android Auto above this page, on upright screens, rather than on its left. */
    var below = false
        set(value) { field = value; showGrip() }

    private var isShowing = false
    private var closed = false
    private var playingWhenMoved = false
    private val column = LinearLayout(context)
    private val web = WebView(context)
    private lateinit var cover: DriveScreen
    private lateinit var keyboard: CarKeyboard
    private lateinit var history: android.widget.ScrollView
    private val root: FrameLayout get() = this
    private val guard = ParkGuard()
    private var fullscreen: View? = null
    private var fullscreenDone: WebChromeClient.CustomViewCallback? = null
    private var listening = false

    private val locations = object : LocationListener {
        override fun onLocationChanged(location: Location) {
            guard.onFix(location.elapsedRealtimeNanos / 1_000_000, location.latitude, location.longitude,
                if (location.hasSpeed()) location.speed else null)
            applyGuard()
        }
        // Not defaulted before Android 11, where a missing one crashes.
        override fun onProviderEnabled(provider: String) = applyGuard()
        override fun onProviderDisabled(provider: String) = applyGuard()
        @Deprecated("Deprecated in Java") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
    }

    private val watch = SongWatch()
    private val wheelNote = android.widget.TextView(context).apply {
        textSize = 19f
        setTextColor(Color.WHITE)
        setPadding(dp(18), dp(8), dp(18), dp(8))
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.parseColor("#2563EB")); cornerRadius = dp(20).toFloat() }
        visibility = View.GONE
    }
    /** A video that fills the panel hides the bar, so its size button comes up at a touch. */
    private val sizeChip = TextView(context).apply {
        textSize = 18f
        setTextColor(Color.WHITE)
        typeface = Typeface.DEFAULT_BOLD
        setPadding(dp(18), dp(12), dp(18), dp(12))
        background = GradientDrawable().apply { setColor(Color.parseColor("#2563EB")); cornerRadius = dp(24).toFloat() }
        visibility = View.GONE
        setOnClickListener { visibility = View.GONE; onResize() }
    }
    /** The room for a finger, across the edge and along it; the bar that is seen is slimmer. */
    val gripAcross get() = dp(64)
    val gripAlong get() = dp(150)
    /** While typing the page has the whole screen, so there is no edge. */
    var gripHidden = false
        set(value) { if (field != value) { field = value; showGrip() } }
    private val gripBar = TextView(context).apply {
        gravity = android.view.Gravity.CENTER
        setTextColor(Color.parseColor("#0B1220"))
        typeface = Typeface.DEFAULT_BOLD
        textSize = 15f
        includeFontPadding = false
    }

    /** The bar on the edge towards Android Auto, to drag it. The car display puts it over both sides of the edge. */
    @SuppressLint("ClickableViewAccessibility")
    val grip = FrameLayout(context).apply {
        visibility = View.GONE
        addView(gripBar)
        var fromX = 0f
        var fromY = 0f
        setOnTouchListener { _, ev ->
            // Measured on the screen, as this very view moves along with the edge.
            when (ev.actionMasked) {
                android.view.MotionEvent.ACTION_DOWN -> { fromX = ev.rawX; fromY = ev.rawY; paintGrip(held = true) }
                android.view.MotionEvent.ACTION_MOVE -> { onEdge(ev.rawX - fromX, ev.rawY - fromY, false); fromX = ev.rawX; fromY = ev.rawY }
                android.view.MotionEvent.ACTION_UP, android.view.MotionEvent.ACTION_CANCEL -> { onEdge(0f, 0f, true); paintGrip(held = false) }
            }
            true
        }
    }

    private fun paintGrip(held: Boolean) {
        gripBar.background = GradientDrawable().apply {
            setColor(Color.parseColor(if (held) "#FFFFFF" else "#7CB8FF"))
            setStroke(dp(2), Color.parseColor("#0B1220"))
            cornerRadius = dp(13).toFloat()
        }
    }

    private fun showGrip() {
        // Not while driving: the music buttons are there, and arranging the screen can wait.
        grip.visibility = if (beside && !gripHidden && cover.visibility != View.VISIBLE) View.VISIBLE else View.GONE
        gripBar.text = if (below) "\u25B2 \u25BC" else "\u25C0\n\u25B6"
        gripBar.layoutParams = if (below) LayoutParams(dp(110), dp(26), android.view.Gravity.CENTER) else LayoutParams(dp(26), dp(110), android.view.Gravity.CENTER)
        paintGrip(held = false)
    }
    private val hideSize = Runnable { sizeChip.visibility = View.GONE }

    override fun dispatchTouchEvent(ev: android.view.MotionEvent): Boolean {
        if (ev.actionMasked == android.view.MotionEvent.ACTION_DOWN && fullscreen != null) {
            if (beside) sizeChip.setIconText(context, R.drawable.ic_car_full, R.string.car_full)
            else sizeChip.setIconText(context, R.drawable.ic_car_half, R.string.web_beside)
            sizeChip.visibility = View.VISIBLE
            sizeChip.removeCallbacks(hideSize)
            sizeChip.postDelayed(hideSize, 4000)
        }
        return super.dispatchTouchEvent(ev)
    }
    private val hideWheel = Runnable { wheelNote.visibility = View.GONE }
    private val wheel = object : WheelControls.Player {
        override fun play() = this@WebPanel.play()
        override fun pause() = this@WebPanel.pause()
        override fun toggle() = togglePlay()
        override val hasSong get() = watch.playing || WebHistory.videoId(web.url) != null
        override fun onWheel(keyCode: Int) = showWheel(keyCode)
        override fun next() = playNext()
        override fun previous() = playPrevious()
    }
    /** Songs in the order they were opened, the current one last; starts with what was watched on earlier drives. */
    private val played = WebHistory.videos(context).map { it.id }.asReversed().toMutableList()
    /** Changes whenever a play that is still waiting is no longer wanted. */
    private var playOrder = 0
    private val queue = TypingQueue()
    private val typed = StringBuilder()
    private var password = false
    private var sending = false

    @SuppressLint("SetJavaScriptEnabled", "ClickableViewAccessibility")
    private fun build() {
        web.apply {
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
                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) = visited(url)
                override fun onPageFinished(view: WebView, url: String) { CookieManager.getInstance().flush(); applyGuard(); run(PageScripts.drawVideo(cover.visibility != View.VISIBLE)) }
                override fun onRenderProcessGone(view: WebView, detail: RenderProcessGoneDetail): Boolean { onOpenAa(); return true }
            }
            webChromeClient = object : WebChromeClient() {
                /** Voice search on Google's own sites; every other page and every other device stays refused. */
                override fun onPermissionRequest(request: android.webkit.PermissionRequest) {
                    val mic = android.webkit.PermissionRequest.RESOURCE_AUDIO_CAPTURE
                    val allowed = CarWeb.mayUseMicrophone(request.origin.scheme, request.origin.host) && mic in request.resources &&
                        context.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
                    if (allowed) request.grant(arrayOf(mic)) else request.deny()
                }
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    if (fullscreen != null) { callback.onCustomViewHidden(); return }
                    fullscreen = view
                    fullscreenDone = callback
                    fullAgainUntil = 0
                    web.evaluateJavascript(PageScripts.FULL_SCREEN_ID) { id -> fullId = id?.trim('"').orEmpty().takeIf { Regex("[\\w-]+").matches(it) } ?: fullId }
                    root.addView(view, root.indexOfChild(sizeChip), fill())
                }
                override fun onHideCustomView() {
                    fullscreen?.let(root::removeView)
                    fullscreen = null
                    fullscreenDone = null
                    sizeChip.visibility = View.GONE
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
            onVoice = { language ->
                pause()
                keyboard.showTyped(Lang.text(context, R.string.web_voice_listening))
                voice.start(language)
            },
        ).apply { visibility = View.GONE }
        history = android.widget.ScrollView(context).apply {
            setBackgroundColor(Color.parseColor("#090D16"))
            visibility = View.GONE
        }
        cover = driveScreen()
        setBackgroundColor(Color.BLACK)
        column.apply {
            orientation = LinearLayout.VERTICAL
            addView(bar())
            addView(FrameLayout(context).apply { addView(web, fill()); addView(history, fill()) },
                LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
            addView(keyboard)
        }
        addView(column, fill())
        addView(sizeChip, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.LEFT or android.view.Gravity.CENTER_VERTICAL).apply { leftMargin = dp(34) })
        addView(cover, fill())
        showGrip()
        addView(wheelNote, LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT, android.view.Gravity.TOP or android.view.Gravity.CENTER_HORIZONTAL).apply { topMargin = dp(10) })
        applyGuard()
    }

    private fun driveScreen() = DriveScreen(
            context,
            onPrevious = ::playPrevious,
            onPlayPause = ::togglePlay,
            onNext = ::playNext,
            onVoice = {
                pause()
                cover.message(Lang.text(context, R.string.web_voice_listening))
                voice.start(if (Lang.current(context) == Lang.ENGLISH) "en-US" else "ar-IQ")
            },
            onOpenAa = onOpenAa,
            onResize = onResize,
            narrow = beside,
        )

    private val tick = object : Runnable {
        override fun run() {
            guard.onTick(android.os.SystemClock.elapsedRealtime())
            applyGuard()
            followSong()
            root.postDelayed(this, 1000)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (closed) return
        if (isShowing) {
            // The page takes the moment without a window for being hidden and may pause.
            if (playingWhenMoved) { playOrder++; playSoonAfter(200, 700, 1500) }
            return
        }
        isShowing = true
        WheelControls.attach(context, wheel)
        root.postDelayed(tick, 1000)
        if (listening || !hasLocation()) return
        runCatching {
            context.getSystemService(LocationManager::class.java)
                .requestLocationUpdates(LocationManager.GPS_PROVIDER, 1000L, 0f, locations, Looper.getMainLooper())
            listening = true
        }
        applyGuard()
    }

    override fun onDetachedFromWindow() {
        playingWhenMoved = watch.playing
        super.onDetachedFromWindow()
    }

    /** Once, after taking it off the screen for good. */
    fun close() {
        if (closed) return
        closed = true
        isShowing = false
        if (listening) context.getSystemService(LocationManager::class.java).removeUpdates(locations)
        listening = false
        fullscreenDone?.onCustomViewHidden()
        root.removeCallbacks(tick)
        voice.stop()
        WheelControls.detach(wheel)
        // The car is often unplugged seconds later, before the browser would save on its own.
        CookieManager.getInstance().flush()
        web.stopLoading()
        web.destroy()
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
        if (!show) voice.stop()
        onKeyboard(show)
        typed.setLength(0)
        keyboard.showTyped("")
        // The page just got shorter; bring the field back into view.
        if (show) web.postDelayed({ if (isShowing) run(PageScripts.REVEAL) }, 200)
    }

    private val voice by lazy {
        VoiceTyping(
            context,
            onPartial = { if (isShowing) voiceNote(it) },
            onResult = {
                if (!isShowing) Unit
                else if (cover.visibility == View.VISIBLE) playSpoken(it)
                else { queue.type(it); typed.append(it); typedChanged() }
            },
            onFailed = { if (isShowing) voiceNote(Lang.text(context, R.string.web_voice_failed)) },
        )
    }

    private fun voiceNote(text: String) = if (cover.visibility == View.VISIBLE) cover.message(text) else keyboard.showTyped(text)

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

    fun load(url: String) {
        history.visibility = View.GONE
        wanted = WebHistory.videoId(url)
        web.loadUrl(url)
    }

    private fun visited(url: String) {
        onUrl(url)
        WebHistory.setLastUrl(context, url)
        CookieManager.getInstance().flush()
        if (cover.visibility == View.VISIBLE) showSong()
        val id = WebHistory.videoId(url) ?: return
        if (id == wanted) playSoonAfter(300, 1000, 1800)
        if (played.lastOrNull() != id) played += id
        // YouTube swaps the page's title a moment after its address.
        web.postDelayed({
            if (!isShowing || WebHistory.videoId(web.url) != id) return@postDelayed
            val title = pageTitle()
            if (title.isNotEmpty() && title != "YouTube") WebHistory.add(context, WebHistory.Video(id, title))
            if (cover.visibility == View.VISIBLE) showSong()
        }, 3000)
    }

    private fun toggleHistory() {
        if (history.visibility == View.VISIBLE) { history.visibility = View.GONE; return }
        setKeyboard(false)
        val videos = WebHistory.videos(context)
        history.removeAllViews()
        history.addView(LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(8), dp(16), dp(8))
            if (videos.isEmpty()) addView(row(Lang.text(context, R.string.web_history_empty), "#090D16") {})
            for (video in videos) addView(row(video.title, "#1F2C44") { load(video.url) })
            if (videos.isNotEmpty()) addView(row(Lang.text(context, R.string.web_history_clear), "#090D16") {
                WebHistory.clear(context)
                history.visibility = View.GONE
            })
        })
        history.scrollTo(0, 0)
        history.visibility = View.VISIBLE
    }

    private fun row(label: String, color: String, onClick: () -> Unit) = chip(label, color, onClick).apply {
        textSize = 19f
        maxLines = 1
        ellipsize = android.text.TextUtils.TruncateAt.END
        setPadding(dp(18), dp(13), dp(18), dp(13))
        layoutParams = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT).apply { bottomMargin = dp(8) }
    }

    /** The car screen has no keyboard, so the phone types into the field that was tapped on it. */
    fun type(text: String) = run(PageScripts.insert(text))

    private fun hasLocation() = context.checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    /** Without GPS there is no telling whether the car moves, so the picture is covered then too. The sound is never touched. */
    private fun applyGuard() {
        val gps = hasLocation() && context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
        val covered = !gps || guard.moving
        val was = cover.visibility == View.VISIBLE
        cover.visibility = if (covered) View.VISIBLE else View.GONE
        if (covered != was) { run(PageScripts.drawVideo(!covered)); showGrip() }
        if (covered && !was) { setKeyboard(false); showSong(); followSong() }
        if (!covered && was) voice.stop()
    }

    /** Puts the current page on the driving screen: the song, or things to play when none is open. */
    private fun showSong() {
        val id = WebHistory.videoId(web.url)
        val videos = WebHistory.videos(context)
        val gps = hasLocation() && context.getSystemService(LocationManager::class.java).isProviderEnabled(LocationManager.GPS_PROVIDER)
        val note = Lang.text(context, if (gps) R.string.web_moving else R.string.web_needs_gps)
        val recent = videos.filter { it.id != id }.map { video -> DriveScreen.Choice(video.title) { load(video.url); playSoon() } }
        if (id == null && (CarWeb.isYouTube(web.url) || web.url == null)) {
            val ideas = Lang.wrap(context).resources.getStringArray(R.array.drive_ideas).map { words -> DriveScreen.Choice(words) { playSpoken(words) } }
            cover.showChoices(Lang.text(context, R.string.drive_choose), note, recent.take(3) + ideas)
        } else {
            cover.showSong(id, videos.firstOrNull { it.id == id }?.title ?: pageTitle(), note, recent)
        }
    }

    private fun followSong() = web.evaluateJavascript(PageScripts.STATE_AND_TIME) { answer ->
        if (!isShowing) return@evaluateJavascript
        val parts = answer?.trim('"').orEmpty().split('|')
        val state = parts[0]
        val over = watch.onState(state)
        val id = WebHistory.videoId(web.url)
        // While the next song loads, the one before may still be heard.
        if (state == "playing" && (wanted == null || wanted == id)) {
            playOrder++
            wanted = null
            if (fullAgainUntil > android.os.SystemClock.elapsedRealtime() && fullscreen == null) fullScreen()
        }
        cover.setPlaying(watch.playing)
        val now = android.os.SystemClock.elapsedRealtime()
        if (watch.playing) playingAt = now
        // A car may let go of a player that says it stopped, so a song that is only loading still counts as playing.
        val goingOn = watch.playing || (playingAt > pausedAt + 1000 && now - playingAt < 15_000)
        WheelControls.update(goingOn, pageTitle(), (parts.getOrNull(1)?.toLongOrNull() ?: 0) * 1000, (parts.getOrNull(2)?.toLongOrNull() ?: 0) * 1000)
        // With the picture showing, YouTube's own autoplay switch decides.
        if (over && cover.visibility == View.VISIBLE && WebHistory.videoId(web.url) != null) playNext()
    }

    private var playingAt = 0L
    private var pausedAt = 0L

    private fun togglePlay() = if (watch.playing) pause() else play()

    /** Says on the car screen that a wheel button arrived, so it is plain whether the car sends them. */
    private fun showWheel(keyCode: Int) {
        val word = when (keyCode) {
            android.view.KeyEvent.KEYCODE_MEDIA_NEXT -> R.string.car_next
            android.view.KeyEvent.KEYCODE_MEDIA_PREVIOUS -> R.string.car_previous
            android.view.KeyEvent.KEYCODE_MEDIA_PLAY -> R.string.car_play
            android.view.KeyEvent.KEYCODE_MEDIA_PAUSE -> R.string.car_pause
            else -> if (watch.playing) R.string.car_pause else R.string.car_play
        }
        showNote(Lang.text(context, word), 2000)
    }

    private fun showNote(words: String, forMs: Long) {
        wheelNote.text = Lang.text(context, R.string.car_wheel) + ": " + words
        wheelNote.visibility = View.VISIBLE
        wheelNote.removeCallbacks(hideWheel)
        wheelNote.postDelayed(hideWheel, forMs)
    }

    private fun pause() {
        playOrder++
        pausedAt = android.os.SystemClock.elapsedRealtime()
        run(PageScripts.PAUSE)
    }

    private fun play() {
        if (watch.ended) { playNext(); return }
        val order = ++playOrder
        run(PageScripts.PLAY)
        // Seeing it play changes the order; still the same means the player is stuck, and a fresh page helps.
        web.postDelayed({
            if (isShowing && order == playOrder && !watch.playing && WebHistory.videoId(web.url) != null) { web.reload(); playSoon() }
        }, 4000)
    }

    private fun pageTitle() = web.title.orEmpty().removeSuffix(" - YouTube").trim()

    private fun playNext() {
        val id = WebHistory.videoId(web.url)
        if (id == null) { run(PageScripts.SKIP_TO_END); return }
        val heard = played.takeLast(30) + id
        openFirstVideo(heard, tries = 4) {
            // No suggestions on the page: look for more like this one.
            load(CarWeb.searchFor(pageTitle()))
            web.postDelayed({ openFirstVideo(heard, tries = 12) {} }, 1500)
        }
    }

    private fun playPrevious() {
        val id = WebHistory.videoId(web.url)
        while (played.isNotEmpty() && played.last() == id) played.removeAt(played.lastIndex)
        val earlier = played.lastOrNull()
        val youTube = android.net.Uri.parse(web.url.orEmpty()).host.orEmpty().endsWith("youtube.com")
        if (youTube && earlier != null) { skipTo(earlier); return }
        if (!web.canGoBack()) return
        web.goBack()
        playSoon()
    }

    /** Results load a while after the page, so look a few times. */
    private fun openFirstVideo(except: List<String>, tries: Int, otherwise: () -> Unit) {
        if (!isShowing) return
        web.evaluateJavascript(PageScripts.firstVideo(except)) { answer ->
            val id = answer?.trim('"').orEmpty()
            when {
                WebHistory.videoId("https://m.youtube.com/watch?v=$id") != null -> skipTo(id)
                tries > 1 -> web.postDelayed({ openFirstVideo(except, tries - 1, otherwise) }, 800)
                else -> otherwise()
            }
        }
    }

    private fun playSoon() {
        playOrder++
        playSoonAfter(2500, 5000, 9000)
    }

    private fun playSoonAfter(vararg waits: Long) {
        val order = playOrder
        for (wait in waits) web.postDelayed({ if (isShowing && order == playOrder) run(PageScripts.PLAY) }, wait)
    }

    /** The video being changed to, until it is heard. */
    private var wanted: String? = null
    private var fullId = ""
    /** A new page always leaves the full screen; until then it is put back. */
    private var fullAgainUntil = 0L

    /**
     * To another video without a gap where possible: inside the player when only the player or the driving screen
     * is seen, as the page around it would still tell of the video before.
     */
    private fun skipTo(id: String) {
        val url = WebHistory.Video(id, "").url
        val full = fullscreen != null || fullAgainUntil > android.os.SystemClock.elapsedRealtime()
        fun wholePage() {
            if (full) fullAgainUntil = android.os.SystemClock.elapsedRealtime() + 20_000
            load(url)
            playSoon()
        }
        if (!full && cover.visibility != View.VISIBLE) { wholePage(); return }
        wanted = id
        val order = ++playOrder
        web.evaluateJavascript(PageScripts.switchTo(id)) { done ->
            if (!isShowing || order != playOrder) return@evaluateJavascript
            if (done != "true") { wholePage(); return@evaluateJavascript }
            for (wait in longArrayOf(500, 1200, 2000)) web.postDelayed({ if (isShowing) followSong() }, wait)
            playSoonAfter(1500, 3000)
            web.postDelayed({ if (isShowing && order == playOrder && wanted == id) wholePage() }, 6000)
        }
    }

    /** Browsers only allow the full screen as the answer to a touch, so give the player one. */
    private fun fullScreen() {
        fullAgainUntil = 0
        web.evaluateJavascript(PageScripts.fullScreenOnTouch(fullId)) { ready ->
            if (!isShowing || ready != "true") return@evaluateJavascript
            val at = android.os.SystemClock.uptimeMillis()
            fun touch(action: Int) = android.view.MotionEvent.obtain(at, android.os.SystemClock.uptimeMillis(), action, web.width / 2f, web.height / 4f, 0).let {
                it.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                web.onTouchEvent(it)
                it.recycle()
            }
            touch(android.view.MotionEvent.ACTION_DOWN)
            web.postDelayed({ if (isShowing) touch(android.view.MotionEvent.ACTION_UP) }, 60)
        }
    }

    /** Asked for by voice on the driving screen: search, then play the first result. */
    private fun playSpoken(words: String) {
        cover.message(words)
        load(CarWeb.searchFor(words))
        web.postDelayed({ openFirstVideo(emptyList(), tries = 12) { cover.message(Lang.text(context, R.string.drive_not_found)) } }, 1500)
    }

    private fun bar() = HorizontalScrollView(context).apply {
        setBackgroundColor(Color.parseColor("#111827"))
        isHorizontalScrollBarEnabled = false
        addView(LinearLayout(context).apply {
            setPadding(dp(8), dp(4), dp(8), dp(4))
            addView(chip("", "#2563EB") { onResize() }.apply {
                if (beside) setIconText(context, R.drawable.ic_car_full, R.string.car_full) else setIconText(context, R.drawable.ic_car_half, R.string.web_beside)
            })
            addView(chip("", "#1F2C44") { onOpenAa() }.apply { setIconText(context, R.drawable.ic_car_close, R.string.car_close) })
            addView(chip("", "#1F2C44") { setKeyboard(keyboard.visibility != View.VISIBLE) }
                .apply { setIconText(context, R.drawable.ic_car_keyboard, R.string.car_keyboard) })
            addView(chip(Lang.text(context, R.string.web_back), "#1F2C44") {
                if (history.visibility == View.VISIBLE) history.visibility = View.GONE else if (web.canGoBack()) web.goBack()
            })
            addView(chip(Lang.text(context, R.string.web_history), "#1F2C44") { toggleHistory() })
            for (site in CarWeb.Site.values()) addView(chip(site.label, "#172338") { load(site.url) })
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

    // Last, so everything above is ready.
    init {
        build()
        web.loadUrl(startUrl)
    }
}
