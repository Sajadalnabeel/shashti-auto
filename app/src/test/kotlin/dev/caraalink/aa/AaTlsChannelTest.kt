package dev.caraalink.aa

import android.content.Context
import dev.caraalink.diagnostics.DiagnosticLogger
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import javax.net.ssl.SSLContext
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

class AaTlsChannelTest {

    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun `a frame from another channel inside a multi-frame video message keeps both messages whole`() {
        // Seen on a real phone: media playback status landed between a video frame's FIRST and LAST.
        val video = AaServiceDiscovery.CHANNEL_MEDIA_SINK_VIDEO
        val status = AaServiceDiscovery.CHANNEL_MEDIA_PLAYBACK_STATUS
        val head = byteArrayOf(0, 0, 1, 2, 3)
        val middle = byteArrayOf(4, 5)
        val tail = byteArrayOf(6, 7, 8)
        val statusBody = byteArrayOf(-128, 1, 9)
        val wire = ByteArrayOutputStream().apply {
            write(plain(video, AaFraming.FRAME_FIRST, head, totalSize = head.size + middle.size + tail.size))
            write(plain(status, AaFraming.FRAME_BULK, statusBody))
            write(plain(video, AaFraming.FRAME_MIDDLE, middle))
            write(plain(video, AaFraming.FRAME_LAST, tail))
        }.toByteArray()

        val context = mock(Context::class.java)
        `when`(context.getExternalFilesDir(null)).thenReturn(tmp.root)
        val channel = AaTlsChannel(
            SSLContext.getDefault().createSSLEngine(),
            DataInputStream(ByteArrayInputStream(wire)),
            ByteArrayOutputStream(),
            DiagnosticLogger(context, "test"),
        )

        val first = channel.receiveMessage()
        assertEquals(status, first.channelId)
        assertArrayEquals(statusBody, first.payload)

        val second = channel.receiveMessage()
        assertEquals(video, second.channelId)
        assertArrayEquals(head + middle + tail, second.payload)
        assertEquals(3, second.frames)
    }

    private fun plain(channelId: Int, frameType: Int, payload: ByteArray, totalSize: Int = payload.size) =
        AaFraming.frame(channelId, frameType, AaFraming.ENCRYPTION_PLAIN, AaFraming.MESSAGE_SPECIFIC, payload, totalSize)
}
