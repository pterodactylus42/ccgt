package de.fff.ccgt.audio.noise

import com.kaleyra.noise_filter.DeepFilterNet
import de.fff.ccgt.domain.model.NoiseAttenuation
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer

class DeepFilterNetNoiseFilterTest {

    @Test
    fun passesSamplesThroughUntilModelIsLoaded() {
        val engine = FakeDeepFilterNet(reportedFrameLength = -1L)
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)
        val input = FloatArray(480) { 0.5f }

        val output = filter.process(input)

        assertArrayEquals(input, output, 0f)
        assertEquals(0, engine.processCalls)

        engine.markLoaded()
        val filtered = filter.process(input)

        assertEquals(480, filtered.size)
        assertEquals(1, engine.processCalls)
    }

    @Test
    fun buffersPartialFramesUntilAFullFrameIsAvailable() {
        val engine = FakeDeepFilterNet()
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        assertEquals(0, filter.process(FloatArray(479)).size)
        assertEquals(0, engine.processCalls)

        assertEquals(480, filter.process(FloatArray(1)).size)
        assertEquals(1, engine.processCalls)
    }

    @Test
    fun preservesSampleCountAcrossUnevenChunks() {
        val engine = FakeDeepFilterNet()
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)
        val chunkSizes = listOf(192, 333, 480, 1000, 17, 999, 480)
        var consumed = 0
        var produced = 0

        for (size in chunkSizes) {
            produced += filter.process(FloatArray(size) { 0.25f }).size
            consumed += size
        }

        assertEquals((consumed / 480) * 480, produced)
        assertEquals(consumed / 480, engine.processCalls)
    }

    @Test
    fun clampsSamplesBeforeConversion() {
        val engine = FakeDeepFilterNet(transform = { it })
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        val output = filter.process(floatArrayOf(2f, -2f) + FloatArray(478))

        assertEquals(1f, output[0], 0.001f)
        assertEquals(-1f, output[1], 0.001f)
    }

    @Test
    fun appliesEngineProcessingPerFrame() {
        val engine = FakeDeepFilterNet(transform = { (it / 2).toShort() })
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        val output = filter.process(FloatArray(480) { 0.5f })

        assertEquals(480, output.size)
        assertEquals(0.25f, output[0], 0.001f)
        assertEquals(0.25f, output[479], 0.001f)
    }

    @Test
    fun appliesAttenuationLimitAfterModelLoads() {
        val engine = FakeDeepFilterNet(reportedFrameLength = -1L)
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        filter.setAttenuationLimitPercent(15f)
        assertTrue(engine.attenuationUpdates.isEmpty())

        engine.markLoaded()
        filter.process(FloatArray(480) { 0.1f })

        assertEquals(listOf(15f), engine.attenuationUpdates)
    }

    @Test
    fun appliesAttenuationLimitImmediatelyWhenModelIsLoaded() {
        val engine = FakeDeepFilterNet()
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        filter.process(FloatArray(480) { 0.1f })
        filter.setAttenuationLimitPercent(25f)

        assertEquals(
            listOf(NoiseAttenuation.DEFAULT_PERCENT, 25f),
            engine.attenuationUpdates
        )
    }

    @Test
    fun resetDropsBufferedSamples() {
        val engine = FakeDeepFilterNet()
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        filter.process(FloatArray(200))
        filter.reset()

        assertEquals(0, filter.process(FloatArray(279)).size)
        assertEquals(480, filter.process(FloatArray(201)).size)
    }

    @Test
    fun releasesEngineOnClose() {
        val engine = FakeDeepFilterNet()
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        filter.close()

        assertTrue(engine.released)
        assertArrayEquals(FloatArray(3) { 0.5f }, filter.process(FloatArray(3) { 0.5f }), 0f)
    }

    @Test
    fun releasesEngineWhenClosedBeforeModelLoads() {
        val engine = FakeDeepFilterNet(reportedFrameLength = -1L)
        val filter = DeepFilterNetNoiseFilter(engine, 48_000)

        filter.close()
        assertFalse(engine.released)

        engine.markLoaded()
        assertTrue(engine.released)
    }

    @Test
    fun rejectsUnsupportedSampleRate() {
        assertThrows(IllegalArgumentException::class.java) {
            DeepFilterNetNoiseFilter(FakeDeepFilterNet(), 44_100)
        }
    }

    private class FakeDeepFilterNet(
        private var reportedFrameLength: Long = 960L,
        private val transform: (Short) -> Short = { (it / 2).toShort() }
    ) : DeepFilterNet {
        var released = false
            private set
        var processCalls = 0
            private set
        val attenuationUpdates = mutableListOf<Float>()
        private var loadedCallback: ((DeepFilterNet) -> Unit)? = null

        override val frameLength: Long
            get() = reportedFrameLength

        override fun setAttenuationLimit(thresholdDb: Float): Boolean {
            if (reportedFrameLength <= 0) return false
            attenuationUpdates += thresholdDb
            return true
        }

        override fun setPostFilterBeta(beta: Float): Boolean = true

        override fun processFrame(inputFrame: ByteBuffer): Float {
            processCalls++
            for (index in 0 until inputFrame.capacity() / 2) {
                val byteIndex = index * 2
                val low = inputFrame.get(byteIndex).toInt() and 0xFF
                val high = inputFrame.get(byteIndex + 1).toInt() and 0xFF
                val sample = ((high shl 8) or low).toShort()
                val processed = transform(sample).toInt()
                inputFrame.put(byteIndex, (processed and 0xFF).toByte())
                inputFrame.put(byteIndex + 1, ((processed shr 8) and 0xFF).toByte())
            }
            return 1f
        }

        override fun release() {
            if (reportedFrameLength > 0) {
                released = true
            }
        }

        override fun onModelLoaded(block: (DeepFilterNet) -> Unit) {
            if (reportedFrameLength > 0) {
                block(this)
            } else {
                loadedCallback = block
            }
        }

        fun markLoaded() {
            reportedFrameLength = 960L
            loadedCallback?.invoke(this)
            loadedCallback = null
        }
    }
}
