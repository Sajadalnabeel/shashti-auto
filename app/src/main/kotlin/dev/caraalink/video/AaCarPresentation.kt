package dev.caraalink.video

import dev.caraalink.settings.Lang
import android.annotation.SuppressLint
import android.app.Presentation
import android.content.Context
import android.graphics.Color
import android.graphics.SurfaceTexture
import android.os.Bundle
import android.util.TypedValue
import android.view.Display
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.TextureView
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView

/**
 * Car-side view for a live Android Auto session: the decoded video,
 * letterboxed to its real resolution, with touches forwarded live
 * (down/move/up) rather than replayed as a synthesized stroke -- AA expects
 * real-time touch, not a single gesture like phone mirroring does.
 */
class AaCarPresentation(
    context: Context,
    display: Display,
    private val videoWidth: Int,
    private val videoHeight: Int,
    /**
     * What we told AA to pad the frame with (see AaServiceDiscovery's
     * autoMargin()) -- confirmed from mrmees/open-android-auto's own docs
     * (docs/video-resolution.md, GPL-3.0, facts only): the phone renders
     * its UI into a CENTERED sub-region of the frame and fills the margin
     * itself with black, and the head unit is expected to crop that black
     * out, not just scale the whole (content+black) frame to fit. We were
     * doing the latter -- scaling the full frame shrinks the actual
     * content more than necessary, which is the "could be sized bigger"
     * extra black space reported live. Zero when autoCrop/margins aren't
     * in use (e.g. FILL mode, which sends no margin at all).
     */
    private val widthMargin: Int = 0,
    private val heightMargin: Int = 0,
    /** The button in the side bar: opens the page beside Android Auto, or closes it. */
    private val onWebButton: () -> Unit = {},
    private val onOpenPage: (url: String) -> Unit = {},
    /** The page is already there, above this screen. */
    private val webOpen: Boolean = false,
    /** How much of the right the page can take without covering the map; car pixels. */
    private val onRoom: (width: Int) -> Unit = {},
    /** Press through to the app list once video runs. */
    private val startOnAppList: Boolean = false,
    private val onAppListOpened: () -> Unit = {},
    private val onSurface: (Surface?) -> Unit,
    private val onTouch: (pointers: List<Triple<Int, Int, Int>>, actionIndex: Int, action: Int) -> Unit,
) : Presentation(context, display) {

    private var surface: Surface? = null
    private val touchLogger = dev.caraalink.diagnostics.DiagnosticLogger(context, "aa-touch")

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
        val area = FrameLayout(context)
        val texture: View = if (dev.caraalink.settings.AppSettings.directVideo(context)) SurfaceView(context) else TextureView(context)
        // The handshake can take a while; say so until the first frame lands instead of showing black.
        val starting = TextView(context).apply {
            text = Lang.text(context, dev.caraalink.R.string.car_starting)
            textSize = 24f
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
        }
        if (texture is TextureView) texture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                st.setDefaultBufferSize(videoWidth, videoHeight)
                surface = Surface(st).also(onSurface)
            }
            override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
            override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean {
                onSurface(null)
                surface?.release()
                surface = null
                return true
            }
            override fun onSurfaceTextureUpdated(st: SurfaceTexture) {
                if (starting.visibility != View.GONE) starting.visibility = View.GONE
            }
        }
        if (texture is SurfaceView) {
            texture.holder.setFixedSize(videoWidth, videoHeight)
            texture.holder.addCallback(object : SurfaceHolder.Callback {
                override fun surfaceCreated(holder: SurfaceHolder) = onSurface(holder.surface)
                override fun surfaceChanged(holder: SurfaceHolder, format: Int, w: Int, h: Int) {}
                override fun surfaceDestroyed(holder: SurfaceHolder) = onSurface(null)
            })
            // A SurfaceView doesn't report its frames, so ask the session whether video has begun.
            starting.post(object : Runnable {
                override fun run() {
                    if (dev.caraalink.aa.AaSessionProbe.active?.hasReceivedVideo == true) starting.visibility = View.GONE
                    else starting.postDelayed(this, 200)
                }
            })
        }
        // Multi-touch (pinch/rotate): AA's TouchEvent.touch_location is a
        // repeated field (confirmed from mrmees/open-android-auto's
        // docs/protocol-reference.md, GPL-3.0, field numbers only) -- every
        // currently-down finger goes in one message, with actionIndex saying
        // which one triggered this particular down/up/move.
        var lastMoveAt = 0L
        texture.setOnTouchListener { v, ev ->
            touched = true
            // A tap opens something, so give the pane back; scrolling the app list keeps the shortcuts.
            if (ev.actionMasked == MotionEvent.ACTION_DOWN) { tapX = ev.x; tapY = ev.y }
            if (ev.actionMasked == MotionEvent.ACTION_UP && Math.hypot((ev.x - tapX).toDouble(), (ev.y - tapY).toDouble()) < dp(14)) closePanel()
            val action = when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> 0
                MotionEvent.ACTION_POINTER_DOWN -> 5
                MotionEvent.ACTION_UP -> 1
                MotionEvent.ACTION_POINTER_UP -> 6
                MotionEvent.ACTION_MOVE -> {
                    val now = android.os.SystemClock.uptimeMillis()
                    if (now - lastMoveAt < 15) return@setOnTouchListener true
                    lastMoveAt = now
                    2
                }
                else -> return@setOnTouchListener true
            }
            // AA expects touch already remapped into the CONTENT region's
            // own coordinate space (0..contentWidth, 0..contentHeight), not
            // the full frame -- confirmed from mrmees/open-android-auto's
            // docs/video-resolution.md (GPL-3.0, facts only): "Touches in
            // the content region map to full AA coordinate space
            // (0-remoteWidth x 0-remoteHeight)", remoteWidth/Height being
            // the content dimensions, margins split evenly. We were sending
            // full-FRAME coordinates (margin baked in) unchanged -- off by
            // exactly half the margin on whichever axis has one, which is
            // exactly the "touch registers lower" symptom (half of a 360px
            // heightMargin = 180px low).
            val contentWidth = (videoWidth - widthMargin).coerceAtLeast(1)
            val contentHeight = (videoHeight - heightMargin).coerceAtLeast(1)
            val pointers = (0 until ev.pointerCount).map { i ->
                val fullX = (ev.getX(i) / v.width * videoWidth).toInt()
                val fullY = (ev.getY(i) / v.height * videoHeight).toInt()
                val x = (fullX - widthMargin / 2).coerceIn(0, contentWidth - 1)
                val y = (fullY - heightMargin / 2).coerceIn(0, contentHeight - 1)
                Triple(x, y, ev.getPointerId(i))
            }
            // Owner reports touch registering lower than where they press,
            // for AA specifically -- the render/crop math checks out on
            // paper (touch and render use the identical scale+offset), so
            // rather than guess again, log the actual numbers: raw view
            // coords, view size, and the resulting video-pixel coords. Next
            // capture, compare the logged (x,y) for a tap on a known AA
            // button against that button's real on-screen position.
            if (action == 0) {
                touchLogger.log("DOWN rawX=${ev.getX(0)} rawY=${ev.getY(0)} viewW=${v.width} viewH=${v.height} " +
                    "videoW=$videoWidth videoH=$videoHeight widthMargin=$widthMargin heightMargin=$heightMargin " +
                    "-> mappedX=${pointers[0].first} mappedY=${pointers[0].second}")
            }
            onTouch(pointers, ev.actionIndex, action)
            true
        }
        area.clipChildren = true
        area.addView(texture, FrameLayout.LayoutParams(0, 0, Gravity.CENTER))
        area.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val aw = r - l
            val ah = b - t
            if (aw <= 0 || ah <= 0) return@addOnLayoutChangeListener
            // AA has no resolution matching CarbitLink's 2.67:1 panel (confirmed:
            // the car reports 1920x720, AA only offers 16:9-family sizes), so one
            // of these two tradeoffs is unavoidable. FIT (min) letterboxes/
            // pillarboxes with nothing cropped; FILL (max) covers the whole
            // panel and relies on `area.clipChildren` to cut off the overflow.
            // With a margin in use, the real content region is smaller than
            // the full frame -- scale against THAT so the content (not the
            // content-plus-AA's-own-black-padding) fills the available
            // space; the margin portion then extends past the screen edge
            // and gets clipped by area.clipChildren, cropping the black out
            // exactly as the protocol doc describes.
            val contentWidth = (videoWidth - widthMargin).coerceAtLeast(1)
            val contentHeight = (videoHeight - heightMargin).coerceAtLeast(1)
            val scale = if (dev.caraalink.settings.AppSettings.aaFillMode(context) == dev.caraalink.settings.AppSettings.AaFillMode.FILL) {
                maxOf(aw.toFloat() / contentWidth, ah.toFloat() / contentHeight)
            } else {
                minOf(aw.toFloat() / contentWidth, ah.toFloat() / contentHeight)
            }
            val w = (videoWidth * scale).toInt()
            val h = (videoHeight * scale).toInt()
            val lp = texture.layoutParams as FrameLayout.LayoutParams
            if (lp.width != w || lp.height != h) {
                lp.width = w
                lp.height = h
                texture.post { texture.layoutParams = lp }
            }
        }
        root.addView(area, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        root.addView(starting, FrameLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        appsRoot = root
        root.addView(appsButton(root))
        if (texture is SurfaceView) texture.postDelayed({ watchSideBar(texture) }, if (side == null) 1500 else 4000)
        video = texture
        if (webOpen) onWebOpened() else if (startOnAppList) texture.postDelayed({ openAppList(texture) }, 1500)
        dev.caraalink.diagnostics.PerfStats.attachHud(context, root)
        setContentView(root)
    }

    /**
     * Opens YouTube and the other pages. Looks like Android Auto's own side bar icons and stays in the free slot
     * above them, measured from the bottom because that is where the bar anchors its icons.
     */
    @SuppressLint("ClickableViewAccessibility", "RtlHardcoded")
    private fun appsButton(root: FrameLayout) = android.widget.ImageView(context).apply {
        setImageResource(dev.caraalink.R.drawable.ic_apps_play)
        contentDescription = Lang.text(context, dev.caraalink.R.string.web_title)
        // LEFT, not the default start: the bar is on the left with an Arabic phone too.
        layoutParams = FrameLayout.LayoutParams(0, 0, Gravity.TOP or Gravity.LEFT)
        placeButton = {
            val w = root.width
            val h = root.height
            val scale = minOf(w.toFloat() / (videoWidth - widthMargin).coerceAtLeast(1), h.toFloat() / (videoHeight - heightMargin).coerceAtLeast(1))
            val aaDp = videoPxPerDp() * scale
            val own = dev.caraalink.settings.AppSettings.buttonSpot(context)
            val bottom = bottomSpot
            val (cx, cy) = when {
                own != null -> own.first * w to own.second * h
                side == SideBar.Side.LEFT -> barSlot(w, h, aaDp, slotStep)
                side == SideBar.Side.BOTTOM && bottom != null -> bottom * scale to h - SideBar.BOTTOM_CENTRE_DP * aaDp
                // Not sure where the bar is: the edge covers the least.
                else -> w - BAR_ICON_DP * 0.65f * aaDp to h / 2f
            }
            val size = (BAR_ICON_DP * aaDp).toInt()
            root.post {
                layoutParams = FrameLayout.LayoutParams(size, size, Gravity.TOP or Gravity.LEFT).apply {
                    leftMargin = (cx - size / 2f).toInt()
                    topMargin = (cy - size / 2f).toInt()
                }
            }
        }
        root.addOnLayoutChangeListener { _, l, t, r, b, ol, ot, or, ob ->
            if (r > l && b > t && (r - l != or - ol || b - t != ob - ot)) placeButton()
        }
        // A tap opens the page; holding it first lets the driver put it elsewhere.
        var moving = false
        val hold = Runnable { moving = true; animate().scaleX(1.25f).scaleY(1.25f).setDuration(120).start() }
        setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> { v.alpha = 0.6f; moving = false; v.postDelayed(hold, HOLD_MS) }
                MotionEvent.ACTION_MOVE -> if (moving) {
                    val spot = v.layoutParams as FrameLayout.LayoutParams
                    spot.leftMargin = (spot.leftMargin + ev.x - v.width / 2f).toInt().coerceIn(0, maxOf(0, root.width - v.width))
                    spot.topMargin = (spot.topMargin + ev.y - v.height / 2f).toInt().coerceIn(0, maxOf(0, root.height - v.height))
                    v.layoutParams = spot
                }
                MotionEvent.ACTION_CANCEL, MotionEvent.ACTION_UP -> {
                    v.removeCallbacks(hold)
                    v.alpha = 1f
                    if (moving) {
                        moving = false
                        v.animate().scaleX(1f).scaleY(1f).setDuration(120).start()
                        val spot = v.layoutParams as FrameLayout.LayoutParams
                        if (root.width > 0 && root.height > 0) dev.caraalink.settings.AppSettings.setButtonSpot(
                            context, (spot.leftMargin + v.width / 2f) / root.width, (spot.topMargin + v.height / 2f) / root.height)
                    } else if (ev.actionMasked == MotionEvent.ACTION_UP) onWebButton()
                }
            }
            true
        }
    }

    private var placeButton = {}
    /** Very wide screens always have the bar on the left; others are read from the picture. */
    private var side: SideBar.Side? =
        if ((videoWidth - widthMargin).toFloat() / (videoHeight - heightMargin).coerceAtLeast(1) >= WIDE) SideBar.Side.LEFT else null
    private var sideSeen: SideBar.Side? = null
    /** X of the button in a bar along the bottom, in Android Auto's pixels. */
    private var bottomSpot: Int? = null
    private var bottomTaken = 0
    private var slotStep = 4
    private var higherSeen = 0

    /** Taller screens fit more icons in the side bar; keep to the first free place above them. */
    private fun watchSideBar(video: SurfaceView) {
        if (!isShowing) return
        val dp = videoPxPerDp()
        val left = widthMargin / 2
        val top = heightMargin / 2
        if (side != SideBar.Side.LEFT) { watchOtherBars(video, dp); return }
        grab(video, android.graphics.Rect(left, top, left + (2 * BAR_CENTRE_DP * dp).toInt(), videoHeight - top)) { bar ->
            val step = bar?.let { freeStep(it, dp) }
            // Only ever up, and only for an icon that stays: the button must not wander while driving.
            if (step != null && step > slotStep) {
                if (++higherSeen >= 3) { slotStep = step; higherSeen = 0; placeButton() }
            } else if (step != null) {
                higherSeen = 0
            }
            if (isShowing) video.postDelayed({ watchSideBar(video) }, 4000)
        }
    }

    /** Finds the bar first; then, along the bottom, keeps the button in an empty place of it. */
    private fun watchOtherBars(video: SurfaceView, dp: Float) = grab(video, content()) { picture ->
        if (picture != null && isShowing) {
            val now = side
            if (now == null) {
                val seen = SideBar.side(picture, dp)
                // Twice the same, as the first pictures may still be fading in.
                if (seen != null && seen == sideSeen) {
                    side = seen
                    dev.caraalink.diagnostics.DiagnosticLogger(context, "car-layout").log("bar=$seen dp=$dp picture=${picture.width}x${picture.height}")
                }
                sideSeen = seen
            }
            if (side == SideBar.Side.BOTTOM) {
                val spot = bottomSpot
                if (spot == null || (!SideBar.isFreeAlongBottom(picture, dp, spot, BAR_ICON_DP) && ++bottomTaken >= 3)) {
                    bottomSpot = SideBar.freeAlongBottom(picture, dp, BAR_ICON_DP)
                    bottomTaken = 0
                } else if (SideBar.isFreeAlongBottom(picture, dp, spot, BAR_ICON_DP)) {
                    bottomTaken = 0
                }
            }
            placeButton()
        }
        if (isShowing) video.postDelayed({ watchSideBar(video) }, if (side == null) 1500 else 4000)
    }

    /** Android Auto's picture without the black it was asked to leave around it. */
    private fun content() = android.graphics.Rect(widthMargin / 2, heightMargin / 2, videoWidth - (widthMargin + 1) / 2, videoHeight - (heightMargin + 1) / 2)

    /** One of Android Auto's dp in pixels of its video. */
    private fun videoPxPerDp() = dev.caraalink.settings.AppSettings.videoDpi(context, videoWidth, videoHeight) / 160f

    // --- start on the app list ---

    private var touched = false
    private var tapX = 0f
    private var tapY = 0f
    private var appsRoot: FrameLayout? = null
    private var taps = 0
    private var looks = 0

    /**
     * Android Auto always starts on the map and has no setting for it, so press its app list icon once it shows.
     * The same corner holds a dashboard icon in other views; one press there leads back to the app list icon.
     */
    private fun openAppList(video: View) {
        if (!isShowing || touched || taps >= 3 || looks++ > 40) return
        val again = Runnable { openAppList(video) }
        if (dev.caraalink.aa.AaSessionProbe.active?.hasReceivedVideo != true) { video.postDelayed(again, 500); return }
        corner { icon, press ->
            if (touched) return@corner
            if (icon == CornerIcon.NONE || (icon == CornerIcon.DASHBOARD && taps > 0 && lastIcon == CornerIcon.APP_LIST)) {
                // Nothing drawn there yet, or the app list has just opened and the corner changed to the way back.
                if (icon == CornerIcon.NONE) {
                    video.postDelayed(again, 500)
                } else {
                    onAppListOpened()
                    coverSidePane(video)
                }
                return@corner
            }
            lastIcon = icon
            taps++
            press()
            video.postDelayed(again, 1200)
        }
    }

    private var lastIcon = CornerIcon.NONE

    // --- shortcuts where the map sits beside the app list ---

    private var panel: View? = null

    /** On wide screens Android Auto keeps the last app, usually the map, beside its app list. Cover it until the first tap. */
    private fun coverSidePane(video: View, tries: Int = 3) {
        if (!isShowing || touched) return
        findGap { gap ->
            if (gap == null) {
                // The panes may still be sliding in.
                if (tries > 1) video.postDelayed({ coverSidePane(video, tries - 1) }, 700)
                return@findGap
            }
            val root = appsRoot ?: return@findGap
            if (touched || panel != null) return@findGap
            val from = (gap * root.width.toFloat() / (videoWidth - widthMargin)).toInt()
            panel = shortcuts().also {
                root.addView(it, FrameLayout.LayoutParams(root.width - from, ViewGroup.LayoutParams.MATCH_PARENT, Gravity.TOP or Gravity.RIGHT))
            }
        }
    }

    // --- a web page beside the map ---

    private lateinit var video: View

    /** The page covers the right of Android Auto, which goes on running, so the route and the music are both there. */
    fun onWebOpened() {
        touched = true
        closePanel()
        if (dev.caraalink.aa.AaSessionProbe.active?.hasReceivedVideo == true) showMapAndPane()
        else video.postDelayed({ if (isShowing) onWebOpened() }, 500)
    }

    /**
     * Android Auto's own two-pane view leaves the map exactly the room the page doesn't take. Its corner icon
     * leads there from any other view, and shows the app list icon when it is already up.
     */
    private fun showMapAndPane() = corner { icon, press ->
        if (icon == CornerIcon.DASHBOARD) press()
        video.postDelayed(::fitToPane, 1500)
    }

    private fun fitToPane() = findGap { gap ->
        val root = appsRoot
        if (gap == null || root == null || root.height > root.width) return@findGap
        val scale = root.width.toFloat() / (videoWidth - widthMargin)
        onRoom(root.width - (gap * scale).toInt())
    }

    /** What the corner of the side bar shows, and a way to press it. */
    private fun corner(then: (CornerIcon, press: () -> Unit) -> Unit) {
        val dp = videoPxPerDp()
        val half = (BAR_CORNER_HALF_DP * dp).toInt()
        val cx = widthMargin / 2 + (BAR_CENTRE_DP * dp).toInt()
        val cy = videoHeight - heightMargin / 2 - (BAR_BOTTOM_DP * dp).toInt()
        grab(video, android.graphics.Rect(cx - half, cy - half, cx + half, cy + half)) { bitmap ->
            if (!isShowing) return@grab
            fun tap(x: Int, y: Int) {
                val finger = listOf(Triple(x, y, 0))
                onTouch(finger, 0, 0)
                video.postDelayed({ onTouch(finger, 0, 1) }, 60)
            }
            val icon = bitmap?.let(CornerIcon::of) ?: CornerIcon.NONE
            if (icon != CornerIcon.NONE) { then(icon) { tap(cx - widthMargin / 2, cy - heightMargin / 2) }; return@grab }
            // Not in the usual place on this screen. Look for the icon itself; without it nothing is pressed.
            grab(video, content()) { picture ->
                if (!isShowing) return@grab
                val found = picture?.let { SideBar.launcher(it, dp) }
                then(found?.icon ?: CornerIcon.NONE) { if (found != null) tap(found.x, found.y) }
            }
        }
    }

    /** Where Android Auto's right pane begins, in its own pixels; null while the view isn't split. */
    private fun findGap(then: (Int?) -> Unit) {
        val contentWidth = videoWidth - widthMargin
        val contentHeight = videoHeight - heightMargin
        val left = contentWidth / 2
        val top = heightMargin / 2 + contentHeight / 5
        grab(video, android.graphics.Rect(widthMargin / 2 + left, top, widthMargin / 2 + contentWidth * 9 / 10, top + contentHeight * 3 / 5)) { bitmap ->
            if (isShowing) then(bitmap?.let { SidePane.gap(it, (3 * videoPxPerDp()).toInt()) }?.plus(left))
        }
    }

    private fun closePanel() {
        panel?.let { (it.parent as? ViewGroup)?.removeView(it) }
        panel = null
    }

    private fun shortcuts(): View {
        val tiles = dev.caraalink.web.CarWeb.Site.values().map { site ->
            tile(site.label, "#1F2C44") {
                onOpenPage(site.url)
            }
        } + tile(Lang.text(context, dev.caraalink.R.string.panel_map), "#2563EB") { closePanel() }
        val card = android.widget.LinearLayout(context).apply {
            orientation = android.widget.LinearLayout.VERTICAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.parseColor("#111827")); cornerRadius = dp(22).toFloat() }
            for (pair in tiles.chunked(2)) addView(android.widget.LinearLayout(context).apply { pair.forEach(::addView) },
                android.widget.LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f))
        }
        // The black surround hides the pane's own edges.
        return FrameLayout(context).apply {
            setBackgroundColor(Color.BLACK)
            isClickable = true
            setPadding(dp(4), dp(7), dp(9), dp(7))
            addView(card)
        }
    }

    private fun tile(label: String, color: String, onClick: () -> Unit) = TextView(context).apply {
        text = label
        textSize = 19f
        setTextColor(Color.WHITE)
        typeface = android.graphics.Typeface.DEFAULT_BOLD
        gravity = Gravity.CENTER
        background = android.graphics.drawable.GradientDrawable().apply { setColor(Color.parseColor(color)); cornerRadius = dp(16).toFloat() }
        layoutParams = android.widget.LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 1f).apply { setMargins(dp(5), dp(5), dp(5), dp(5)) }
        setOnClickListener { onClick() }
    }

    /** [area] of the decoded video, or null while there is no picture. */
    private fun grab(video: View, area: android.graphics.Rect, done: (android.graphics.Bitmap?) -> Unit) {
        if (video is SurfaceView) {
            val bitmap = android.graphics.Bitmap.createBitmap(area.width(), area.height(), android.graphics.Bitmap.Config.ARGB_8888)
            runCatching {
                android.view.PixelCopy.request(video.holder.surface, area, bitmap, { result ->
                    done(bitmap.takeIf { result == android.view.PixelCopy.SUCCESS })
                }, android.os.Handler(android.os.Looper.getMainLooper()))
            }.onFailure { done(null) }
        } else {
            val full = (video as TextureView).getBitmap(videoWidth, videoHeight)
            done(full?.let { android.graphics.Bitmap.createBitmap(it, area.left, area.top, area.width(), area.height()) })
        }
    }

    companion object {
        /**
         * Side bar measures in Android Auto's own dp, from photos of the Azkarra's screen. The buttons this app drew
         * at known sizes in those photos give the scale, and put the screen at about 1920x650.
         */
        const val BAR_ICON_DP = 52f
        private const val BAR_CENTRE_DP = 38f
        private const val BAR_STEP_DP = 67.5f
        private const val BAR_BOTTOM_DP = 48.5f
        private const val BAR_CORNER_HALF_DP = 22f
        /** One full step up would cover the unread dot that sits under the clock; this lands between it and the icon below. */
        private const val SLOT_LOWER_DP = 12.5f
        private const val STATUS_DP = 74f
        private const val WIDE = 2.5f
        private const val HOLD_MS = 600L

        /** [step] icons above the app list icon. */
        fun barSlot(width: Int, height: Int, aaDp: Float, step: Int = 4): Pair<Float, Float> {
            val y = height - (BAR_BOTTOM_DP + step * BAR_STEP_DP - SLOT_LOWER_DP) * aaDp
            // No free slot, as with the large interface: the right edge covers the least.
            return if (y < (STATUS_DP + BAR_ICON_DP / 2) * aaDp) width - BAR_ICON_DP * 0.65f * aaDp to height / 2f
            else BAR_CENTRE_DP * aaDp to y
        }

        /** First place without an icon in a picture of the side bar; null when there is none, or the bar isn't showing. */
        fun freeStep(bar: android.graphics.Bitmap, dp: Float): Int? {
            val half = (BAR_CORNER_HALF_DP * dp).toInt()
            val cx = (BAR_CENTRE_DP * dp).toInt()
            fun at(centreY: Int): android.graphics.Bitmap? =
                if (cx - half < 0 || cx + half > bar.width || centreY - half < 0 || centreY + half > bar.height) null
                else android.graphics.Bitmap.createBitmap(bar, cx - half, centreY - half, 2 * half, 2 * half)
            val corner = at(bar.height - (BAR_BOTTOM_DP * dp).toInt()) ?: return null
            if (CornerIcon.of(corner) == CornerIcon.NONE) return null
            var step = 4
            while (true) {
                val y = bar.height - ((BAR_BOTTOM_DP + step * BAR_STEP_DP - SLOT_LOWER_DP) * dp).toInt()
                if (y < (STATUS_DP + BAR_ICON_DP / 2) * dp) return null
                val place = at(y) ?: return null
                if (!hasIcon(place)) return step
                step++
            }
        }

        /** An icon's disc fills most of its place. The grey status box and its unread dot stay below these limits. */
        private fun hasIcon(b: android.graphics.Bitmap): Boolean {
            val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            return px.count { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) > 3 * 100 } > px.size / 4
        }
    }

    private fun dp(v: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, v.toFloat(), context.resources.displayMetrics,
    ).toInt()
}
