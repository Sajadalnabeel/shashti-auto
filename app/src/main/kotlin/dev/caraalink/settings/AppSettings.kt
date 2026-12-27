package dev.caraalink.settings

import dev.caraalink.wireless.RememberedCar
import android.content.Context
import androidx.preference.PreferenceManager

/**
 * Typed reads over the preferences declared in res/xml/root_preferences.xml.
 * Nothing in the capture/protocol pipeline consumes these yet — they're wired
 * up as that code lands (see claude/roadmap.md Phase 2/3). Keys here must
 * stay in sync with root_preferences.xml.
 */
object AppSettings {

    enum class ResolutionMode { AUTO, CUSTOM }
    enum class UsbRoleOverride { AUTO, FORCE_ACCESSORY, FORCE_HOST }
    enum class AaAudioRoute { BT_PREFERRED, DEVICE_ONLY, PHONE_DIRECT }
    enum class CarOrientation { AUTO, LANDSCAPE, PORTRAIT }
    enum class AaFillMode { FIT, FILL }

    private fun prefs(context: Context) =
        PreferenceManager.getDefaultSharedPreferences(context)

    fun setupComplete(context: Context): Boolean = prefs(context).getBoolean("setup_complete", false)
    fun setSetupComplete(context: Context, value: Boolean) = prefs(context).edit().putBoolean("setup_complete", value).apply()
    fun devModeConfirmed(context: Context): Boolean = prefs(context).getBoolean("dev_mode_confirmed", false)
    fun setDevModeConfirmed(context: Context, value: Boolean) = prefs(context).edit().putBoolean("dev_mode_confirmed", value).apply()
    fun carConnectedOnce(context: Context): Boolean = prefs(context).getBoolean("car_connected_once", false)
    fun setCarConnectedOnce(context: Context) = prefs(context).edit().putBoolean("car_connected_once", true).apply()

    fun wirelessCar(context: Context): RememberedCar? {
        val p = prefs(context)
        val address = p.getString("wireless_car_address", null) ?: return null
        return RememberedCar(p.getString("wireless_car_name", null) ?: address, address)
    }

    fun setWirelessCar(context: Context, car: RememberedCar?) = prefs(context).edit()
        .putString("wireless_car_name", car?.name).putString("wireless_car_address", car?.address).apply()

    fun resolutionMode(context: Context): ResolutionMode =
        when (prefs(context).getString("video_resolution_mode", "auto")) {
            "custom" -> ResolutionMode.CUSTOM
            else -> ResolutionMode.AUTO
        }

    /** Only meaningful when [resolutionMode] is CUSTOM; null falls back to AUTO behavior. */
    fun customResolution(context: Context): Pair<Int, Int>? {
        val w = prefs(context).getString("video_resolution_custom_width", null)?.toIntOrNull()
        val h = prefs(context).getString("video_resolution_custom_height", null)?.toIntOrNull()
        return if (w != null && h != null) w to h else null
    }

    /**
     * Shape of the actual head unit panel -- picks which AA resolution set
     * is valid. Defaults to AUTO, which goes by what the car itself reported
     * in its `CONFIG_CAPTURE` ([dev.caraalink.link.CarScreenInfo]); the
     * manual landscape/portrait options stay for when that hasn't happened
     * yet (e.g. the on-phone preview before ever connecting to a car) or the
     * car is wrong/unavailable.
     */
    fun carOrientation(context: Context): CarOrientation =
        when (prefs(context).getString("car_orientation", "auto")) {
            "landscape" -> CarOrientation.LANDSCAPE
            "portrait" -> CarOrientation.PORTRAIT
            else -> CarOrientation.AUTO
        }

    fun frameRate(context: Context): Int =
        prefs(context).getString("video_frame_rate", "30")?.toIntOrNull() ?: 30

    fun videoBitrateKbps(context: Context): Int =
        prefs(context).getString("video_bitrate_kbps", "6000")?.toIntOrNull() ?: 6000

    /**
     * Auto-detect replicates the exact formula CarDisplay.attach() already
     * uses for the car's own virtual display -- scaled off the video's own
     * [width]x[height], not the phone's screen density (that sized the car
     * home screen correctly; the phone's own density has nothing to do with
     * how big things render on the car's panel). Manual is a straight AA
     * `density` value.
     */
    fun videoDpi(context: Context, width: Int, height: Int): Int {
        if (videoDpiAuto(context)) {
            return (minOf(width, height) / 720f * uiSize(context).dpi).toInt().coerceIn(100, 320)
        }
        return manualVideoDpi(context)
    }

    /**
     * How big Android Auto draws on a 720-line screen. Wide, short panels (Azkarra / Atlas Pro) get only about
     * 360 dp of height at the original 213: the keyboard covers the screen and the status icons are squeezed out.
     */
    enum class UiSize(val key: String, val dpi: Int) { SMALL("small", 130), MEDIUM("medium", 160), LARGE("large", 213) }

    fun uiSize(context: Context): UiSize =
        prefs(context).getString("ui_size", null).let { key -> UiSize.values().firstOrNull { it.key == key } } ?: UiSize.MEDIUM

    /** Also leaves manual DPI, which would otherwise win silently. */
    fun setUiSize(context: Context, size: UiSize) =
        prefs(context).edit().putString("ui_size", size.key).putBoolean("video_dpi_auto", true).apply()

    fun setFrameRate(context: Context, fps: Int) = prefs(context).edit().putString("video_frame_rate", fps.toString()).apply()

    fun setDebugOverlay(context: Context, on: Boolean) = prefs(context).edit().putBoolean("debug_overlay", on).apply()

    /** True if the auto-DPI formula is in use; false means a manual value was set. */
    fun videoDpiAuto(context: Context): Boolean = prefs(context).getBoolean("video_dpi_auto", true)

    fun manualVideoDpi(context: Context): Int =
        prefs(context).getString("video_dpi_manual", "160")?.toIntOrNull() ?: 160

    fun audioSampleRateHz(context: Context): Int =
        prefs(context).getString("audio_sample_rate", "48000")?.toIntOrNull() ?: 48000

    fun audioStereo(context: Context): Boolean =
        prefs(context).getBoolean("audio_stereo", true)

    fun autoReconnectUsb(context: Context): Boolean =
        prefs(context).getBoolean("auto_reconnect_usb", true)

    /** Debug-only. USB role is CONFIRMED (phone = accessory) — see claude/roadmap.md. */
    fun usbRoleOverride(context: Context): UsbRoleOverride =
        when (prefs(context).getString("usb_role_override", "auto")) {
            "accessory" -> UsbRoleOverride.FORCE_ACCESSORY
            "host" -> UsbRoleOverride.FORCE_HOST
            else -> UsbRoleOverride.AUTO
        }

    fun verboseLogging(context: Context): Boolean =
        prefs(context).getBoolean("debug_verbose_logging", false)

    fun debugOverlay(context: Context): Boolean =
        prefs(context).getBoolean("debug_overlay", false)

    fun autoSaveCrashLog(context: Context): Boolean =
        prefs(context).getBoolean("auto_save_crash_log", true)

    /**
     * When on (default), `AaServiceDiscovery.configFromSettings()` computes
     * `width_margin`/`height_margin` automatically from the car's real
     * reported screen size (CarScreenInfo) vs. the chosen AA resolution's
     * aspect ratio, instead of leaving it at 0 (plain letterbox/pillarbox)
     * or requiring a manually-typed debug value. The per-side-vs-total
     * semantics of the wire field are still unconfirmed (claude/roadmap.md)
     * -- turn this off if a live test shows the crop going the wrong way.
     */
    fun aaAutoCrop(context: Context): Boolean =
        prefs(context).getBoolean("aa_auto_crop", true)

    /**
     * Separate from Custom resolution (which is an exact owner-typed WxH):
     * a one-tap "send AA a smaller frame" toggle. AA's own adaptive bitrate
     * is out of our control (confirmed: no bitrate field in its
     * VideoConfiguration proto at all -- see AaServiceDiscovery docs), so
     * the one lever left for blockiness is fewer pixels per frame at the
     * same bitrate. Only applies to the plain auto-resolution path --
     * Custom resolution still wins outright when it's set.
     */
    fun videoDownscale720p(context: Context): Boolean =
        prefs(context).getBoolean("video_downscale_720p", false)

    /** Moves every install once onto 1080p: 720p was stretched 1.5x across the 1920-wide panel and looked soft. */
    fun applySharpVideoDefault(context: Context) {
        val p = prefs(context)
        if (p.getBoolean("sharp_video_default", false)) return
        p.edit().putBoolean("video_downscale_720p", false).putBoolean("sharp_video_default", true).apply()
    }

    fun setDownscale720p(context: Context, on: Boolean) = prefs(context).edit().putBoolean("video_downscale_720p", on).apply()

    /** Android Auto's video goes straight to the screen compositor, skipping one redraw per frame. */
    fun directVideo(context: Context): Boolean = prefs(context).getBoolean("direct_video", true)
    fun setDirectVideo(context: Context, on: Boolean) = prefs(context).edit().putBoolean("direct_video", on).apply()

    fun languageTag(context: Context): String = prefs(context).getString("app_language", "") ?: ""
    fun setLanguage(context: Context, lang: Lang) = prefs(context).edit().putString("app_language", lang.tag).apply()

    /** Off until asked for, so the language key on the car keyboard stays a simple Arabic/English switch. */
    fun kurdishKeyboard(context: Context): Boolean = prefs(context).getBoolean("kurdish_keyboard", false)
    fun setKurdishKeyboard(context: Context, on: Boolean) = prefs(context).edit().putBoolean("kurdish_keyboard", on).apply()

    /** The name the owner gave the car; blank uses the app's own. Head units report placeholders like "test-car-brand". */
    fun carName(context: Context): String =
        prefs(context).getString("car_name", null)?.trim().orEmpty().ifEmpty { Lang.text(context, dev.caraalink.R.string.car_name_default) }
    fun setCarName(context: Context, name: String) = prefs(context).edit().putString("car_name", name).apply()

    /** Open Android Auto's app list when the car connects, instead of leaving it on the map. */
    fun startOnApps(context: Context): Boolean = prefs(context).getBoolean("start_on_apps", true)
    fun setStartOnApps(context: Context, on: Boolean) = prefs(context).edit().putBoolean("start_on_apps", on).apply()

    /**
     * AA only offers 9 fixed resolutions (see AaServiceDiscovery), none of
     * which matches CarbitLink's own 2.67:1 panel (confirmed: 1920x720) --
     * so AA's video can never exactly fill that screen no matter which of
     * the 9 is picked. FIT (default) letterboxes/pillarboxes so nothing is
     * ever cropped; FILL scales up to cover the whole panel at the cost of
     * clipping some of AA's UI off the top/bottom or sides.
     */
    fun aaFillMode(context: Context): AaFillMode =
        when (prefs(context).getString("aa_fill_mode", "fit")) {
            "fill" -> AaFillMode.FILL
            else -> AaFillMode.FIT
        }

    fun aaAudioRoute(context: Context): AaAudioRoute =
        when (prefs(context).getString("aa_audio_route", "phone_direct")) {
            "device_only" -> AaAudioRoute.DEVICE_ONLY
            "bt_preferred" -> AaAudioRoute.BT_PREFERRED
            else -> AaAudioRoute.PHONE_DIRECT
        }

    // --- the driver's own arrangement of the car screen, kept for each size of screen ---

    private const val LAYOUT = "layout_"
    private fun layoutKey(name: String) = "$LAYOUT${dev.caraalink.link.CarScreenInfo.width}x${dev.caraalink.link.CarScreenInfo.height}_$name"
    private fun layoutValue(context: Context, name: String) = prefs(context).getFloat(layoutKey(name), -1f).takeIf { it in 0f..1f }

    /** The page's part of the screen beside Android Auto; null until the driver drags its edge. */
    fun pageShare(context: Context): Float? = layoutValue(context, "page")
    fun setPageShare(context: Context, share: Float) = prefs(context).edit().putFloat(layoutKey("page"), share).apply()

    /** Middle of the YouTube button as parts of the screen's width and height; null until the driver moves it. */
    fun buttonSpot(context: Context): Pair<Float, Float>? {
        return (layoutValue(context, "button_x") ?: return null) to (layoutValue(context, "button_y") ?: return null)
    }
    fun setButtonSpot(context: Context, x: Float, y: Float) =
        prefs(context).edit().putFloat(layoutKey("button_x"), x).putFloat(layoutKey("button_y"), y).apply()

    /** Back to the automatic arrangement, on every car. */
    fun resetLayouts(context: Context) = prefs(context).edit().apply {
        prefs(context).all.keys.filter { it.startsWith(LAYOUT) }.forEach(::remove)
    }.apply()
}
