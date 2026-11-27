package com.example.vibetuner.audio.confidence

import com.example.vibetuner.audio.PitchDetector
import com.example.vibetuner.audio.SignalPreprocessor
import com.example.vibetuner.audio.YinPitchDetector

class ConfidenceAudioPipeline(
    private val sampleRateHz: Int,
    private val fftSize: Int = DEFAULT_FFT_SIZE,
    private val hopSize: Int = DEFAULT_HOP_SIZE,
    private val preprocessor: SignalPreprocessor = SignalPreprocessor(sampleRateHz),
    private val detector: PitchDetector = YinPitchDetector(
        minFrequencyHz = DEFAULT_MIN_F0_HZ,
        maxFrequencyHz = DEFAULT_MAX_F0_HZ,
        returnLowConfidenceEstimates = true
    ),
    private val router: ConfidenceRouter = ConfidenceRouter(),
    val knownSpectra: KnownSpectraManager = KnownSpectraManager(sampleRateHz, fftSize),
    private val matcher: SpectrumMatcher = SpectrumMatcher(sampleRateHz, fftSize),
    private val candidateExtractor: CandidateExtractor = CandidateExtractor(sampleRateHz, fftSize),
    private val noiseEstimator: NoiseEstimator = NoiseEstimator(fftSize / 2 + 1),
    private val matchThreshold: Double = DEFAULT_MATCH_THRESHOLD,
    private val highConfidenceWeight: Float = DEFAULT_HIGH_CONFIDENCE_WEIGHT,
    private val lowConfidenceWeight: Float = DEFAULT_LOW_CONFIDENCE_WEIGHT,
    private val unassignedWeight: Float = DEFAULT_UNASSIGNED_WEIGHT
) {

    init {
        require(sampleRateHz > 0) { "sampleRateHz must be positive" }
        require(fftSize >= 2 && fftSize and (fftSize - 1) == 0) {
            "fftSize must be a power of two of at least 2"
        }
        require(hopSize in 1..fftSize) { "hopSize must be within 1..fftSize" }
        require(matchThreshold.isFinite() && matchThreshold > 0.0) {
            "matchThreshold must be positive and finite"
        }
        require(highConfidenceWeight.isFinite() && highConfidenceWeight in 0f..1f) {
            "highConfidenceWeight must be within 0..1"
        }
        require(lowConfidenceWeight.isFinite() && lowConfidenceWeight in 0f..1f) {
            "lowConfidenceWeight must be within 0..1"
        }
        require(unassignedWeight.isFinite() && unassignedWeight in 0f..1f) {
            "unassignedWeight must be within 0..1"
        }
    }

    private val binCount = fftSize / 2 + 1
    private val analyzer = ReusableSpectrumAnalyzer(fftSize)
    private val frame = FloatArray(fftSize)
    private val analysisBuffer = FloatArray(fftSize)
    private val magnitude = FloatArray(binCount)
    private val power = FloatArray(binCount)
    private val residualPower = FloatArray(binCount)
    private var filledSamples = 0
    private var frameIndex = 0L
    private var lastFrameState = FrameState.UNKNOWN

    fun process(samples: FloatArray): List<NoiseEstimate?> {
        if (samples.isEmpty()) return emptyList()

        val results = ArrayList<NoiseEstimate?>(1)
        var offset = 0
        while (offset < samples.size) {
            val copyCount = minOf(fftSize - filledSamples, samples.size - offset)
            samples.copyInto(
                destination = frame,
                destinationOffset = filledSamples,
                startIndex = offset,
                endIndex = offset + copyCount
            )
            filledSamples += copyCount
            offset += copyCount

            if (filledSamples == fftSize) {
                val timestampMs = frameIndex * hopSize * 1000L / sampleRateHz
                results += analyzeFrame(timestampMs)
                frameIndex++
                frame.copyInto(
                    destination = frame,
                    destinationOffset = 0,
                    startIndex = hopSize,
                    endIndex = fftSize
                )
                filledSamples = fftSize - hopSize
            }
        }
        return results
    }

    fun reset(clearKnownSpectra: Boolean = false) {
        filledSamples = 0
        frameIndex = 0L
        lastFrameState = FrameState.UNKNOWN
        preprocessor.reset()
        router.reset()
        noiseEstimator.reset()
        if (clearKnownSpectra) {
            knownSpectra.reset()
        }
    }

    private fun analyzeFrame(timestampMs: Long): NoiseEstimate? {
        frame.copyInto(analysisBuffer)
        if (!preprocessor.process(analysisBuffer)) return null

        analyzer.analyze(analysisBuffer, magnitude, power)
        val reading = detector.detect(analysisBuffer, sampleRateHz)
        val confidence = if (reading != null && reading.confidence.isFinite()) {
            reading.confidence.coerceIn(0f, 1f)
        } else {
            0f
        }
        val f0Hz = reading?.frequencyHz
        val confidenceClass = router.classify(confidence)

        var state = FrameState.UNKNOWN
        var assignedSpectrumId: Long? = null
        var assignedFundamentalHz: Double? = null
        var matchingCost: Double? = null
        var confidenceWeight = 0f

        when (confidenceClass) {
            ConfidenceClass.HIGH -> {
                if (f0Hz == null || !f0Hz.isFinite() || f0Hz <= 0.0) {
                    fillResidualFromPower()
                    noiseEstimator.update(residualPower, confidence, unassignedWeight)
                    state = FrameState.NOISE_DOMINANT
                    confidenceWeight = unassignedWeight
                } else {
                    val spectrum = knownSpectra.record(
                        f0Hz = f0Hz,
                        magnitude = magnitude,
                        confidence = confidence,
                        timestampMs = timestampMs
                    )
                    val shape = spectrum.renderShape(f0Hz)
                    val gain = HarmonicModel.fitGain(magnitude, shape)
                    subtractSignal(shape, gain)
                    noiseEstimator.update(residualPower, confidence, highConfidenceWeight)
                    state = FrameState.HIGH_CONFIDENCE_SIGNAL
                    assignedSpectrumId = spectrum.id
                    assignedFundamentalHz = f0Hz
                    confidenceWeight = highConfidenceWeight
                }
            }

            ConfidenceClass.LOW -> {
                val candidates = candidateExtractor.extract(magnitude, f0Hz, confidence)
                val match = findBestMatch(candidates, timestampMs)
                if (match != null && match.cost <= matchThreshold) {
                    knownSpectra.markSeen(match.spectrum.id, timestampMs)
                    val shape = match.spectrum.renderShape(match.assignedFundamentalHz)
                    subtractSignal(shape, match.gain)
                    noiseEstimator.update(residualPower, confidence, lowConfidenceWeight)
                    state = FrameState.ASSIGNED_TO_KNOWN_SPECTRUM
                    assignedSpectrumId = match.spectrum.id
                    assignedFundamentalHz = match.assignedFundamentalHz
                    matchingCost = match.cost
                    confidenceWeight = lowConfidenceWeight
                } else {
                    fillResidualFromPower()
                    noiseEstimator.update(residualPower, confidence, unassignedWeight)
                    state = FrameState.NOISE_DOMINANT
                    matchingCost = match?.cost
                    confidenceWeight = unassignedWeight
                }
            }

            ConfidenceClass.UNCERTAIN -> {
                noiseEstimator.hold()
                state = lastFrameState
            }
        }

        lastFrameState = state
        return noiseEstimator.estimate(
            signalPower = power,
            timestampMs = timestampMs,
            frameIndex = frameIndex,
            state = state,
            confidence = confidence,
            confidenceWeight = confidenceWeight,
            assignedSpectrumId = assignedSpectrumId,
            assignedFundamentalHz = assignedFundamentalHz,
            matchingCost = matchingCost
        )
    }

    private fun findBestMatch(
        candidates: List<FrequencyCandidate>,
        timestampMs: Long
    ): SpectrumMatch? {
        if (candidates.isEmpty()) return null
        val spectra = knownSpectra.activeSpectra(timestampMs)
        if (spectra.isEmpty()) return null

        var bestMatch: SpectrumMatch? = null
        for (candidate in candidates) {
            val match = matcher.match(candidate, magnitude, spectra, timestampMs) ?: continue
            if (bestMatch == null || match.cost < bestMatch.cost) {
                bestMatch = match
            }
        }
        return bestMatch
    }

    private fun subtractSignal(shape: FloatArray, gain: Float) {
        for (bin in 0 until binCount) {
            val signalMagnitude = shape[bin] * gain
            residualPower[bin] = (
                power[bin] - signalMagnitude * signalMagnitude
                ).coerceAtLeast(0f)
        }
    }

    private fun fillResidualFromPower() {
        power.copyInto(residualPower)
    }

    companion object {
        const val DEFAULT_FFT_SIZE = 2048
        const val DEFAULT_HOP_SIZE = 512
        const val DEFAULT_MIN_F0_HZ = 60.0
        const val DEFAULT_MAX_F0_HZ = 2000.0
        const val DEFAULT_MATCH_THRESHOLD = 0.8
        const val DEFAULT_HIGH_CONFIDENCE_WEIGHT = 0.8f
        const val DEFAULT_LOW_CONFIDENCE_WEIGHT = 0.5f
        const val DEFAULT_UNASSIGNED_WEIGHT = 0.9f
    }
}
