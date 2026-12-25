package dev.caraalink.video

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
    enum class Mode { STATUS, AA, WEB }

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

    /** Web pages instead of Android Auto. Counts as Closed, so nothing reopens Android Auto on its own. */
    fun showWeb(url: String) = main.post {
        val open = presentation as? dev.caraalink.web.CarWebPresentation
        if (mode == Mode.WEB && open != null) { open.load(url); return@post }
        webUrl = url
        beside = false
        screen = CarScreen.CLOSED
        mode = Mode.WEB
        showCurrent()
    }

    /** Into the page beside Android Auto when there is one, else [otherwise]. */
    fun loadBeside(url: String, otherwise: () -> Unit) = main.post {
        if ((presentation as? AaCarPresentation)?.loadBeside(url) != true) otherwise()
    }

    fun typeOnWeb(text: String) = main.post {
        (presentation as? dev.caraalink.web.CarWebPresentation)?.type(text)
        (presentation as? AaCarPresentation)?.typeBeside(text)
    }

    /** A page is open beside Android Auto; outlives a rebuilt screen or a restarted session. */
    private var beside = false

    private var webUrl = ""
    private var startOnAppList = false
    private var aaVideoSize: Pair<Int, Int>? = null
    private var aaMargin: Pair<Int, Int> = 0 to 0
    private var aaOnSurface: ((Surface?) -> Unit)? = null
    private var aaOnTouch: ((pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit)? = null

    private fun showCurrent() {
        val display = carDisplay?.display ?: return
        presentation?.dismiss()
        presentation = try {
            when {
                mode == Mode.AA && aaVideoSize != null -> aaPresentation(display)
                mode == Mode.WEB -> dev.caraalink.web.CarWebPresentation(context, display, webUrl, onUrl = { webUrl = it; dev.caraalink.web.CarWeb.lastUrl = it }, onOpenAa = onOpenAa,
                    onBeside = { beside = true; onOpenAa() })
                else -> {
                    mode = Mode.STATUS
                    CarStatusPresentation(context, display, screen, onOpenAa, onOpenWeb)
                }
            }.also { it.show() }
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
            onOpenApps = onOpenWeb,
            startBeside = beside,
            onBeside = { beside = it },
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
        presentation?.dismiss()
        presentation = null
        carDisplay?.release()
        carDisplay = null
    }
}
