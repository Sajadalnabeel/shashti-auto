package dev.caraalink.web

import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.AudioTrack
import android.media.MediaMetadata
import android.media.session.MediaSession
import android.media.session.PlaybackState
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.KeyEvent
import dev.caraalink.aa.AaSessionProbe
import dev.caraalink.diagnostics.DiagnosticLogger

/**
 * The steering wheel's music buttons. The car sends them over Bluetooth while its own music screen is up, and maybe
 * over the cable while CarbitLink is (see CarButtons). Android gives those from Bluetooth to the player that sounded last. A WebView doesn't announce itself as a player; this does.
 * One for the whole app: to the car, a page that moves to the full screen stays the same player. Main thread only.
 *
 * Taking key events as well as transport calls, and passing buttons on to Android Auto, follows AA Bridge's
 * AaMediaButtons (GPL-3.0).
 */
object WheelControls {
    interface Player {
        /** Whether a button should act on the page rather than on Android Auto. */
        val hasSong: Boolean
        fun play()
        fun pause()
        fun toggle()
        fun next()
        fun previous()
        /** A button arrived; shown on the car screen. */
        fun onWheel(keyCode: Int)
        /** Something came from the car that this app has no use for yet. */
        fun onUnknown(name: String)
    }

    /** Android Auto drops keys it wasn't told to expect. */
    val KEYS = intArrayOf(
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE, KeyEvent.KEYCODE_MEDIA_NEXT, KeyEvent.KEYCODE_MEDIA_PREVIOUS,
        KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.KEYCODE_MEDIA_PAUSE,
    )

    private const val LEAVE_AFTER_MS = 8_000L
    private const val CLAIM_GAP_MS = 3_000L
    private const val JUMP_MS = 3_000L
    private const val BOTH_WAYS_MS = 700L

    private val main = Handler(Looper.getMainLooper())
    private var session: MediaSession? = null
    private var logger: DiagnosticLogger? = null
    private var audio: AudioManager? = null
    private var player: Player? = null

    private data class Shown(val playing: Boolean, val title: String, val durationMs: Long)
    private var shown: Shown? = null
    private var positionMs = 0L
    private var positionAt = 0L
    private var claimedAt = 0L
    private var sounds = 0

    fun attach(context: Context, newPlayer: Player) {
        main.removeCallbacks(leave)
        player = newPlayer
        if (session != null) return
        val app = context.applicationContext
        logger = DiagnosticLogger(app, "wheel")
        session = MediaSession(app, "ShashtiAutoWeb").apply { setCallback(callback, main) }
        audio = app.getSystemService(AudioManager::class.java)?.also { it.registerAudioPlaybackCallback(otherSounds, main) }
        logger?.log("listening")
    }

    /** Nothing happens if another page has taken over; a new one gets a moment to do so. */
    fun detach(oldPlayer: Player) {
        if (player !== oldPlayer) return
        player = null
        main.postDelayed(leave, LEAVE_AFTER_MS)
    }

    private val leave = Runnable {
        audio?.unregisterAudioPlaybackCallback(otherSounds)
        audio = null
        session?.release()
        session = null
        shown = null
        logger?.log("released")
    }

    private val callback = object : MediaSession.Callback() {
        override fun onMediaButtonEvent(mediaButtonIntent: Intent): Boolean {
            @Suppress("DEPRECATION")
            val event = mediaButtonIntent.getParcelableExtra<KeyEvent>(Intent.EXTRA_KEY_EVENT) ?: return false
            val key = when (event.keyCode) {
                KeyEvent.KEYCODE_MEDIA_FAST_FORWARD -> KeyEvent.KEYCODE_MEDIA_NEXT
                KeyEvent.KEYCODE_MEDIA_REWIND -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
                KeyEvent.KEYCODE_HEADSETHOOK -> KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
                KeyEvent.KEYCODE_MEDIA_STOP -> KeyEvent.KEYCODE_MEDIA_PAUSE
                else -> event.keyCode
            }
            if (key !in KEYS) return false
            // One press, one action: not the release, nor the repeats of a held button.
            if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) press(key, "key")
            return true
        }

        // Some Bluetooth stacks call these instead of sending keys.
        override fun onPlay() = press(KeyEvent.KEYCODE_MEDIA_PLAY, "call")
        override fun onPause() = press(KeyEvent.KEYCODE_MEDIA_PAUSE, "call")
        override fun onStop() = press(KeyEvent.KEYCODE_MEDIA_PAUSE, "call")
        override fun onSkipToNext() = press(KeyEvent.KEYCODE_MEDIA_NEXT, "call")
        override fun onSkipToPrevious() = press(KeyEvent.KEYCODE_MEDIA_PREVIOUS, "call")
    }

    fun unknown(name: String) {
        player?.onUnknown(name)
    }

    private var lastKey = 0
    private var lastByCable = false
    private var lastAt = 0L

    /** One of [KEYS], from Bluetooth or from the cable. */
    fun press(key: Int, from: String) {
        // The car may send one press over both ways.
        val now = SystemClock.elapsedRealtime()
        if (key == lastKey && (from == "cable") != lastByCable && now - lastAt < BOTH_WAYS_MS) return
        lastKey = key
        lastByCable = from == "cable"
        lastAt = now
        val page = player
        val auto = AaSessionProbe.active
        logger?.log("wheel $from $key -> ${if (page?.hasSong == true) "page" else if (auto != null) "Android Auto" else "nobody"}")
        page?.onWheel(key)
        if (page == null || !page.hasSong) { auto?.sendKey(key); return }
        when (key) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> page.play()
            KeyEvent.KEYCODE_MEDIA_PAUSE -> page.pause()
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> page.toggle()
            KeyEvent.KEYCODE_MEDIA_NEXT -> page.next()
            KeyEvent.KEYCODE_MEDIA_PREVIOUS -> page.previous()
        }
    }

    /** Call every second. Silent pages never take the buttons away from another player. */
    fun update(playing: Boolean, title: String, atMs: Long, durationMs: Long) {
        val session = session ?: return
        if (!playing && !session.isActive) return
        val now = SystemClock.elapsedRealtime()
        // Between two songs the page has no title; an empty one makes some cars drop the player.
        val next = Shown(playing, title.ifBlank { shown?.title ?: "YouTube" }, durationMs)
        val before = shown
        val expected = positionMs + if (before?.playing == true) now - positionAt else 0
        if (next == before && Math.abs(atMs - expected) < JUMP_MS) return
        shown = next
        positionMs = atMs
        positionAt = now
        if (before?.title != next.title || before.durationMs != next.durationMs) {
            session.setMetadata(
                MediaMetadata.Builder()
                    .putString(MediaMetadata.METADATA_KEY_TITLE, next.title)
                    .putString(MediaMetadata.METADATA_KEY_ARTIST, "YouTube")
                    .putLong(MediaMetadata.METADATA_KEY_DURATION, durationMs)
                    .build(),
            )
        }
        session.setPlaybackState(
            PlaybackState.Builder()
                .setActions(
                    PlaybackState.ACTION_PLAY or PlaybackState.ACTION_PAUSE or PlaybackState.ACTION_PLAY_PAUSE or
                        PlaybackState.ACTION_STOP or PlaybackState.ACTION_SKIP_TO_NEXT or PlaybackState.ACTION_SKIP_TO_PREVIOUS,
                )
                .setState(if (playing) PlaybackState.STATE_PLAYING else PlaybackState.STATE_PAUSED, atMs, if (playing) 1f else 0f)
                .build(),
        )
        if (!session.isActive) session.isActive = true
        if (before?.playing != playing) logger?.log("playing=$playing")
    }

    /**
     * Android moves the buttons to the app that last started a sound, so a chime from another player takes them for
     * good while a song simply goes on. When such a sound is over, a moment of silence from here brings them back.
     */
    private val otherSounds = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            val fewer = configs.size < sounds
            sounds = configs.size
            val now = SystemClock.elapsedRealtime()
            if (!fewer || shown?.playing != true || now - claimedAt < CLAIM_GAP_MS) return
            claimedAt = now
            claim()
        }
    }

    private fun claim() {
        runCatching {
            val silence = ByteArray(48_000 / 5 * 2)
            val track = AudioTrack.Builder()
                .setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
                .setAudioFormat(AudioFormat.Builder().setEncoding(AudioFormat.ENCODING_PCM_16BIT).setSampleRate(48_000).setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(silence.size)
                .build()
            main.postDelayed({ track.release() }, 1000)
            track.write(silence, 0, silence.size)
            track.play()
        }.onFailure { logger?.log("claim failed: $it") }
        logger?.log("claimed, sounds=$sounds")
    }
}
