# Architecture Description: Real-Time Mono Audio Pipeline with DeepFilterNet Noise Suppression, Known-Spectra Noise Estimation, and YIN Confidence Assignment

This document describes an architecture for a real-time audio pipeline that processes a mono audio stream. On Android, the captured signal is first denoised by a neural DeepFilterNet stage when 48 kHz capture is available. The analysis stage then estimates the noise portion of the signal by using already known or previously recognized spectra. Frequencies or pitch candidates with low YIN confidence are assigned to known spectra that have higher confidence. The difference between the actual input spectrum and the signal portion explained by the known spectrum is interpreted as residual noise.

---

# 1. Basic Idea

A mono audio stream is continuously divided into short time frames. For each frame, two kinds of features are computed:

1. **Spectral features**  
   For example FFT magnitude, spectral peaks, harmonic structure, and spectral envelope.

2. **Pitch features using YIN**  
   YIN provides an estimated fundamental frequency and a confidence value that indicates how reliable the pitch estimate is.

Frames or frequency candidates with high YIN confidence are treated as trustworthy signal components. They can be used to create, update, or confirm known spectra.

Frames or frequency candidates with low YIN confidence are uncertain. Instead of immediately classifying them as noise, the system tries to assign them to an already known, high-confidence spectrum. If such an assignment succeeds, the known spectrum can be used to reconstruct the expected signal component. The difference between the actual input spectrum and this reconstructed signal component is then used as the estimated noise portion.

In the Android implementation, DeepFilterNet neural noise suppression runs before spectral and pitch analysis. It removes a large part of the broadband background noise and passes a cleaner signal to the feature extractors. The known-spectra mechanism described in this document therefore operates on the denoised signal and provides additional residual-noise analysis and instrument-profile learning.

---

# 2. Overall Architecture

The pipeline can be implemented as a modular real-time processing chain:

```text
Mono Audio Input (48 kHz preferred)
       |
       v
Input Buffer / Capture
       |
       v
DeepFilterNet Noise Suppression (48 kHz path)
       |
       v
Preprocessing
       |
       v
Frame Blocker / Windowing
       |
       +-----------------------------+
       |                             |
       v                             v
FFT / Spectral Analysis          YIN Pitch Tracker
       |                             |
       v                             v
Spectral Features             Pitch + Confidence
       |                             |
       +-------------+---------------+
                     |
                     v
        Confidence Router / Frame Classifier
                     |
       +-------------+--------------+
       |                            |
       v                            v
High Confidence Path         Low Confidence Path
       |                            |
       v                            v
Known Spectra Manager        Spectrum Matcher / Assignment
       |                            |
       +-------------+--------------+
                     |
                     v
          Noise Estimator / Residual Analyzer
                     |
                     v
          Noise PSD / Noise Energy / SNR Output
                     |
                     v
Optional: Spectral Masking / Monitoring / Metadata
```

DeepFilterNet denoising is applied before preprocessing on the 48 kHz path. If the capture device does not support 48 kHz, or the model cannot be initialized, the pipeline bypasses the neural stage and processes the unfiltered signal. The downstream masking/Wiener stages in Section 17 are optional refinements, not required for basic operation.

## 2.1 DeepFilterNet Neural Noise Suppression (Android Implementation)

The Android implementation inserts a neural noise-suppression stage before the analysis chain described in this document. It is implemented by `DeepFilterNetNoiseFilter`, which wraps the bundled-model AndroidDeepFilterNet library (`io.github.kaleyravideo:android-deepfilternet:0.0.8`, class `NativeDeepFilterNet`).

```text
AudioRecordSource
       |
       v
AudioEngine
       |
       v
DeepFilterNetNoiseFilter (48 kHz, mono, PCM 16-bit)
       |
       v
AudioPipeline (preprocessing, YIN, spectral profile / residual analysis)
       |
       v
PitchReading / noise metadata
```

### 2.1.1 Signal Contract

- **Sample rate:** 48 kHz. Android capture requests 48 kHz first because DeepFilterNet requires it.
- **Channels:** mono.
- **Model boundary format:** signed 16-bit PCM, little endian.
- **Frame length:** reported by the native model; currently 480 samples (960 bytes, 10 ms at 48 kHz). The wrapper reads `frameLength` dynamically and allocates its direct `ByteBuffer` only when the model is loaded.
- **Conversion:** the filter converts the pipeline's float samples in `[-1, 1]` to PCM16, buffers them into full model frames, calls `processFrame` in place, and converts the processed PCM16 samples back to float. Partial frames remain buffered until the next capture chunk.

### 2.1.2 Model Loading and Failure Behavior

- The model loads asynchronously. While `frameLength` is not positive, the filter passes audio through unchanged so pitch detection can continue.
- If the filter cannot be created or throws during processing, `AudioEngine` disables neural filtering for the current capture session and continues with the unfiltered signal. The next session retries.
- If the capture device does not support 48 kHz, no DeepFilterNet filter is created and the pipeline runs unfiltered.

### 2.1.3 Attenuation Setting

- The attenuation limit is exposed in Settings as a discrete slider from 5% to 30% in 5% steps; the default is 10%.
- The value is persisted in DataStore. `NoiseAttenuation` clamps and snaps persisted values to the supported range and step size.
- When the model is loaded, the active filter applies attenuation changes immediately. If the model is still loading, the filter keeps the latest value pending and applies it before processing the first full frame.

### 2.1.4 Lifecycle and Threading

- `AudioEngine` creates the filter lazily on the capture thread when the first samples arrive for a supported sample rate.
- The filter is reused across start/stop cycles; `reset()` discards only the partially buffered frame.
- The filter is closed when the capture sample rate changes or when processing fails.
- `DeepFilterNetNoiseFilter` serializes `process`, attenuation updates, `reset`, and `close` with a lock because audio processing runs on the capture thread while attenuation changes arrive from the UI/main thread.
- `AudioEngine` keeps the current attenuation value so filters created later start with the configured value.

### 2.1.5 Relationship to the Known-Spectra Stage

DeepFilterNet performs broadband neural noise suppression before any pitch or spectral analysis. The known-spectra / YIN-confidence mechanism described in the following sections is an additional analysis layer in this architecture: it learns instrument spectra from confident frames, attempts to explain low-confidence content, and estimates residual noise and metadata from the denoised signal. It is not a replacement for DeepFilterNet, and DeepFilterNet is not a replacement for the known-spectra analysis.

Implementation files: `NoiseFilter.kt`, `DeepFilterNetNoiseFilter.kt`, `NoiseAttenuation.kt`, `AudioEngine.kt`, `TunerAppContainer.kt`, and `SettingsRepository.kt` / `DataStoreSettingsRepository.kt`.

---

# 3. Module Description

## 3.1 Audio Input and Buffering

The pipeline receives a mono stream, for example:

- PCM 16-bit or 32-bit float
- Sample rate: 16 kHz, 44.1 kHz, 48 kHz, or higher
- Real-time stream from an audio API, network, file stream, or microphone

The Android implementation requests 48 kHz first because DeepFilterNet requires 48 kHz. If the device cannot capture at 48 kHz, the capture layer falls back to another supported rate and bypasses neural suppression.

For real-time processing, a lock-free ring buffer can be used. The audio thread writes incoming samples into the buffer, while a processing thread reads fixed-size blocks. In the current Android implementation, `AudioRecordSource` runs a dedicated capture thread, reads mono PCM16 chunks from `AudioRecord`, and passes float samples directly to `AudioEngine`, which applies the noise filter and `AudioPipeline` on that capture thread.

Typical parameters:

```text
Sample rate:        48 kHz
Frame length:       1024 or 2048 samples
Hop size:           256 or 512 samples
Window:             Hann or square-root Hann
Latency:            approximately 10–50 ms depending on frame/hop size
```

Example:

```text
Frame size = 2048 samples @ 48 kHz  → 42.7 ms
Hop size   = 512 samples  @ 48 kHz  → 10.7 ms
```

For lower latency, a smaller frame size can be used, for example 1024 samples with a hop size of 256. For more robust pitch and spectral estimation, larger frames are usually better.

The current Android `AudioPipeline` uses 4096-sample frames with a 2048-sample hop, a Hann window, a 25 Hz high-pass filter, and a minimum RMS gate before pitch detection.

---

## 3.2 Preprocessing

In the Android implementation, DeepFilterNet (Section 2.1) has already suppressed broadband background noise before these steps. The DSP preprocessing below operates on the denoised signal.

Optional preprocessing steps can be applied before analysis:

- DC offset removal
- High-pass filtering; the Android implementation uses a 25 Hz cutoff
- Optional normalization or automatic gain control
- Optional limiter or clip protection
- Optional resampling to an internal processing sample rate

For noise estimation, a high-pass filter is often useful so that low-frequency rumble, hum, or sensor offsets do not negatively influence pitch detection.

---

## 3.3 Framing and Windowing

The continuous mono stream is divided into overlapping frames.

For each frame:

```text
x_t[n] = x[n + t * Hop]
```

where:

- `t` is the frame index
- `n` is the sample index inside the frame
- `Hop` is the offset between consecutive frames

A window function is then applied, for example:

```text
w[n] = Hann window
```

The windowed signal is:

```text
x_windowed[n] = x_t[n] * w[n]
```

If the system performs spectral reconstruction or residual-based noise subtraction, window compensation should be considered. For pure analysis, the magnitude spectrum is often sufficient.

---

## 3.4 FFT and Spectral Analysis

For each frame, an FFT is computed:

```text
X[k] = FFT(x_windowed[n])
```

From this, the following can be derived:

- Magnitude spectrum:

```text
|X[k]|
```

- Power spectrum:

```text
P[k] = |X[k]|²
```

- Log magnitude:

```text
L[k] = log(|X[k]| + ε)
```

- Optional spectral peaks
- Optional harmonic peak groups
- Optional spectral envelope, for example using cepstrum, LPC, or median filtering

The FFT bin resolution is:

```text
Δf = SampleRate / FFTSize
```

Example for 48 kHz and 2048-point FFT:

```text
Δf = 48000 / 2048 ≈ 23.4 Hz
```

For low frequencies, this resolution may be coarse. Therefore, YIN in the time domain is useful as an additional or alternative pitch estimator.

---

## 3.5 YIN Pitch Tracker

For each frame, YIN or a YIN variant is executed. In the Android implementation this runs on the DeepFilterNet-denoised signal.

YIN typically provides:

- an estimated fundamental frequency `f0`
- an error or difference measure
- a confidence value derived from that measure

A common definition is:

```text
C_yin = 1 - d'(τ_selected)
```

where `d'(τ)` is YIN’s cumulative mean normalized difference measure.

The confidence is usually limited to a range such as:

```text
C_yin ∈ [0, 1]
```

Interpretation:

```text
High C_yin    → pitch estimate is reliable
Low C_yin     → pitch estimate is uncertain, possibly due to noise,
                ambiguity, octave errors, unvoiced components,
                weak signal, or overlapping sources
```

Possible thresholds:

```text
T_low  = 0.50 to 0.65
T_high = 0.80 to 0.90
```

Example:

```text
C_yin >= 0.85   → high confidence
C_yin <= 0.60   → low confidence
0.60 < C_yin < 0.85 → uncertain / transitional
```

To avoid rapid switching between states, hysteresis is recommended:

```text
If C_yin rises above T_high → treat as high confidence.
If C_yin falls below T_low  → treat as low confidence.
```

---

# 4. Known Spectra Manager

A central component is the management of known spectra.

These known spectra can come from different sources:

1. **Statically stored reference spectra**  
   For example from a database, training data, calibration, or known sound objects.

2. **Spectra learned at runtime**  
   Spectra previously detected in frames with high YIN confidence.

3. **Hybrid approach**  
   Predefined references are updated or extended during runtime.

A known spectrum can be modeled as an object:

```text
KnownSpectrum {
    id
    f0_reference
    f0_variance
    confidence
    spectral_envelope
    harmonic_amplitudes
    noise_floor_estimate
    last_seen_timestamp
    age
    stability_score
}
```

The spectrum can be stored as a harmonic model:

```text
S_known(f) = Σ A_m * H(f - m * f0)
```

where:

- `A_m` is the amplitude of the m-th harmonic
- `H` is the spectral shape of a harmonic, for example peak width or window shape
- `f0` is the fundamental frequency

Alternatively, a known spectrum can be stored as a vector of FFT magnitudes:

```text
S_known[k] = expected magnitude at bin k
```

or as a parametric envelope:

```text
E_known(f) = spectral envelope
```

---

# 5. Confidence Router

The confidence router decides how a frame is handled based on its YIN confidence.

```text
if C_yin >= T_high:
    → High Confidence Path
elif C_yin <= T_low:
    → Low Confidence Path
else:
    → Hold / Smooth / Use previous state
```

## High Confidence Path

If the YIN confidence is high, the frame is considered reliable.

Actions:

- The estimated `f0` is treated as valid.
- The current spectrum can be used to update a known spectrum.
- A new known spectrum can be created if no matching one exists.
- The confidence of the corresponding known spectrum is increased.
- The frame can serve as a reference for later low-confidence frames.

Example:

```text
KnownSpectrum.update(
    f0_current,
    magnitude_spectrum_current,
    confidence_current
)
```

## Low Confidence Path

If the YIN confidence is low, the frame is not immediately treated as noise. Instead, the system attempts to assign the detected frequencies or uncertain pitch candidates to a known spectrum with higher confidence.

Actions:

- Extract frequency candidates.
- Compare them with existing known spectra.
- Select the best matching spectrum.
- Reconstruct the expected signal component.
- Compute the residual as the noise estimate.

---

# 6. Assigning Low YIN Confidence Frequencies to Known Spectra

This step is the core of the proposed method.

A low-confidence frame provides one or more detected frequencies:

```text
F_low = { f_i, magnitude_i, confidence_i, timestamp }
```

These frequencies may be, for example:

- uncertain `f0` candidates from YIN
- alternative pitch candidates
- dominant spectral peaks
- harmonic candidates
- candidates resulting from octave errors
- frequencies with weak temporal continuity

These candidates are compared with known spectra:

```text
KnownSpectra = { S_1, S_2, ..., S_N }
```

Each known spectrum should have a higher confidence than the current uncertain candidate, for example:

```text
C_known > C_low
```

or more strictly:

```text
C_known >= T_high
```

---

## 6.1 Matching Criteria

Assignment can be performed using a cost function.

For a low-confidence candidate `i` and a known spectrum `k`, a matching score is computed:

```text
J(i, k) =
    w_f * D_f0(i, k)
  + w_h * D_harmonic(i, k)
  + w_s * D_spectral(i, k)
  + w_t * D_temporal(i, k)
  + w_c * D_confidence(i, k)
```

Where:

### Frequency Distance

```text
D_f0(i, k) = |f_i - f0_k|
```

or in cents:

```text
D_f0_cents(i, k) = |1200 * log2(f_i / f0_k)|
```

A candidate is only accepted if the frequency difference is small enough, for example:

```text
D_f0_cents < 50 to 150 cents
```

### Harmonic Distance

If the candidate does not directly match the fundamental frequency, it may match a harmonic of a known spectrum:

```text
f_i ≈ m * f0_k
```

where `m = 1, 2, 3, ...`

The harmonic distance can be computed as:

```text
D_harmonic(i, k) = min_m |f_i - m * f0_k|
```

or normalized:

```text
D_harmonic(i, k) = min_m |f_i / (m * f0_k) - 1|
```

### Spectral Distance

The current spectrum is compared with the known spectrum.

For example, cosine distance on log magnitudes:

```text
D_spectral(i, k) = 1 - cos(L_current, L_known,k)
```

or Euclidean distance:

```text
D_spectral(i, k) = ||L_current - L_known,k||
```

or Itakura-Saito distance for power spectra:

```text
D_IS(P_current, P_known) =
    Σ [ P_current[k] / P_known[k]
        - log(P_current[k] / P_known[k])
        - 1 ]
```

### Temporal Distance

A known spectrum that was recently active is more likely to be valid:

```text
D_temporal(i, k) = exp((t_now - t_last_seen,k) / τ)
```

or simply:

```text
D_temporal(i, k) = t_now - t_last_seen,k
```

### Confidence Distance

Prefer spectra with high confidence:

```text
D_confidence(i, k) = 1 - C_known,k
```

or as a bonus term:

```text
ScoreBonus = C_known,k
```

---

## 6.2 Selecting the Best Known Spectrum

For each low-confidence candidate, the known spectrum with the lowest cost is selected:

```text
k_best = argmin_k J(i, k)
```

The assignment is only accepted if the cost is below a threshold:

```text
J(i, k_best) < T_match
```

Otherwise, the candidate is treated as unexplained and is more strongly interpreted as noise.

```text
if J(i, k_best) < T_match:
    assign f_i to KnownSpectrum k_best
else:
    mark f_i as unknown/noise candidate
```

---

## 6.3 Multiple Assignments and Conflict Resolution

If several low-confidence frequencies exist at the same time, they may be assigned to multiple known spectra.

Possible strategies:

### Greedy Assignment

Sort all possible assignments by cost and assign them one by one.

```text
while assignments available:
    take assignment with lowest cost
    if valid:
        assign
```

### Hungarian Algorithm

For optimal assignment between multiple candidates and multiple known spectra, the Hungarian algorithm can be used.

### Track-Based Assignment

Each known spectrum has a track state:

```text
TrackState {
    f0_smooth
    amplitude_smooth
    confidence_smooth
    last_seen
    velocity
}
```

Low-confidence candidates are assigned to the track whose expected `f0` trajectory matches best.

For real-time systems, a simple combination of frequency proximity, harmonic fit, and temporal stability is often sufficient.

---

# 7. Noise Estimation

This section describes the known-spectra residual analysis. In the Android implementation it runs after DeepFilterNet. The neural stage performs the initial broadband suppression; the noise estimate here is the unexplained residual used for analysis, profile learning, and noise metadata. It does not replace the DeepFilterNet denoiser.

After assignment, the noise portion is estimated from the residual between the input spectrum and the known spectrum.

## 7.1 Reconstructing the Known Signal Component

For the best-matching known spectrum `S_k`, an expected spectrum is generated:

```text
Ŝ[k_bin] = expected signal magnitude from known spectrum
```

For example:

```text
Ŝ = render(KnownSpectrum_k, f_assigned)
```

The known spectrum is adapted to the currently assigned frequency. If the candidate corresponds to a harmonic, the fundamental frequency of the known spectrum can be updated or confirmed accordingly.

Optionally, an amplitude gain is fitted:

```text
g = argmin_g Σ | |X[k]| - g * S_known[k] |²
```

Closed-form solution:

```text
g = Σ |X[k]| * S_known[k] / Σ S_known[k]²
```

More robust version:

```text
g = median( |X[k]| / (S_known[k] + ε) )
```

Then:

```text
Ŝ[k] = g * S_known[k]
```

---

## 7.2 Residual Calculation

The residual is the part of the input spectrum that is not explained by the known spectrum.

In the magnitude domain:

```text
R[k] = max(0, |X[k]| - Ŝ[k])
```

In the power domain:

```text
R_power[k] = max(0, |X[k]|² - Ŝ[k]²)
```

The residual is interpreted as the noise portion:

```text
NoiseEstimate[k] = R[k]
```

or:

```text
NoisePowerEstimate[k] = R_power[k]
```

Important:  
If a low-confidence candidate is successfully assigned to a known spectrum, the entire frame is not treated as noise. Only the unexplained remainder is estimated as noise.

---

## 7.3 Handling Unassigned Frequencies

If no assignment to a known spectrum is possible, there are several options.

### Option A: Treat Fully as Noise

```text
NoiseEstimate[k] = |X[k]|
```

or:

```text
NoisePowerEstimate[k] = |X[k]|²
```

### Option B: Treat as Unknown Signal

If the system should distinguish between noise and unknown signal, an additional state can be introduced:

```text
UNKNOWN_SIGNAL
NOISE
KNOWN_SIGNAL
```

In this case, only a portion may be treated as noise, for example based on a statistical noise floor.

### Option C: Conservative Noise Candidate

```text
NoiseEstimate[k] = α * |X[k]|
```

with `α < 1`, to reduce the risk of false classification.

---

# 8. Temporal Smoothing of the Noise Estimate

The noise estimate should be smoothed over time to avoid rapid fluctuations.

Exponential smoothing can be used:

```text
N_t[k] = β * N_{t-1}[k] + (1 - β) * R_t[k]
```

or for power:

```text
Npower_t[k] = β * Npower_{t-1}[k] + (1 - β) * Rpower_t[k]
```

The smoothing factor `β` can depend on confidence:

```text
β = β_base + (1 - C_yin) * β_conf
```

or:

```text
High β for high confidence     → noise estimate changes slowly
Low β for low confidence       → more adaptive but cautious update
```

In practice, asymmetric smoothing is often useful:

```text
if R_t[k] > N_{t-1}[k]:
    β = β_attack
else:
    β = β_release
```

with:

```text
β_attack  faster, for example 0.3 to 0.6
β_release slower, for example 0.9 to 0.995
```

Minimum statistics or recursive median smoothing can also be used to avoid underestimating the noise floor.

---

# 9. Computing Noise Energy, Noise Ratio, and SNR

From the noise estimate, frame-level metrics can be computed.

## Total Signal Energy

```text
E_signal = Σ |X[k]|²
```

## Estimated Noise Energy

```text
E_noise = Σ Npower_t[k]
```

## Noise Ratio

```text
NoiseRatio = E_noise / (E_signal + ε)
```

## SNR Estimate

```text
E_clean = max(0, E_signal - E_noise)

SNR = 10 * log10(E_clean / (E_noise + ε))
```

These values can be output as metadata or used by later processing stages.

---

# 10. State Model for Frames and Frequency Candidates

For a robust real-time implementation, a state machine can be used.

## Frame States

```text
UNKNOWN
HIGH_CONFIDENCE_SIGNAL
LOW_CONFIDENCE_CANDIDATE
ASSIGNED_TO_KNOWN_SPECTRUM
NOISE_DOMINANT
```

## Frequency Candidate States

```text
UNASSIGNED
CANDIDATE
MATCHED
CONFIRMED
REJECTED
NOISE_COMPONENT
```

Process:

```text
1. Analyze frame
2. Compute YIN confidence
3. If high confidence:
       Update known spectrum
       State = HIGH_CONFIDENCE_SIGNAL
4. If low confidence:
       Extract candidates
       Perform matching
       If match successful:
           Compute residual
           State = ASSIGNED_TO_KNOWN_SPECTRUM
       If no match:
           State = NOISE_DOMINANT or UNKNOWN
```

---

# 11. Example Algorithm per Frame

```pseudo
for each audio block:
    frame = get_next_frame()
    frame = preprocess(frame)
    frame_windowed = apply_window(frame)

    X = FFT(frame_windowed)
    magnitude = abs(X)
    power = magnitude * magnitude

    f0, yin_conf = YIN(frame)

    if yin_conf >= T_high:
        spectrum_id = KnownSpectra.find_or_create(f0, magnitude)
        KnownSpectra.update(spectrum_id, magnitude, f0, yin_conf)

        clean_estimate = KnownSpectra.render(spectrum_id, f0)
        residual = max(0, power - clean_estimate^2)

        NoisePSD.update(residual, weight_high_confidence)

    else if yin_conf <= T_low:
        candidates = extract_candidates(magnitude, f0)

        best_match = None
        best_cost = infinity

        for candidate in candidates:
            for known_spectrum in KnownSpectra:
                if known_spectrum.confidence <= yin_conf:
                    continue

                cost = matching_cost(candidate, known_spectrum)

                if cost < best_cost:
                    best_cost = cost
                    best_match = known_spectrum

        if best_match exists and best_cost < T_match:
            clean_estimate = KnownSpectra.render(best_match, candidate.f)
            residual = max(0, power - clean_estimate^2)

            NoisePSD.update(residual, weight_low_confidence)

        else:
            NoisePSD.update(power, weight_unassigned)

    else:
        // Uncertain region: continue previous estimate
        NoisePSD.hold_or_slow_update()

    noise_energy = sum(NoisePSD)
    signal_energy = sum(power)
    noise_ratio = noise_energy / signal_energy

    output(frame_metadata, noise_energy, noise_ratio)
```

---

# 12. Matching Example

Assume there is a known spectrum with high confidence:

```text
KnownSpectrum A:
    f0 = 220 Hz
    Confidence = 0.93
    Harmonic amplitudes:
        220 Hz: 1.0
        440 Hz: 0.7
        660 Hz: 0.5
        880 Hz: 0.3
```

A new frame has low YIN confidence:

```text
Current Frame:
    YIN f0 candidate = 221 Hz
    C_yin = 0.48
```

Matching:

```text
D_f0 = |221 - 220| = 1 Hz
D_cents ≈ 7.9 cents
```

If the spectral structure is also similar, the frame is assigned to `KnownSpectrum A`.

Then the expected signal component is reconstructed:

```text
Ŝ_A(f) = modeled spectrum of KnownSpectrum A at 221 Hz
```

Residual:

```text
Noise(f) = |X(f)| - |Ŝ_A(f)|
```

or in the power domain:

```text
NoisePower(f) = max(0, |X(f)|² - |Ŝ_A(f)|²)
```

The result is a noise estimate containing only the energy that is not explained by the known spectrum.

---

# 13. Handling Octave Errors and Harmonics

YIN can produce octave errors when confidence is low. Therefore, matching should not only consider the fundamental frequency.

Possible candidate checks:

```text
f_candidate = f_i

possible assignments:
    f_i ≈ f0_known
    f_i ≈ 0.5 * f0_known
    f_i ≈ 2.0 * f0_known
    f_i ≈ m * f0_known
```

Example:

```text
f_i = 440 Hz
KnownSpectrum f0 = 220 Hz
```

Then `440 Hz` can be assigned as the second harmonic of `220 Hz`:

```text
f_i ≈ 2 * 220 Hz
```

Cost:

```text
D_harmonic = |440 - 2*220| = 0 Hz
```

This allows robust assignment even when YIN’s fundamental frequency estimate is uncertain.

---

# 14. Data Structures

## Frame Features

```text
FrameFeatures {
    timestamp
    frame_index
    f0
    yin_confidence
    voiced_probability
    magnitude_spectrum
    power_spectrum
    peaks
    candidates
}
```

## Known Spectrum

```text
KnownSpectrum {
    id
    f0_mean
    f0_variance
    confidence
    spectral_envelope
    harmonic_model
    last_update_time
    last_seen_time
    stability_score
    noise_floor
    average_gain
}
```

## Assignment

```text
Assignment {
    frame_id
    candidate_frequency
    candidate_confidence
    known_spectrum_id
    matching_cost
    assigned_fundamental
    gain
    residual_spectrum
    noise_energy
}
```

## Noise Estimate

```text
NoiseEstimate {
    timestamp
    noise_psd
    noise_energy
    noise_ratio
    snr_estimate
    assigned_spectrum_id
    confidence_weight
}
```

---

# 15. Real-Time Implementation Notes

## 15.1 Threading Model

A recommended separation is:

- Audio input thread
- Processing thread
- Optional analysis/UI thread

The audio thread should not perform blocking operations.

Recommended structure:

```text
Audio Input Thread
    → writes to lock-free ring buffer

Processing Thread
    → reads fixed-size blocks
    → performs FFT, YIN, matching, noise update

Control Thread
    → manages known spectra
    → logging, visualization, parameter updates
```

### 15.1.1 Android Implementation

- `AudioRecordSource` owns a dedicated `TunerAudioCapture` thread with audio priority and reads PCM16 chunks from `AudioRecord`.
- `AudioEngine.handleSamples` applies `DeepFilterNetNoiseFilter` and then `AudioPipeline` synchronously on that capture thread.
- Filter creation, attenuation updates, and filter lifecycle are synchronized. The filter is reused across start/stop sessions and closed when the sample rate changes or processing fails.
- Pitch readings are emitted through a `MutableSharedFlow` to the ViewModel and UI.
- The DeepFilterNet native model loads asynchronously on the library's main/IO dispatchers; audio passes through unfiltered until loading completes.

## 15.2 Memory and Allocation

Dynamic memory allocation should be avoided in the real-time processing path.

Recommended:

- preallocated FFT buffers
- fixed arrays for frames and spectra
- object pool for known spectra
- lock-free FIFO for messages
- reusable residual buffers
- one reusable direct PCM buffer per active DeepFilterNet filter, allocated once the model frame length is known

## 15.3 Computational Complexity

The main costs come from:

- DeepFilterNet neural inference (one frame every 10 ms at 48 kHz)
- FFT
- YIN
- matching against known spectra
- noise update

If `N` is the number of known spectra, matching cost per frame is roughly:

```text
O(N * C)
```

where `C` is the number of candidates.

For real-time operation, the number of known spectra can be limited, for example:

```text
max_known_spectra = 8, 16, or 32
```

Alternatively, preselection by frequency can be used:

```text
only spectra with |f0_known - f_candidate| < f_max_delta
```

---

# 16. Suggested Initial Parameters

A possible starting configuration:

```text
Sample rate:            48000 Hz
FFT size:               2048
Hop size:               512
Window:                 Hann

DeepFilterNet (Android):
Sample rate:            48000 Hz
Frame length:           480 samples (960 bytes, 10 ms)
Attenuation range:      5 to 30 percent, step 5 percent
Default attenuation:    10 percent

Current Android AudioPipeline:
Frame size:             4096 samples
Hop size:               2048 samples
Window:                 Hann
High-pass cutoff:       25 Hz

YIN f0 min:             60 Hz
YIN f0 max:             2000 Hz

T_low:                  0.55
T_high:                 0.85
T_match:                calibrate depending on cost function

Frequency gate:         ±50 to ±150 cents
Harmonic tolerance:     ±3 to ±10 Hz or ±1 to 3 %

Noise smoothing β:      0.7 to 0.95
Attack β:               0.3 to 0.6
Release β:              0.9 to 0.995

Known spectrum timeout: 500 ms to 3000 ms
Max known spectra:      16 or 32
```

These values should be adapted depending on the application, signal type, and latency requirements.

---

# 17. Optional Extensions

DeepFilterNet (Section 2.1) is the neural denoiser implemented in the Android app. The following extensions can be added downstream of the residual analysis or used as alternatives during experimentation.

## 17.1 Spectral Masking

From the noise estimate, a time-frequency mask can be derived:

```text
M[k] = Ŝ[k]² / (Ŝ[k]² + Npower[k] + ε)
```

This mask can be used for denoising:

```text
X_clean[k] = M[k] * X[k]
```

## 17.2 Wiener-Filter-Based Noise Reduction

Using estimated noise power and signal power:

```text
G[k] = max(0, 1 - Npower[k] / |X[k]|²)

X_denoised[k] = G[k] * X[k]
```

## 17.3 Integration with Machine Learning

The Android app already uses an ML-based neural denoiser (DeepFilterNet) ahead of the analysis chain. In addition, the known spectrum library can be extended by a machine-learning model that provides further classification, for example:

- Speech
- Music
- Tone
- Noise
- Impulse
- Unknown

The YIN confidence can be used as an additional feature.

---

# 18. Summary

In the Android implementation, the captured mono stream is first processed by DeepFilterNet when 48 kHz capture is available. The attenuation limit is configurable from 5% to 30% in 5% steps; if the model or 48 kHz path is unavailable, the signal continues unfiltered. The following summary describes the analysis stage that runs on the denoised signal.

The proposed analysis architecture works as follows:

1. A mono stream is split into frames in real time.
2. For each frame, the FFT spectrum and YIN pitch confidence are computed.
3. Frames with high YIN confidence are used to create or update known spectra.
4. Frequencies or pitch candidates with low YIN confidence are not immediately treated as noise.
5. They are compared with already known high-confidence spectra.
6. Assignment is based on frequency proximity, harmonic structure, spectral similarity, and temporal stability.
7. If a match is found, the expected signal component is reconstructed from the known spectrum.
8. The noise portion is estimated from the residual between the input spectrum and the reconstructed known spectrum.
9. If no match is found, the corresponding portion is treated more strongly as noise or unknown signal.
10. The noise estimate is smoothed over time and can be output as noise PSD, noise energy, noise ratio, or SNR.

This approach enables robust real-time noise estimation, especially in situations where YIN has low confidence due to noise, weak pitch, or short-term disturbances, but where the signal can still be related to an already known high-confidence spectrum.