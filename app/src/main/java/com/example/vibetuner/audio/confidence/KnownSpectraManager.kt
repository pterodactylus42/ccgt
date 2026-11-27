package com.example.vibetuner.audio.confidence

import com.example.vibetuner.domain.tuning.CentCalculator
import kotlin.math.abs
import kotlin.math.min

class KnownSpectraManager(
    private val sampleRateHz: Int,
    private val fftSize: Int,
    private val maxSpectra: Int = DEFAULT_MAX_SPECTRA,
    private val mergeToleranceCents: Double = DEFAULT_MERGE_TOLERANCE_CENTS,
    private val staleTimeoutMs: Long = DEFAULT_STALE_TIMEOUT_MS,
    private val maxHarmonics: Int = HarmonicModel.DEFAULT_MAX_HARMONICS
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(fftSize >= 2 && fftSize and (fftSize - 1) == 0) {
            "fftSize must be a power of two of at least 2"
        }
        require(maxSpectra > 0) { "maxSpectra must be positive" }
        require(mergeToleranceCents.isFinite() && mergeToleranceCents > 0.0) {
            "mergeToleranceCents must be positive and finite"
        }
        require(staleTimeoutMs > 0) { "staleTimeoutMs must be positive" }
        require(maxHarmonics > 0) { "maxHarmonics must be positive" }
    }

    private val binCount = fftSize / 2 + 1
    private val knownSpectra = ArrayList<KnownSpectrum>(maxSpectra)
    private var nextId = 0L

    val spectra: List<KnownSpectrum>
        get() = knownSpectra

    val size: Int
        get() = knownSpectra.size

    fun findOrCreate(
        f0Hz: Double,
        magnitude: FloatArray,
        confidence: Float,
        timestampMs: Long
    ): KnownSpectrum {
        require(f0Hz.isFinite() && f0Hz > 0.0) { "f0Hz must be positive and finite" }
        evictStale(timestampMs)

        val nearest = findNearest(f0Hz)
        if (nearest != null && distanceCents(nearest.f0Hz, f0Hz) <= mergeToleranceCents) {
            return nearest
        }
        return create(f0Hz, magnitude, confidence, timestampMs)
    }

    fun update(
        spectrum: KnownSpectrum,
        f0Hz: Double,
        magnitude: FloatArray,
        confidence: Float,
        timestampMs: Long
    ) {
        spectrum.update(f0Hz, magnitude, confidence, timestampMs)
    }

    fun record(
        f0Hz: Double,
        magnitude: FloatArray,
        confidence: Float,
        timestampMs: Long
    ): KnownSpectrum {
        val spectrum = findOrCreate(f0Hz, magnitude, confidence, timestampMs)
        spectrum.update(f0Hz, magnitude, confidence, timestampMs)
        return spectrum
    }

    fun markSeen(spectrumId: Long, timestampMs: Long) {
        knownSpectra.firstOrNull { spectrum -> spectrum.id == spectrumId }
            ?.markSeen(timestampMs)
    }

    fun activeSpectra(timestampMs: Long): List<KnownSpectrum> {
        evictStale(timestampMs)
        return knownSpectra
    }

    fun evictStale(timestampMs: Long) {
        val iterator = knownSpectra.iterator()
        while (iterator.hasNext()) {
            val spectrum = iterator.next()
            if (timestampMs - spectrum.lastSeenMs > staleTimeoutMs) {
                iterator.remove()
            }
        }
    }

    fun reset() {
        knownSpectra.clear()
        nextId = 0L
    }

    private fun create(
        f0Hz: Double,
        magnitude: FloatArray,
        confidence: Float,
        timestampMs: Long
    ): KnownSpectrum {
        if (knownSpectra.size >= maxSpectra) {
            evictWeakest()
        }

        val amplitudes = HarmonicModel.analyze(
            magnitude = magnitude,
            f0Hz = f0Hz,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize,
            maxHarmonics = maxHarmonics
        )
        val envelope = FloatArray(binCount)
        val peak = peakMagnitude(magnitude)
        if (peak > 0f) {
            val size = min(envelope.size, magnitude.size)
            for (index in 0 until size) {
                envelope[index] = magnitude[index] / peak
            }
        }

        val spectrum = KnownSpectrum(
            id = nextId++,
            f0Hz = f0Hz,
            f0Variance = 0.0,
            confidence = if (confidence.isFinite()) confidence.coerceIn(0f, 1f) else 0f,
            harmonicAmplitudes = amplitudes,
            spectralEnvelope = envelope,
            noiseFloorEstimate = HarmonicModel.estimateNoiseFloor(magnitude),
            lastSeenMs = timestampMs,
            lastUpdateMs = timestampMs,
            stabilityScore = 0.5f,
            averageGain = peak,
            sampleCount = 0,
            sampleRateHz = sampleRateHz,
            fftSize = fftSize
        )
        knownSpectra += spectrum
        return spectrum
    }

    private fun findNearest(frequencyHz: Double): KnownSpectrum? {
        var nearest: KnownSpectrum? = null
        var nearestDistance = Double.MAX_VALUE
        for (spectrum in knownSpectra) {
            val distance = distanceCents(spectrum.f0Hz, frequencyHz)
            if (distance < nearestDistance) {
                nearest = spectrum
                nearestDistance = distance
            }
        }
        return nearest
    }

    private fun evictWeakest() {
        if (knownSpectra.isEmpty()) return
        var weakestIndex = 0
        for (index in 1 until knownSpectra.size) {
            val candidate = knownSpectra[index]
            val weakest = knownSpectra[weakestIndex]
            if (
                candidate.confidence < weakest.confidence ||
                (candidate.confidence == weakest.confidence &&
                    candidate.lastSeenMs < weakest.lastSeenMs)
            ) {
                weakestIndex = index
            }
        }
        knownSpectra.removeAt(weakestIndex)
    }

    private fun peakMagnitude(magnitude: FloatArray): Float {
        var peak = 0f
        for (value in magnitude) {
            if (value > peak) peak = value
        }
        return peak
    }

    private fun distanceCents(firstFrequencyHz: Double, secondFrequencyHz: Double): Double =
        abs(CentCalculator.centsBetween(firstFrequencyHz, secondFrequencyHz))

    companion object {
        const val DEFAULT_MAX_SPECTRA = 16
        const val DEFAULT_MERGE_TOLERANCE_CENTS = 50.0
        const val DEFAULT_STALE_TIMEOUT_MS = 3000L
    }
}
