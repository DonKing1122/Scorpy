package com.scorpy.app.data.call

/**
 * Microphone capture and speaker playback for a voice call.
 * Frames are mono 16-bit PCM of [com.scorpy.app.domain.call.CALL_FRAME_BYTES] bytes.
 */
interface CallAudioEngine {
    val isRunning: Boolean

    /** Starts capture and playback. Throws when the microphone permission is missing or audio fails. */
    fun start(onFrame: (ByteArray) -> Unit)

    fun stop()
    fun setMuted(muted: Boolean)
    fun setSpeakerOn(speakerOn: Boolean)

    /** Plays one received PCM frame. */
    fun play(frame: ByteArray)
}
