package dev.caraalink.web

/**
 * Decides whether video may show: only while the car stands still.
 * Driving into a tunnel keeps it covered; coming to a stop where GPS fades, as in a garage, uncovers it.
 */
class ParkGuard {
    var moving = false
        private set
    private var lastSpeed = 0f
    private var lastAt = 0L
    private var lastLatitude = 0.0
    private var lastLongitude = 0.0

    /** [speed] is null when the fix has none, which some phones do when standing still; the distance tells then. */
    fun onFix(atMs: Long, latitude: Double, longitude: Double, speed: Float?) {
        val seconds = (atMs - lastAt) / 1000f
        val known = speed ?: if (lastAt == 0L || seconds < 0.5f) null else distance(latitude, longitude) / seconds
        if (known != null) {
            lastSpeed = known
            // Two thresholds, so GPS noise around one value can't flicker the picture.
            moving = if (moving) known > STOPPED else known > MOVING
        }
        lastAt = atMs
        lastLatitude = latitude
        lastLongitude = longitude
    }

    /** Call every second or so: a car that was already crawling when GPS went quiet has parked. */
    fun onTick(nowMs: Long) {
        if (moving && nowMs - lastAt > SILENT_MS && lastSpeed < CRAWL) moving = false
    }

    /** Metres; flat-earth is plenty for a few seconds of driving. */
    private fun distance(latitude: Double, longitude: Double): Float {
        val north = (latitude - lastLatitude) * 111_320
        val east = (longitude - lastLongitude) * 111_320 * Math.cos(Math.toRadians(latitude))
        return Math.hypot(north, east).toFloat()
    }

    companion object {
        const val MOVING = 2.5f  // 9 km/h
        const val STOPPED = 1.2f
        const val CRAWL = 3f
        const val SILENT_MS = 10_000L
    }
}
