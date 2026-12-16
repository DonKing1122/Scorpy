package com.scorpy.app.domain.call

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAudioCodecTest {

    private val callId = "b".repeat(32)
    private val pcm = ByteArray(CALL_FRAME_BYTES) { index -> (index % 127).toByte() }

    @Test
    fun `audio frame round trip keeps call id and pcm`() {
        val packet = CallAudioCodec.encode(callId, pcm)

        assertEquals(CallAudioCodec.PACKET_SIZE, packet.size)
        assertTrue(CallAudioCodec.isAudioPacket(packet))
        val decoded = CallAudioCodec.decode(packet)
        assertTrue(decoded != null)
        assertEquals(callId, decoded!!.callId)
        assertTrue(pcm.contentEquals(decoded.pcm))
    }

    @Test
    fun `damaged or foreign packets are rejected`() {
        val packet = CallAudioCodec.encode(callId, pcm)
        val wrongMagic = packet.copyOf().also { it[0] = 0x00 }
        val wrongLength = packet.copyOf(packet.size - 1)
        val badCallId = packet.copyOf().also { it[5] = 0x20 }
        val text = "scorpy:v1|call_invite|$callId".encodeToByteArray()

        assertNull(CallAudioCodec.decode(wrongMagic))
        assertNull(CallAudioCodec.decode(wrongLength))
        assertNull(CallAudioCodec.decode(badCallId))
        assertFalse(CallAudioCodec.isAudioPacket(text))
        assertNull(CallAudioCodec.decode(text))
        assertNull(CallWireCodec.decode(packet))
    }

    @Test
    fun `format constants match a 20 ms frame at 8 kHz`() {
        assertEquals(160, CALL_FRAME_BYTES / 2)
        assertEquals(CALL_FRAME_DURATION_MS, (CALL_FRAME_BYTES / 2) * 1000 / CALL_SAMPLE_RATE)
    }
}
