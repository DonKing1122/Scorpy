package com.scorpy.app.data.call

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioDeviceInfo
import android.media.AudioFocusRequest
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import android.os.Build
import androidx.core.content.ContextCompat
import com.scorpy.app.domain.call.CALL_FRAME_BYTES
import com.scorpy.app.domain.call.CALL_SAMPLE_RATE
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * AudioRecord + AudioTrack implementation for calls.
 *
 * Capture runs on its own thread and emits fixed 20 ms frames. Playback writes frames to a
 * streaming AudioTrack with a small buffer. Echo cancellation and noise suppression are enabled
 * when the device supports them. The audio mode is switched to communication and restored after.
 */
@Singleton
class AndroidCallAudioEngine @Inject constructor(
    @ApplicationContext private val context: Context,
) : CallAudioEngine {

    private val audioManager: AudioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private val lock = Any()

    @Volatile
    private var running = false

    @Volatile
    private var muted = false

    @Volatile
    private var speakerOn = false

    @Volatile
    private var frameSink: ((ByteArray) -> Unit)? = null

    private var record: AudioRecord? = null
    private var track: AudioTrack? = null
    private var captureThread: Thread? = null
    private var echoCanceler: AcousticEchoCanceler? = null
    private var noiseSuppressor: NoiseSuppressor? = null
    private var focusRequest: AudioFocusRequest? = null
    private var previousAudioMode: Int = AudioManager.MODE_NORMAL

    override val isRunning: Boolean
        get() = running

    @SuppressLint("MissingPermission")
    override fun start(onFrame: (ByteArray) -> Unit) {
        synchronized(lock) {
            if (running) {
                frameSink = onFrame
                return
            }
            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) !=
                PackageManager.PERMISSION_GRANTED
            ) {
                throw SecurityException("RECORD_AUDIO permission is required for calls")
            }
            val recordMin = AudioRecord.getMinBufferSize(
                CALL_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            if (recordMin <= 0) throw IllegalStateException("AudioRecord is not available")

            val newRecord = AudioRecord(
                MediaRecorder.AudioSource.VOICE_COMMUNICATION,
                CALL_SAMPLE_RATE,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(recordMin, CALL_FRAME_BYTES * 8),
            )
            if (newRecord.state != AudioRecord.STATE_INITIALIZED) {
                newRecord.release()
                throw IllegalStateException("AudioRecord did not initialize")
            }

            val trackMin = AudioTrack.getMinBufferSize(
                CALL_SAMPLE_RATE,
                AudioFormat.CHANNEL_OUT_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
            )
            val newTrack = AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                        .build(),
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(CALL_SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                        .build(),
                )
                .setBufferSizeInBytes(maxOf(trackMin.coerceAtLeast(0), CALL_FRAME_BYTES * 8))
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
            if (newTrack.state != AudioTrack.STATE_INITIALIZED) {
                newTrack.release()
                newRecord.release()
                throw IllegalStateException("AudioTrack did not initialize")
            }

            previousAudioMode = audioManager.mode
            runCatching { audioManager.mode = AudioManager.MODE_IN_COMMUNICATION }
            requestFocusLocked()

            echoCanceler = runCatching {
                if (AcousticEchoCanceler.isAvailable()) {
                    AcousticEchoCanceler.create(newRecord.audioSessionId)?.apply { enabled = true }
                } else {
                    null
                }
            }.getOrNull()
            noiseSuppressor = runCatching {
                if (NoiseSuppressor.isAvailable()) {
                    NoiseSuppressor.create(newRecord.audioSessionId)?.apply { enabled = true }
                } else {
                    null
                }
            }.getOrNull()

            muted = false
            speakerOn = false
            frameSink = onFrame
            record = newRecord
            track = newTrack
            try {
                newRecord.startRecording()
                newTrack.play()
            } catch (error: Exception) {
                releaseLocked()
                throw error
            }
            running = true
            applyRoutingLocked()
            captureThread = Thread({ captureLoop(newRecord) }, "scorpy-call-audio").also { it.start() }
        }
    }

    override fun stop() {
        val thread: Thread?
        synchronized(lock) {
            if (!running && record == null && track == null) return
            running = false
            frameSink = null
            thread = captureThread
            captureThread = null
            releaseLocked()
            muted = false
            speakerOn = false
        }
        if (thread != null && thread !== Thread.currentThread()) {
            runCatching { thread.join(400) }
        }
    }

    override fun setMuted(muted: Boolean) {
        this.muted = muted
    }

    override fun setSpeakerOn(speakerOn: Boolean) {
        synchronized(lock) {
            this.speakerOn = speakerOn
            if (running) applyRoutingLocked()
        }
    }

    override fun play(frame: ByteArray) {
        if (frame.size != CALL_FRAME_BYTES || !running) return
        val currentTrack = synchronized(lock) { track } ?: return
        runCatching {
            currentTrack.write(frame, 0, frame.size, AudioTrack.WRITE_BLOCKING)
        }
    }

    private fun captureLoop(audioRecord: AudioRecord) {
        val buffer = ByteArray(CALL_FRAME_BYTES)
        while (running && !Thread.currentThread().isInterrupted) {
            val read = runCatching { audioRecord.read(buffer, 0, CALL_FRAME_BYTES) }.getOrDefault(-1)
            if (read < 0) break
            if (read != CALL_FRAME_BYTES) continue
            if (!muted) frameSink?.invoke(buffer.copyOf())
        }
    }

    private fun releaseLocked() {
        val oldRecord = record
        val oldTrack = track
        record = null
        track = null
        runCatching { oldRecord?.stop() }
        runCatching { oldTrack?.stop() }
        runCatching { echoCanceler?.release() }
        runCatching { noiseSuppressor?.release() }
        echoCanceler = null
        noiseSuppressor = null
        runCatching { oldRecord?.release() }
        runCatching { oldTrack?.release() }
        abandonFocusLocked()
        runCatching { audioManager.mode = previousAudioMode }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching { audioManager.clearCommunicationDevice() }
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isSpeakerphoneOn = false }
        }
    }

    private fun applyRoutingLocked() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                if (speakerOn) {
                    val speaker = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) audioManager.setCommunicationDevice(speaker)
                } else {
                    audioManager.clearCommunicationDevice()
                }
            }
        } else {
            @Suppress("DEPRECATION")
            runCatching { audioManager.isSpeakerphoneOn = speakerOn }
        }
    }

    private fun requestFocusLocked() {
        val attributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
            .build()
        val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attributes)
            .setAcceptsDelayedFocusGain(false)
            .setOnAudioFocusChangeListener { }
            .build()
        focusRequest = request
        runCatching { audioManager.requestAudioFocus(request) }
    }

    private fun abandonFocusLocked() {
        focusRequest?.let { request ->
            runCatching { audioManager.abandonAudioFocusRequest(request) }
        }
        focusRequest = null
    }
}
