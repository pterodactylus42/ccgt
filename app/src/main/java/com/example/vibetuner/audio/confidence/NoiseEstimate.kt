package com.example.vibetuner.audio.confidence

data class NoiseEstimate(
    val timestampMs: Long,
    val frameIndex: Long,
    val state: FrameState,
    val confidence: Float,
    val confidenceWeight: Float,
    val noisePsd: FloatArray,
    val noiseEnergy: Float,
    val signalEnergy: Float,
    val noiseRatio: Float,
    val snrDb: Float,
    val assignedSpectrumId: Long?,
    val assignedFundamentalHz: Double?,
    val matchingCost: Double?
)
