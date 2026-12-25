package dev.caraalink.web

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * Makes the page's sound a player in Android's eyes, so the steering wheel buttons, which the car sends over
 * Bluetooth, reach it. One for the whole app: to the car, a page that moves to the full screen stays the same
 * player. Main thread only.
 */
object WheelControls {
    interface Player {
        fun play()
        fun pause()
        fun next()
        fun previous()
    }

    private const val CLAIM_EVERY_MS = 10_000L
    private const val LEAVE_AFTER_MS = 8_000L

    private val main = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var logger: DiagnosticLogger? = null
    private var player: Player? = null
    private var shown: Pair<Boolean, String>? = null
    private var claimedAt = 0L

    fun attach(context: Context, newPlayer: Player) {
        main.removeCallbacks(leave)
        player = newPlayer
        if (session != null) return
        val app = context.applicationContext
        logger = DiagnosticLogger(app, "wheel")
        session = MediaSession(app, "ShashtiAutoWeb").apply {
            setCallback(object : MediaSession.Callback() {
                override fun onPlay() = pressed("play") { play() }
                override fun onPause() = pressed("pause") { pause() }
                override fun onStop() = pressed("stop") { pause() }
                override fun onSkipToNext() = pressed("next") { next() }
                override fun onSkipToPrevious() = pressed("previous") { previous() }
            }, main)
        }
    }

    /** Nothing happens if another page has taken over; a new one gets a moment to do so. */
    fun detach(oldPlayer: Player) {
        if (player !== oldPlayer) return
        player = null
        main.postDelayed(leave, LEAVE_AFTER_MS)
    }

    private val leave = Runnable {
        session?.release()
        session = null
        shown = null
        claimedAt = 0
    }

    private fun pressed(name: String, act: Player.() -> Unit) {
        logger?.log("pressed $name, playing=${shown?.first}, page=${player != null}")
        player?.act()
    }

    /** Call every second. Silent pages never take the buttons away from another player. */
    fun update(context: Context, playing: Boolean, title: String) {
        val session = session ?: return
        if (!playing && !session.isActive) return
        val now = SystemClock.elapsedRealtime()
        val changed = shown != playing to title
        val claim = playing && (shown?.first != true || now - claimedAt >= CLAIM_EVERY_MS)
        if (!changed && !claim) return
        if (changed) {
            logger?.log("playing=$playing")
            session.setMetadata(MediaMetadata.Builder().putString(MediaMetadata.METADATA_KEY_TITLE, title).build())
        }
        shown = playing to title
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
        if (claim) {
            claimedAt = now
            claim(context)
        }
    }

    /** Asks for the buttons at once instead of at the next turn. */
    fun claimSoon(why: String) {
        logger?.log(why)
        claimedAt = 0
    }

    /**
     * Android hands the buttons to the app that last started a sound, so one chime from another player takes them
     * for good while a song simply goes on. A moment of silence from this app brings them back. Only sent while the
     * page is the one heard.
     */
    private fun claim(context: Context) {
        runCatching {
            val silence = ByteArray(8000 / 5 * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(8000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(silence.size)
                .build()
            main.postDelayed({ track.release() }, 1000)
            track.write(silence, 0, silence.size)
            track.play()
        }.onFailure { logger?.log("claim failed: $it") }
        val sounds = runCatching { context.getSystemService(AudioManager::class.java).activePlaybackConfigurations.size }.getOrNull()
        logger?.log("claimed, sounds=$sounds")
    }
}
