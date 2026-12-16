package com.scorpy.app.domain.call

import java.nio.charset.StandardCharsets

/** Voice call audio format: 8 kHz, mono, 16-bit PCM. */
const val CALL_SAMPLE_RATE = 8000

/** One 20 ms audio frame at [CALL_SAMPLE_RATE]: 160 samples × 2 bytes. */
const val CALL_FRAME_BYTES = 320
const val CALL_FRAME_DURATION_MS = 20

/**
 * Binary packet for one voice frame: two-byte magic `SA`, the 32-character call id in ASCII,
 * then [CALL_FRAME_BYTES] bytes of PCM. The call id lets the receiver drop frames from a stale
 * or different call.
 */
object CallAudioCodec {
    const val CALL_ID_LENGTH = 32
    const val PACKET_SIZE = 2 + CALL_ID_LENGTH + CALL_FRAME_BYTES

    private const val MAGIC_FIRST: Byte = 0x53 // S
    private const val MAGIC_SECOND: Byte = 0x41 // A
    private val CALL_ID_PATTERN = Regex("[A-Za-z0-9_-]{32}")

    data class AudioFrame(val callId: String, val pcm: ByteArray)

    fun encode(callId: String, pcm: ByteArray): ByteArray {
        require(CALL_ID_PATTERN.matches(callId)) { "callId must be 32 letters, digits, '_' or '-'" }
        require(pcm.size == CALL_FRAME_BYTES) { "pcm frame must be $CALL_FRAME_BYTES bytes" }
        val out = ByteArray(PACKET_SIZE)
        out[0] = MAGIC_FIRST
        out[1] = MAGIC_SECOND
        callId.toByteArray(StandardCharsets.US_ASCII).copyInto(out, 2)
        pcm.copyInto(out, 2 + CALL_ID_LENGTH)
        return out
    }

    /** True when the bytes look like an audio packet, even if the content is damaged. */
    fun isAudioPacket(bytes: ByteArray): Boolean =
        bytes.size == PACKET_SIZE && bytes[0] == MAGIC_FIRST && bytes[1] == MAGIC_SECOND

    fun decode(bytes: ByteArray): AudioFrame? {
        if (!isAudioPacket(bytes)) return null
        val callId = String(bytes, 2, CALL_ID_LENGTH, StandardCharsets.US_ASCII)
        if (!CALL_ID_PATTERN.matches(callId)) return null
        val pcm = bytes.copyOfRange(2 + CALL_ID_LENGTH, PACKET_SIZE)
        return AudioFrame(callId = callId, pcm = pcm)
    }
}
