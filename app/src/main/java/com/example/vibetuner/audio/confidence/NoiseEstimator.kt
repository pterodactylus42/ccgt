package com.example.vibetuner.audio.confidence

import kotlin.math.log10

class NoiseEstimator(
    private val binCount: Int,
    private val betaAttack: Float = DEFAULT_BETA_ATTACK,
    private val betaRelease: Float = DEFAULT_BETA_RELEASE,
    private val confidenceInfluence: Float = DEFAULT_CONFIDENCE_INFLUENCE
) {

    init {
        require(binCount > 0) { "binCount must be positive" }
        require(betaAttack.isFinite() && betaAttack in 0f..1f) {
            "betaAttack must be within 0..1"
        }
        require(betaRelease.isFinite() && betaRelease in 0f..1f) {
            "betaRelease must be within 0..1"
        }
        require(confidenceInfluence.isFinite() && confidenceInfluence in 0f..1f) {
            "confidenceInfluence must be within 0..1"
        }
    }

    private val noisePsd = FloatArray(binCount)
    private var initialized = false

    val isInitialized: Boolean
        get() = initialized

    fun update(residualPower: FloatArray, confidence: Float, weight: Float = 1f) {
        require(residualPower.size == binCount) {
            "residualPower must contain $binCount bins"
        }
        val safeConfidence = if (confidence.isFinite()) {
            confidence.coerceIn(0f, 1f)
        } else {
            0f
        }
        val safeWeight = if (weight.isFinite()) {
            weight.coerceIn(0f, 1f)
        } else {
            0f
        }

        if (!initialized) {
            for (bin in 0 until binCount) {
                noisePsd[bin] = residualPower[bin].coerceAtLeast(0f)
            }
            initialized = true
            return
        }
        if (safeWeight <= 0f) return

        for (bin in 0 until binCount) {
            val target = residualPower[bin].coerceAtLeast(0f)
            val beta = if (target > noisePsd[bin]) betaAttack else betaRelease
            val adjustedBeta = (
                beta + (1f - beta) * safeConfidence * confidenceInfluence
                ).coerceIn(0f, 0.999f)
            val alpha = (1f - adjustedBeta) * safeWeight
            noisePsd[bin] += (target - noisePsd[bin]) * alpha
        }
    }

    fun hold() {
    }

    fun reset() {
        noisePsd.fill(0f)
        initialized = false
    }

    fun psdSnapshot(): FloatArray = noisePsd.copyOf()

    fun estimate(
        signalPower: FloatArray,
        timestampMs: Long,
        frameIndex: Long,
        state: FrameState,
        confidence: Float,
        confidenceWeight: Float,
        assignedSpectrumId: Long?,
        assignedFundamentalHz: Double?,
        matchingCost: Double?
    ): NoiseEstimate {
        require(signalPower.size == binCount) {
            "signalPower must contain $binCount bins"
        }

        var signalEnergy = 0.0
        var noiseEnergy = 0.0
        for (bin in 0 until binCount) {
            signalEnergy += signalPower[bin].coerceAtLeast(0f)
            noiseEnergy += noisePsd[bin]
        }

        val signalEnergyFloat = signalEnergy.toFloat()
        val noiseEnergyFloat = noiseEnergy.toFloat()
        val noiseRatio = (noiseEnergy / (signalEnergy + ENERGY_EPSILON)).toFloat()
        val cleanEnergy = (signalEnergy - noiseEnergy).coerceAtLeast(0.0)
        val snrDb = (
            10.0 * log10((cleanEnergy + ENERGY_EPSILON) / (noiseEnergy + ENERGY_EPSILON))
            ).toFloat()

        return NoiseEstimate(
            timestampMs = timestampMs,
            frameIndex = frameIndex,
            state = state,
            confidence = confidence,
            confidenceWeight = confidenceWeight,
            noisePsd = noisePsd.copyOf(),
            noiseEnergy = noiseEnergyFloat,
            signalEnergy = signalEnergyFloat,
            noiseRatio = noiseRatio,
            snrDb = snrDb,
            assignedSpectrumId = assignedSpectrumId,
            assignedFundamentalHz = assignedFundamentalHz,
            matchingCost = matchingCost
        )
    }

    companion object {
        const val DEFAULT_BETA_ATTACK = 0.45f
        const val DEFAULT_BETA_RELEASE = 0.95f
        const val DEFAULT_CONFIDENCE_INFLUENCE = 0.2f
        private const val ENERGY_EPSILON = 1e-12
    }
}
