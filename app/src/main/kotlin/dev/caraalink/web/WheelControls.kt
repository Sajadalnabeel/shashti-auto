package dev.caraalink.web

import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState

/**
 * Makes the page's sound a player in Android's eyes. The car sends its steering wheel buttons over Bluetooth to
 * whichever player sounded last, and a WebView doesn't announce itself as one.
 */
class WheelControls(
    context: Context,
    onPlay: () -> Unit,
    onPause: () -> Unit,
    onNext: () -> Unit,
    onPrevious: () -> Unit,
) {
    private val session = MediaSession(context, "ShashtiAutoWeb").apply {
        setCallback(object : MediaSession.Callback() {
            override fun onPlay() = onPlay()
            override fun onPause() = onPause()
            override fun onStop() = onPause()
            override fun onSkipToNext() = onNext()
            override fun onSkipToPrevious() = onPrevious()
        }, android.os.Handler(android.os.Looper.getMainLooper()))
    }
    private var shown: Pair<Boolean, String>? = null

    /** Silent pages never take the buttons away from another player. */
    fun update(playing: Boolean, title: String) {
        if (shown == playing to title || (!playing && !session.isActive)) return
        shown = playing to title
        session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, PlaybackState.PLAYBACK_POSITION_UNKNOWN, 1f)
                .build(),
        )
        session.isActive = true
    }

    fun release() = session.release()
}
