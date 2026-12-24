package dev.caraalink.web

/**
 * Decides whether video may show: only while the car stands still.
 * Once moving it stays blocked until a GPS fix says the car stopped, so a tunnel can't unblock it.
 */
class ParkGuard {
    var moving = false
        private set

    fun onSpeed(metersPerSecond: Float) {
        // Two thresholds, so GPS noise around one value can't flicker the picture.
        moving = if (moving) metersPerSecond > STOPPED else metersPerSecond > MOVING
    }

    companion object {
        const val MOVING = 2.5f  // 9 km/h
        const val STOPPED = 1f
    }
}
