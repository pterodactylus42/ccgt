package com.example.vibetuner.audio.confidence

data class SpectralPeak(
    val frequencyHz: Double,
    val magnitude: Float,
    val bin: Int
)

data class FrequencyCandidate(
    val frequencyHz: Double,
    val magnitude: Float,
    val confidence: Float,
    val state: CandidateState = CandidateState.CANDIDATE
)

class FrameFeatures(
    val timestampMs: Long,
    val frameIndex: Long,
    val f0Hz: Double?,
    val yinConfidence: Float,
    val magnitudeSpectrum: FloatArray,
    val powerSpectrum: FloatArray,
    val peaks: List<SpectralPeak>,
    val candidates: List<FrequencyCandidate>
)
