package de.fff.ccgt.audio.confidence

import de.fff.ccgt.audio.confidence.ConfidenceClass
import de.fff.ccgt.audio.confidence.ConfidenceRouter
import org.junit.Assert.assertEquals
import org.junit.Test

class ConfidenceRouterTest {

    @Test
    fun routesHighLowAndUncertainConfidence() {
        val router = ConfidenceRouter(lowThreshold = 0.55f, highThreshold = 0.85f)

        assertEquals(ConfidenceClass.LOW, router.classify(0.2f))
        assertEquals(ConfidenceClass.UNCERTAIN, router.classify(0.7f))
        assertEquals(ConfidenceClass.HIGH, router.classify(0.9f))
        assertEquals(ConfidenceClass.UNCERTAIN, router.classify(0.7f))
        assertEquals(ConfidenceClass.LOW, router.classify(0.4f))
    }

    @Test
    fun uncertainConfidenceKeepsLastDefinitiveState() {
        val router = ConfidenceRouter(initialState = ConfidenceClass.HIGH)

        assertEquals(ConfidenceClass.UNCERTAIN, router.classify(0.7f))
        assertEquals(ConfidenceClass.HIGH, router.currentState)
    }

    @Test
    fun resetRestoresInitialState() {
        val router = ConfidenceRouter(initialState = ConfidenceClass.LOW)

        router.classify(0.95f)
        router.reset()

        assertEquals(ConfidenceClass.LOW, router.currentState)
    }
}
