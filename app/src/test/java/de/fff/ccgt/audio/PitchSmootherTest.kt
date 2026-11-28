package de.fff.ccgt.audio

import de.fff.ccgt.audio.PitchSmoother
import de.fff.ccgt.domain.model.PitchReading
import org.junit.Assert.assertEquals
import org.junit.Test

class PitchSmootherTest {

    @Test
    fun returnsMedianOfRecentReadings() {
        val smoother = PitchSmoother()

        smoother.smooth(PitchReading(440.0, 0.9f))
        smoother.smooth(PitchReading(441.0, 0.9f))
        val result = smoother.smooth(PitchReading(439.0, 0.9f))

        assertEquals(440.0, result.frequencyHz, 0.0001)
    }

    @Test
    fun rejectsSingleOutlier() {
        val smoother = PitchSmoother()

        smoother.smooth(PitchReading(440.0, 0.9f))
        smoother.smooth(PitchReading(440.0, 0.9f))
        val result = smoother.smooth(PitchReading(880.0, 0.9f))

        assertEquals(440.0, result.frequencyHz, 0.0001)
    }

    @Test
    fun resetClearsHistory() {
        val smoother = PitchSmoother()
        smoother.smooth(PitchReading(440.0, 0.9f))
        smoother.smooth(PitchReading(440.0, 0.9f))
        smoother.smooth(PitchReading(440.0, 0.9f))

        smoother.reset()
        val result = smoother.smooth(PitchReading(330.0, 0.9f))

        assertEquals(330.0, result.frequencyHz, 0.0001)
    }

    @Test
    fun keepsLatestConfidence() {
        val smoother = PitchSmoother()

        smoother.smooth(PitchReading(440.0, 0.5f))
        smoother.smooth(PitchReading(440.0, 0.6f))
        val result = smoother.smooth(PitchReading(440.0, 0.95f))

        assertEquals(0.95f, result.confidence, 0.0001f)
    }
}
