package de.fff.ccgt.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import android.os.Process

class AudioRecordSource(
    private val frameSize: Int = DEFAULT_FRAME_SIZE,
    private val profile: AudioCaptureProfile = AudioCaptureProfile.fromDeviceValues(null, null)
) : AudioSource {

    init {
        require(frameSize > 0) { "frameSize must be positive" }
    }

    private val captureChunkFrames =
        profile.preferredBufferFrames?.coerceIn(1, frameSize) ?: frameSize

    private val lock = Any()
    @Volatile
    private var running = false
    private var worker: Thread? = null
    @Volatile
    private var activeRecord: AudioRecord? = null

    override fun start(onSamples: (FloatArray, Int) -> Unit, onError: (Throwable) -> Unit): Boolean {
        synchronized(lock) {
            if (running) return true
            running = true
            worker = Thread(
                { captureLoop(onSamples, onError) },
                "TunerAudioCapture"
            ).apply {
                priority = Thread.MAX_PRIORITY
                start()
            }
        }
        return true
    }

    @SuppressLint("MissingPermission")
    private fun captureLoop(
        onSamples: (FloatArray, Int) -> Unit,
        onError: (Throwable) -> Unit
    ) {
        Process.setThreadPriority(Process.THREAD_PRIORITY_AUDIO)
        var record: AudioRecord? = null
        try {
            val opened = openAudioRecord()
            val openedRecord = opened.first
            val sampleRateHz = opened.second
            record = openedRecord
            activeRecord = openedRecord
            openedRecord.startRecording()
            if (openedRecord.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                error("AudioRecord did not enter recording state")
            }

            val shortBuffer = ShortArray(captureChunkFrames)
            while (running) {
                val read = openedRecord.read(shortBuffer, 0, shortBuffer.size, AudioRecord.READ_BLOCKING)
                if (read > 0) {
                    val samples = FloatArray(read) { index ->
                        shortBuffer[index].toFloat() / PCM_16BIT_SCALE
                    }
                    onSamples(samples, sampleRateHz)
                } else if (read < 0) {
                    error("AudioRecord read failed with code $read")
                }
            }
        } catch (throwable: Throwable) {
            if (running) {
                onError(throwable)
            }
        } finally {
            if (activeRecord === record) {
                activeRecord = null
            }
            runCatching { record?.stop() }
            runCatching { record?.release() }
        }
    }

    private fun openAudioRecord(): Pair<AudioRecord, Int> {
        for (sampleRateHz in profile.sampleRatesHz) {
            val minBufferSize = AudioRecord.getMinBufferSize(
                sampleRateHz,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            if (minBufferSize <= 0) continue

            val deviceBufferSize =
                (profile.preferredBufferFrames ?: 0) * BYTES_PER_SAMPLE * BUFFER_HEADROOM
            val bufferSize = maxOf(
                minBufferSize,
                frameSize * BYTES_PER_SAMPLE * BUFFER_HEADROOM,
                deviceBufferSize
            )
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(sampleRateHz)
                .setChannelMask(AudioFormat.CHANNEL_IN_MONO)
                .build()

            @SuppressLint("MissingPermission")
            val record = runCatching {
                AudioRecord.Builder()
                    .setAudioSource(MediaRecorder.AudioSource.MIC)
                    .setAudioFormat(format)
                    .setBufferSizeInBytes(bufferSize)
                    .build()
            }.getOrNull()

            if (record != null && record.state == AudioRecord.STATE_INITIALIZED) {
                return record to sampleRateHz
            }
            record?.release()
        }
        error("No supported microphone audio configuration")
    }

    override fun stop() {
        val thread = synchronized(lock) {
            if (!running) return
            running = false
            val currentWorker = worker
            worker = null
            currentWorker
        }

        runCatching { activeRecord?.stop() }
        thread?.interrupt()
        if (thread != null && thread !== Thread.currentThread()) {
            try {
                thread.join(STOP_JOIN_TIMEOUT_MS)
            } catch (_: InterruptedException) {
                Thread.currentThread().interrupt()
            }
        }
    }

    companion object {
        const val DEFAULT_FRAME_SIZE = 4096
        private const val PCM_16BIT_SCALE = 32_768f
        private const val BYTES_PER_SAMPLE = 2
        private const val BUFFER_HEADROOM = 2
        private const val STOP_JOIN_TIMEOUT_MS = 500L
    }
}
