package com.example.vibetuner.audio.spectral

import com.example.vibetuner.domain.tuning.CentCalculator
import kotlin.math.abs
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

class InMemorySpectralProfileStore(
    override val goodSampleMinConfidence: Float = DEFAULT_GOOD_SAMPLE_MIN_CONFIDENCE,
    private val similarityToleranceCents: Double = DEFAULT_SIMILARITY_TOLERANCE_CENTS,
    private val maxProfiles: Int = DEFAULT_MAX_PROFILES
) : SpectralProfiler {

    init {
        require(goodSampleMinConfidence.isFinite() && goodSampleMinConfidence in 0f..1f) {
            "goodSampleMinConfidence must be within 0..1"
        }
        require(similarityToleranceCents.isFinite() && similarityToleranceCents > 0.0) {
            "similarityToleranceCents must be positive and finite"
        }
        require(maxProfiles > 0) { "maxProfiles must be positive" }
    }

    private val lock = Any()
    private val profilesById = LinkedHashMap<Long, SpectralProfile>()
    private val mutableCollectedProfiles = MutableStateFlow<List<SpectralProfile>>(emptyList())
    private var nextProfileId = 0L
    private var cachedTransform: SpectralTransform? = null

    override val collectedProfiles: StateFlow<List<SpectralProfile>> =
        mutableCollectedProfiles.asStateFlow()

    override fun record(
        samples: FloatArray,
        sampleRateHz: Int,
        frequencyHz: Double,
        confidence: Float
    ) {
        if (samples.isEmpty() || sampleRateHz <= 0) return
        if (!frequencyHz.isFinite() || frequencyHz <= 0.0) return
        if (!confidence.isFinite() || confidence < goodSampleMinConfidence) return

        synchronized(lock) {
            val transform = transformFor(samples.size)
            val magnitudes = transform.analyze(samples).magnitudes()
            if (!normalize(magnitudes)) return

            val nearest = nearestProfile(frequencyHz)
            val canMerge = nearest != null &&
                distanceCents(nearest.value.frequencyHz, frequencyHz) <= similarityToleranceCents
            val compatible = canMerge &&
                nearest.value.sampleRateHz == sampleRateHz &&
                nearest.value.fftSize == transform.fftSize

            val key: Long
            val profile: SpectralProfile
            if (canMerge && compatible) {
                key = nearest.key
                profile = merge(nearest.value, magnitudes, frequencyHz)
            } else {
                if (canMerge) {
                    profilesById.remove(nearest.key)
                }
                key = nextProfileId++
                profile = SpectralProfile(
                    frequencyHz = frequencyHz,
                    sampleRateHz = sampleRateHz,
                    fftSize = transform.fftSize,
                    magnitudes = magnitudes,
                    sampleCount = 1
                )
            }
            profilesById[key] = profile
            evictOldestProfiles()
            publishCollectedProfiles()
        }
    }

    override fun findProfile(frequencyHz: Double): SpectralProfile? {
        if (!frequencyHz.isFinite() || frequencyHz <= 0.0) return null

        synchronized(lock) {
            val nearest = nearestProfile(frequencyHz) ?: return null
            return nearest.value.takeIf {
                distanceCents(it.frequencyHz, frequencyHz) <= similarityToleranceCents
            }
        }
    }

    override fun reset() {
        synchronized(lock) {
            profilesById.clear()
            nextProfileId = 0L
            publishCollectedProfiles()
        }
    }

    private fun transformFor(sampleCount: Int): SpectralTransform {
        val fftSize = nextPowerOfTwo(sampleCount)
        val cached = cachedTransform
        if (cached != null && cached.fftSize == fftSize) return cached
        return SpectralTransform(fftSize).also { cachedTransform = it }
    }

    private fun nearestProfile(frequencyHz: Double): Map.Entry<Long, SpectralProfile>? {
        var nearest: Map.Entry<Long, SpectralProfile>? = null
        var nearestDistance = Double.MAX_VALUE
        for (entry in profilesById.entries) {
            val distance = distanceCents(entry.value.frequencyHz, frequencyHz)
            if (distance < nearestDistance) {
                nearest = entry
                nearestDistance = distance
            }
        }
        return nearest
    }

    private fun merge(
        existing: SpectralProfile,
        newMagnitudes: FloatArray,
        frequencyHz: Double
    ): SpectralProfile {
        val sampleCount = existing.sampleCount + 1
        val mergedMagnitudes = FloatArray(existing.magnitudes.size) { index ->
            (existing.magnitudes[index] * existing.sampleCount + newMagnitudes[index]) / sampleCount
        }
        normalize(mergedMagnitudes)
        val mergedFrequency =
            (existing.frequencyHz * existing.sampleCount + frequencyHz) / sampleCount
        return SpectralProfile(
            frequencyHz = mergedFrequency,
            sampleRateHz = existing.sampleRateHz,
            fftSize = existing.fftSize,
            magnitudes = mergedMagnitudes,
            sampleCount = sampleCount
        )
    }

    private fun evictOldestProfiles() {
        val iterator = profilesById.keys.iterator()
        while (profilesById.size > maxProfiles && iterator.hasNext()) {
            iterator.next()
            iterator.remove()
        }
    }

    private fun publishCollectedProfiles() {
        mutableCollectedProfiles.value = profilesById.values.sortedBy { it.frequencyHz }
    }

    private fun normalize(magnitudes: FloatArray): Boolean {
        var peak = 0f
        for (magnitude in magnitudes) {
            if (magnitude > peak) peak = magnitude
        }
        if (peak <= 0f) return false
        for (index in magnitudes.indices) {
            magnitudes[index] /= peak
        }
        return true
    }

    private fun distanceCents(firstFrequencyHz: Double, secondFrequencyHz: Double): Double =
        abs(CentCalculator.centsBetween(firstFrequencyHz, secondFrequencyHz))

    companion object {
        const val DEFAULT_GOOD_SAMPLE_MIN_CONFIDENCE = 0.9f
        const val DEFAULT_SIMILARITY_TOLERANCE_CENTS = 50.0
        const val DEFAULT_MAX_PROFILES = 96
    }
}
