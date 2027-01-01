package dev.caraalink.video

import dev.caraalink.web.WebPanel
import dev.caraalink.web.CarWeb
import android.widget.FrameLayout
import android.view.ViewGroup
import android.view.Gravity
import android.app.Presentation
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Display
import dev.caraalink.diagnostics.DiagnosticLogger
import android.view.MotionEvent
import android.view.Surface
import android.view.WindowManager

/**
 * Owns what the car sees. One private virtual display (never seen by DeX)
 * renders into the encoder's surface and shows Android Auto or a status screen.
 * All work happens on the main thread.
 */
class CarDisplay(
    private val context: Context,
    private val onOpenAa: () -> Unit,
    private val onOpenWeb: () -> Unit,
) {
    enum class Mode { STATUS, AA }

    private val main = Handler(Looper.getMainLooper())
    private val logger = DiagnosticLogger(context, "car-display")
    private var carDisplay: VirtualDisplay? = null
    private var presentation: Presentation? = null
    @Volatile var mode = Mode.STATUS
        private set
    /** Last status screen shown; stays put while Android Auto is on screen. */
    @Volatile var screen = CarScreen.STARTING
        private set
    private var touchDownAt = 0L
    private val fingers = TouchAssembler()

    /** Point the car display at a (new) encoder surface of [w]x[h]. */
    fun attach(surface: Surface, w: Int, h: Int) = main.post {
        if (w != width || h != height) {
            width = w
            height = h
            val share = dev.caraalink.settings.AppSettings.pageShare(context)
            besideSize = ((if (upright) h * UPRIGHT_PAGE_SHARE else w * (1 - MAP_SHARE))).toInt()
            if (share != null) besideSize = (share * (if (upright) h else w)).toInt()
        }
        val dpi = (minOf(w, h) / 720f * 213).toInt().coerceIn(120, 320)
        val existing = carDisplay
        if (existing == null) {
            val dm = context.getSystemService(DisplayManager::class.java)
            carDisplay = dm.createVirtualDisplay("CarAALink", w, h, dpi, surface, 0)
            if (carDisplay == null) logger.log("createVirtualDisplay returned null -- the car gets no picture")
        } else {
            existing.resize(w, h, dpi)
            existing.surface = surface
        }
        showCurrent()
    }

    fun showStatus(screen: CarScreen) = main.post {
        this.screen = screen
        mode = Mode.STATUS
        showCurrent()
    }

    /**
     * Shows a live Android Auto session at [videoWidth]x[videoHeight] (the
     * resolution actually negotiated with the phone -- see
     * AaServiceDiscovery.configFromSettings()). [onSurface]/[onTouch] wire
     * the decoder and touch forwarding; the caller (CarSession) owns the
     * actual AaSessionProbe/AaVideoDecoder/AaAudioPlayer.
     */
    fun showAa(
        videoWidth: Int,
        videoHeight: Int,
        widthMargin: Int = 0,
        heightMargin: Int = 0,
        onSurface: (Surface?) -> Unit,
        onTouch: (pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit,
        startOnAppList: Boolean = false,
    ) = main.post {
        this.startOnAppList = startOnAppList
        aaVideoSize = videoWidth to videoHeight
        aaMargin = widthMargin to heightMargin
        aaOnSurface = onSurface
        aaOnTouch = onTouch
        mode = Mode.AA
        showCurrent()
    }

    // --- the web page ---

    /**
     * One page above whatever is on screen, on all of it or on the right. It outlives the screens below, so changing
     * its size, or Android Auto starting again, never starts the song over.
     */
    private var web: WebPanel? = null
    private var typing = false
    private var width = 0
    private var height = 0
    /** Android Auto above the page instead of beside it. */
    private val upright get() = height > width
    /** The page's width, or its height on upright screens. */
    private var besideSize = 0

    fun openWeb(url: String?, beside: Boolean) {
        val open = web
        if (open != null) { if (url != null) open.load(url); return }
        val display = carDisplay?.display ?: return
        web = WebPanel(
            context.createDisplayContext(display), url ?: CarWeb.lastUrl, beside,
            onUrl = { if (CarWeb.isYouTube(it)) CarWeb.lastUrl = it },
            onOpenAa = {
                removeWeb()
                if (mode == Mode.STATUS && screen == CarScreen.CLOSED) onOpenAa()
            },
            onResize = ::resizeWeb,
            // Keys need the room; the map is back as soon as the typing is done.
            onKeyboard = { shown -> typing = shown; sizeWeb() },
            onEdge = ::dragEdge,
        ).also { it.below = upright }
        presentation?.let(::placeWeb)
        (presentation as? AaCarPresentation)?.onWebOpened()
    }

    private fun resizeWeb() {
        val page = web ?: return
        page.beside = !page.beside
        sizeWeb()
        if (!page.beside) return
        val auto = presentation as? AaCarPresentation
        if (auto != null) auto.onWebOpened() else if (screen == CarScreen.CLOSED) onOpenAa()
    }

    /** Main thread. */
    fun removeWeb() {
        val page = web ?: return
        web = null
        typing = false
        takeOff(page)
        page.close()
        sizeWeb()
    }

    private fun placeWeb(on: Presentation) {
        web?.let {
            takeOff(it)
            val content = on.findViewById<FrameLayout>(android.R.id.content)
            content.addView(it, webLayout())
            content.addView(it.grip, gripLayout(it))
        }
        makeRoom(on)
    }

    private fun sizeWeb() {
        web?.let { page ->
            page.gripHidden = typing
            if (page.parent != null) { page.layoutParams = webLayout(); page.grip.layoutParams = gripLayout(page) }
        }
        presentation?.let(::makeRoom)
    }

    private fun takeOff(page: WebPanel) {
        (page.parent as? ViewGroup)?.removeView(page)
        (page.grip.parent as? ViewGroup)?.removeView(page.grip)
    }

    /** Across the edge, so a finger that lands a little on the map's side still gets it. Above the page's own buttons on upright screens. */
    private fun gripLayout(page: WebPanel): FrameLayout.LayoutParams {
        val across = page.gripAcross
        return if (upright) FrameLayout.LayoutParams(page.gripAlong, across, Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = besideSize - across / 5 }
        else FrameLayout.LayoutParams(across, page.gripAlong, Gravity.RIGHT or Gravity.CENTER_VERTICAL).apply { rightMargin = besideSize - across / 2 }
    }

    private fun webLayout(): FrameLayout.LayoutParams {
        val all = ViewGroup.LayoutParams.MATCH_PARENT
        return when {
            web?.beside != true || typing -> FrameLayout.LayoutParams(all, all)
            upright -> FrameLayout.LayoutParams(all, besideSize, Gravity.BOTTOM)
            else -> FrameLayout.LayoutParams(besideSize, all, Gravity.TOP or Gravity.RIGHT)
        }
    }

    /** The driver drags the page's edge; kept for this size of screen. */
    private fun dragEdge(dx: Float, dy: Float, done: Boolean) {
        val whole = if (upright) height else width
        if (whole <= 0) return
        besideSize = (besideSize - (if (upright) dy else dx)).toInt().coerceIn(whole / 4, whole * 3 / 4)
        if (done) dev.caraalink.settings.AppSettings.setPageShare(context, besideSize.toFloat() / whole)
        sizeWeb()
    }

    /** Android Auto keeps its size, as it can't change while running; the app's own screens move over. */
    private fun makeRoom(on: Presentation) {
        val below = on.findViewById<FrameLayout>(android.R.id.content).getChildAt(0) ?: return
        if (on !is CarStatusPresentation || below === web) return
        below.layoutParams = (below.layoutParams as ViewGroup.MarginLayoutParams).apply {
            rightMargin = if (web?.beside == true && !upright) besideSize else 0
            bottomMargin = if (web?.beside == true && upright) besideSize else 0
        }
    }

    /** From the phone: into the open page, else beside a running Android Auto, else over the whole screen. */
    fun openPage(url: String) = main.post {
        openWeb(url, beside = mode == Mode.AA)
    }

    fun typeOnWeb(text: String) = main.post { web?.type(text) }

    private var startOnAppList = false
    private var aaVideoSize: Pair<Int, Int>? = null
    private var aaMargin: Pair<Int, Int> = 0 to 0
    private var aaOnSurface: ((Surface?) -> Unit)? = null
    private var aaOnTouch: ((pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit)? = null

    private fun showCurrent() {
        val display = carDisplay?.display ?: return
        // First, so the page isn't taken down with the old screen.
        web?.let(::takeOff)
        presentation?.dismiss()
        presentation = try {
            when {
                mode == Mode.AA && aaVideoSize != null -> aaPresentation(display)
                else -> {
                    mode = Mode.STATUS
                    CarStatusPresentation(context, display, screen, onOpenAa, onOpenWeb)
                }
            }.also {
                it.create()
                placeWeb(it)
                it.show()
            }
        } catch (e: WindowManager.InvalidDisplayException) {
            logger.log("presentation failed: $e")
            null
        }
    }

    private fun aaPresentation(display: Display): Presentation {
        val (w, h) = aaVideoSize!!
        val (wm, hm) = aaMargin
        return AaCarPresentation(
            context, display, w, h, wm, hm,
            onWebButton = { if (web == null) openWeb(null, beside = true) else removeWeb() },
            onOpenPage = { openWeb(it, beside = true) },
            webOpen = web != null,
            // The driver's own choice stays.
            onRoom = { if (dev.caraalink.settings.AppSettings.pageShare(context) == null) { besideSize = it; sizeWeb() } },
            startOnAppList = startOnAppList,
            onAppListOpened = { startOnAppList = false },
            onSurface = { s -> aaOnSurface?.invoke(s) },
            onTouch = { pointers, actionIndex, action -> aaOnTouch?.invoke(pointers, actionIndex, action) },
        )
    }

    /** Car touch in car-display pixels, delivered to whatever is on screen. */
    fun touch(action: Int, x: Float, y: Float, slot: Int = 0) = main.post {
        val touch = fingers.onFinger(action, slot, x, y) ?: return@post
        val view = presentation?.window?.decorView ?: return@post
        val now = SystemClock.uptimeMillis()
        if (touch.action == MotionEvent.ACTION_DOWN) touchDownAt = now
        val ids = Array(touch.fingers.size) { i ->
            MotionEvent.PointerProperties().apply { id = touch.fingers[i].id; toolType = MotionEvent.TOOL_TYPE_FINGER }
        }
        val places = Array(touch.fingers.size) { i ->
            MotionEvent.PointerCoords().apply { this.x = touch.fingers[i].x; this.y = touch.fingers[i].y; pressure = 1f; size = 1f }
        }
        val masked = if (touch.action == MotionEvent.ACTION_POINTER_DOWN || touch.action == MotionEvent.ACTION_POINTER_UP) {
            touch.action or (touch.index shl MotionEvent.ACTION_POINTER_INDEX_SHIFT)
        } else touch.action
        val ev = MotionEvent.obtain(touchDownAt, now, masked, ids.size, ids, places, 0, 0, 1f, 1f, 0, 0,
            android.view.InputDevice.SOURCE_TOUCHSCREEN, 0)
        view.dispatchTouchEvent(ev)
        ev.recycle()
    }

    /** Draws the current screen again, so a still picture still gives the encoder a fresh frame. */
    fun redraw() = main.post { presentation?.window?.decorView?.invalidate() }

    fun release() = main.post {
        removeWeb()
        presentation?.dismiss()
        presentation = null
        carDisplay?.release()
        carDisplay = null
    }

    private companion object {
        /** The map's part of Android Auto's two-pane view on the Azkarra, until its real edge is found. */
        const val MAP_SHARE = 0.61f
        const val UPRIGHT_PAGE_SHARE = 0.42f
    }
}
