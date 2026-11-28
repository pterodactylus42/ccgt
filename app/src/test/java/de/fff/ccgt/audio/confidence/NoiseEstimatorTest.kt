package de.fff.ccgt.audio.confidence

import de.fff.ccgt.audio.confidence.FrameState
import de.fff.ccgt.audio.confidence.NoiseEstimator
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NoiseEstimatorTest {

    @Test
    fun computesMetricsFromInitialEstimate() {
        val estimator = NoiseEstimator(binCount = 4)
        estimator.update(floatArrayOf(1f, 2f, 3f, 4f), confidence = 0.5f)

        val estimate = estimator.estimate(
            signalPower = floatArrayOf(4f, 4f, 4f, 4f),
            timestampMs = 0L,
            frameIndex = 0L,
            state = FrameState.NOISE_DOMINANT,
            confidence = 0.5f,
            confidenceWeight = 1f,
            assignedSpectrumId = null,
            assignedFundamentalHz = null,
            matchingCost = null
        )

        assertEquals(10f, estimate.noiseEnergy, 1e-4f)
        assertEquals(16f, estimate.signalEnergy, 1e-4f)
        assertEquals(0.625f, estimate.noiseRatio, 1e-4f)
        assertEquals(-2.2185f, estimate.snrDb, 1e-2f)
    }

    @Test
    fun attackUpdatesFasterThanRelease() {
        val estimator = NoiseEstimator(
            binCount = 1,
            betaAttack = 0.2f,
            betaRelease = 0.98f,
            confidenceInfluence = 0f
        )
        estimator.update(floatArrayOf(1f), confidence = 0f, weight = 1f)
        estimator.update(floatArrayOf(3f), confidence = 0f, weight = 1f)
        val afterAttack = estimator.psdSnapshot()[0]

        estimator.update(floatArrayOf(1f), confidence = 0f, weight = 1f)
        val afterRelease = estimator.psdSnapshot()[0]

        assertEquals(2.6f, afterAttack, 1e-4f)
        assertEquals(2.568f, afterRelease, 1e-4f)
        assertTrue(afterRelease < afterAttack)
    }

    @Test
    fun holdKeepsCurrentEstimate() {
        val estimator = NoiseEstimator(binCount = 2)
        estimator.update(floatArrayOf(0.5f, 1.5f), confidence = 0.5f)
        val before = estimator.psdSnapshot()

        estimator.hold()

        assertArrayEquals(before, estimator.psdSnapshot(), 0f)
    }

    @Test
    fun resetClearsEstimate() {
        val estimator = NoiseEstimator(binCount = 2)
        estimator.update(floatArrayOf(0.5f, 1.5f), confidence = 0.5f)
        assertTrue(estimator.isInitialized)

        estimator.reset()

        assertFalse(estimator.isInitialized)
        assertArrayEquals(FloatArray(2), estimator.psdSnapshot(), 0f)
    }
}
