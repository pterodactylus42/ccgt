package de.fff.ccgt.audio.noise

import com.kaleyra.noise_filter.DeepFilterNet
import de.fff.ccgt.domain.model.NoiseAttenuation
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DeepFilterNetNoiseFilter(
    private val engine: DeepFilterNet,
    sampleRateHz: Int,
    initialAttenuationLimitPercent: Float = NoiseAttenuation.DEFAULT_PERCENT
) : NoiseFilter {

    init {
        require(sampleRateHz == SAMPLE_RATE_HZ) {
            "DeepFilterNet requires a $SAMPLE_RATE_HZ Hz sample rate"
        }
    }

    private val lock = Any()
    private var frameSamples = 0
    private var frameBuffer: ByteBuffer? = null
    private var bufferedSamples = 0
    private var attenuationLimitPercent =
        NoiseAttenuation.sanitize(initialAttenuationLimitPercent)
    private var attenuationApplied = false
    private var closed = false

    override fun process(samples: FloatArray): FloatArray {
        if (samples.isEmpty()) return samples

        synchronized(lock) {
            if (closed) return samples
            val samplesPerFrame = resolveFrameSamples() ?: return samples
            val buffer = frameBuffer ?: return samples

            val output = FloatArray(samples.size + samplesPerFrame)
            var outputCount = 0
            for (sample in samples) {
                buffer.putShort(toPcm16(sample))
                bufferedSamples++
                if (bufferedSamples == samplesPerFrame) {
                    buffer.flip()
                    engine.processFrame(buffer)
                    for (index in 0 until samplesPerFrame) {
                        output[outputCount++] =
                            buffer.getShort(index * BYTES_PER_SAMPLE) / PCM_16BIT_SCALE
                    }
                    buffer.clear()
                    bufferedSamples = 0
                }
            }
            return if (outputCount == 0) EMPTY_SAMPLES else output.copyOf(outputCount)
        }
    }

    override fun setAttenuationLimitPercent(percent: Float) {
        val sanitized = NoiseAttenuation.sanitize(percent)
        synchronized(lock) {
            attenuationLimitPercent = sanitized
            if (!closed && attenuationApplied) {
                attenuationApplied = engine.setAttenuationLimit(sanitized)
            }
        }
    }

    override fun reset() {
        synchronized(lock) {
            frameBuffer?.clear()
            bufferedSamples = 0
        }
    }

    override fun close() {
        synchronized(lock) {
            if (closed) return
            closed = true
            frameBuffer = null
            bufferedSamples = 0
            engine.onModelLoaded { loaded ->
                if (closed) {
                    loaded.release()
                }
            }
            engine.release()
        }
    }

    private fun resolveFrameSamples(): Int? {
        if (frameSamples > 0) {
            applyPendingAttenuation()
            return frameSamples
        }
        val frameBytes = engine.frameLength
        if (frameBytes <= 0 || frameBytes % BYTES_PER_SAMPLE != 0L) return null
        val samplesPerFrame = frameBytes / BYTES_PER_SAMPLE
        if (samplesPerFrame <= 0 || samplesPerFrame > MAX_FRAME_SAMPLES) return null
        frameSamples = samplesPerFrame.toInt()
        frameBuffer = ByteBuffer.allocateDirect(frameBytes.toInt()).order(ByteOrder.LITTLE_ENDIAN)
        applyPendingAttenuation()
        return frameSamples
    }

    private fun applyPendingAttenuation() {
        if (!attenuationApplied) {
            attenuationApplied = engine.setAttenuationLimit(attenuationLimitPercent)
        }
    }

    private fun toPcm16(sample: Float): Short =
        (sample.coerceIn(-1f, 1f) * PCM_16BIT_MAX).toInt().toShort()

    companion object {
        const val SAMPLE_RATE_HZ = 48_000
        const val DEFAULT_ATTENUATION_LIMIT_PERCENT = NoiseAttenuation.DEFAULT_PERCENT
        private const val BYTES_PER_SAMPLE = 2
        private const val PCM_16BIT_SCALE = 32_768f
        private const val PCM_16BIT_MAX = 32_767f
        private const val MAX_FRAME_SAMPLES = 4_096
        private val EMPTY_SAMPLES = FloatArray(0)
    }
}
