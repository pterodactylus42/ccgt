package de.fff.ccgt.domain.model

import org.junit.Assert.assertEquals
import org.junit.Test

class NoiseAttenuationTest {

    @Test
    fun sanitizesToSupportedRangeAndSteps() {
        assertEquals(NoiseAttenuation.MIN_PERCENT, NoiseAttenuation.sanitize(1f), 0f)
        assertEquals(10f, NoiseAttenuation.sanitize(12f), 0f)
        assertEquals(NoiseAttenuation.MAX_PERCENT, NoiseAttenuation.sanitize(99f), 0f)
    }

    @Test
    fun usesDefaultForNaN() {
        assertEquals(NoiseAttenuation.DEFAULT_PERCENT, NoiseAttenuation.sanitize(Float.NaN), 0f)
    }
}
