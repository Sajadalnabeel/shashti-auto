package dev.caraalink.web

/** Follows [PageScripts.STATE], asked once a second, and tells when a song is over. */
class SongWatch {
    var playing = false
        private set
    var ended = false
        private set
    private var endedFor = 0

    /** True when it is time for the next song. Tries again now and then, as the network may have been away. */
    fun onState(state: String): Boolean {
        playing = state == "playing" || state == "muted"
        ended = state == "ended"
        endedFor = if (ended) endedFor + 1 else 0
        return endedFor % RETRY == SURE
    }

    private companion object {
        const val SURE = 2
        const val RETRY = 20
    }
}
