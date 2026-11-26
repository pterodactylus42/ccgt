Here is the complete architecture documentation, translated into English and merged into a single document. I have also cleaned up two ASCII diagrams that were malformed in the earlier drafts (Chapters 3 and 5) so they render correctly.

---

# Architecture Documentation — CCGT: Confidence-Calibrated Gradient Tuner (Android)

**Version:** 0.1
**Template:** Based on arc42
**Status:** Draft for review
**Scope:** Version 1 (MVP) — native Android, offline-first, chromatic tuning

---

## Table of Contents

1. [Introduction and Goals](#1-introduction-and-goals)
2. [Constraints](#2-constraints)
3. [Context and Scope](#3-context-and-scope)
4. [Solution Strategy](#4-solution-strategy)
5. [Building Block View](#5-building-block-view)
6. [Runtime View](#6-runtime-view)
7. [Deployment View](#7-deployment-view)
8. [Cross-Cutting Concepts](#8-cross-cutting-concepts)
9. [Architecture Decisions](#9-architecture-decisions)
10. [Quality Requirements](#10-quality-requirements)
11. [Risks and Technical Debt](#11-risks-and-technical-debt)
12. [Glossary](#12-glossary)

---

## 1. Introduction and Goals

### 1.1 Requirements Overview

The app is a mobile application for Android that helps musicians tune their instruments quickly, reliably, and intuitively.

It uses the device's built-in microphone, captures the audio signal locally, detects the pitch of the played note, and visually indicates whether the note is too flat, too sharp, or sufficiently in tune.

The app is designed as a **chromatic tuner**. This means it is not restricted to fixed instrument presets but maps the detected sound to the nearest chromatic note.

The app's core functionality is fully usable offline. No network access and no backend are required.

### 1.2 Quality Goals

The most important quality goals of the app are:

1. **High detection accuracy**
   - With a clear, sufficiently loud, monophonic signal, the app should detect pitch stably and precisely.
   - Target: minimal deviation of the displayed cent values, ideally within ±1–3 cents under good conditions.

2. **Low latency and smooth feedback**
   - The detected pitch should be displayed with minimal delay.
   - Visual feedback must be calm, comprehensible, and free of heavy flickering.

3. **Ease of use**
   - The app should be immediately understandable for beginners.
   - Advanced users should obtain a reliable tuning result quickly.
   - The most important information must be recognizable at a glance: note, deviation, and tuning status.

4. **Offline capability**
   - Core functionality must be fully usable without an internet connection.
   - No server or network resources may be required for tuning.

5. **Privacy through local processing**
   - Audio data is processed exclusively on the device.
   - No recording, storage, or transmission of audio content without explicit functional necessity.

6. **Robustness under real-world conditions**
   - The app should handle typical ambient noise, varying microphone quality, and varying volume levels as stably as possible.
   - When detection is uncertain, the app must not pretend to have a stable result.

7. **Energy efficiency**
   - Audio processing should be resource-efficient.
   - The app should not drain the battery excessively.

### 1.3 Stakeholders

| Stakeholder | Interest |
|---|---|
| Musicians | Fast, precise, reliable instrument tuning |
| Beginners | Comprehensible visual feedback without technical overload |
| Advanced musicians | Precise cent display and stable pitch feedback |
| Product owners | Clear focus on core functionality and clean scoping of future extensions |
| Development | Maintainable, testable architecture with clearly separated audio and domain logic |
| QA / Testing | Reproducible pitch and tuning logic, automatable tests of business logic |
| Privacy / Data protection | Local audio processing without unnecessary data collection or transmission |
| App store operations | Compliance with platform policies, especially microphone permission and privacy |

### 1.4 Goals

In its first version, the app pursues the following goals:

- Enable instrument tuning via the built-in microphone of an Android device.
- Detect the pitch of a played, predominantly monophonic note.
- Map the detected frequency to the nearest chromatic note.
- Visually display the deviation from the target note, e.g., via needle, bar, or color representation.
- Indicate whether the note is too flat, too sharp, or within an acceptable tolerance range.
- Provide core functionality offline, requiring no internet connection.
- Ship as a native Android application.
- Maintain an architecture that permits later extensions without fundamentally changing core logic.
- Process audio locally and in a privacy-friendly manner.
- Remain intuitively usable with minimal onboarding effort.

### 1.5 Non-Goals

The following features and characteristics are explicitly out of scope for the first version:

- No support for additional platforms such as iOS, web, or desktop in version 1.
- No instrument-specific presets such as guitar, bass, or ukulele in the first version.
- No automatic detection of a specific string or instrument mode.
- No polyphonic detection of chords or multi-voice signals.
- No audio recording or export functionality.
- No metronome functionality.
- No practice features, learning modules, or training statistics.
- No user accounts.
- No cloud synchronization.
- No backend for core functionality.
- No transmission of audio data to external services.
- No replacement for a professional studio tuner in all acoustic extreme situations.

---

## 2. Constraints

### 2.1 Technical Constraints

#### Platform and Ecosystem
- **Target platform:** Native Android app.
- **Language:** Kotlin as the primary language (current standard for native Android development).
- **UI framework:** Modern Android architecture components, preferably Jetpack Compose for declarative UI (alternatively classic Android Views).
- **Minimum Android version:** Define a realistic minimum version (e.g., Android 8.0 / API level 26) to use modern audio APIs without supporting extremely old devices.

#### Audio Processing
- **Microphone access:** The app requires the `RECORD_AUDIO` permission to use the hardware microphone.
- **Audio API:** Use of native Android audio APIs (e.g., `AudioRecord`) or specialized libraries (such as *Oboe*) to achieve the lowest possible latency (low-latency audio).
- **Real-time requirements:** Audio processing must run in real time (or near real time) on a background thread to avoid blocking the UI (ANRs).
- **Audio focus:** The app must integrate with Android's audio focus management. If a call is received or another app plays audio, the tuner must react (pause/stop).

#### Hardware Fragmentation
- **Microphone quality:** The app must cope with widely varying microphone quality across Android devices.
- **Audio hardware:** Different hardware sample rates and buffer sizes must be queried at runtime and supported.

#### Resources and Performance
- **CPU and battery consumption:** Continuous audio capture and digital signal processing (DSP) are computationally intensive. Algorithms must be highly optimized to avoid excessive battery drain.
- **Storage footprint:** The app should keep a lean installation size (APK/AAB), since no large external assets or ML models are strictly required.

#### Offline-First
- **No network dependency:** Core functionality must not require an active internet connection.
- **No mandatory backend:** Version 1 has no server architecture the app depends on.

### 2.2 Organizational Constraints

#### Documentation and Architecture
- **Documentation standard:** Architecture is documented using the **arc42 template**.
- **Decision making:** Important technical and architectural decisions are recorded as **Architecture Decision Records (ADRs)** (see Chapter 9).
- **Version control:** Source code is versioned in a Git repository.

#### Development Process and Release
- **Store deployment:** Distribution occurs primarily via the **Google Play Store**.
- **Build process:** The build process must use standardized Android build tooling (Gradle).
- **Extensibility:** The architecture must allow later features (e.g., instrument presets, metronome, premium features) to be added modularly without rewriting the core audio pipeline.

### 2.3 Legal and Regulatory Constraints

#### Privacy
- **Local processing:** Audio data is processed only transiently in memory (RAM) for frequency analysis.
- **No storage:** No audio recordings are stored on the device.
- **No transmission:** No audio data is transmitted to servers, cloud services, or third parties.
- **Transparency:** Microphone usage must be transparent to the user (e.g., through a visual indication that the microphone is active; from Android 12 onward the system typically shows a green indicator icon).

#### Store Policies (Google Play)
- **Permission policy:** Requesting the `RECORD_AUDIO` permission must comply with Google Play policies for sensitive permissions. The app must clearly explain in the store listing and, where applicable, in a privacy policy document why the microphone is strictly required for the core functionality (tuning).
- **Data safety section:** The Google Play "Data safety" section must be completed correctly (no data collection, no data sharing).

#### Accessibility
- The app should observe basic Android accessibility guidelines (e.g., sufficient contrast, scalable font sizes, screen reader support for navigation, even though the tuning visualization itself is primarily graphical).

---

## 3. Context and Scope

The context defines the boundaries of the tuner app and shows how it interacts with its environment. Because the app is designed as an offline-first application, there are no external server or cloud systems. Interaction is limited to the physical environment, the user, and the local Android operating system.

### 3.1 Business Context

The business context describes the app's interaction with domain-level actors and the physical world.

**Actors and elements:**
1. **Musician (user):** Operates the app (start/stop, settings such as A4 reference frequency) and reads the visual feedback.
2. **Musical instrument:** The physical sound source. The instrument produces sound waves that the app interprets as input data.

#### Business Context Diagram

```text
        +----------------------+
        |      Musician        |
        +-----+----------+-----+
              |          ^
   plays and  |          |  reads visual feedback
   adjusts    |          |  (note, cents, status)
              v          |
     +----------------+  |
     |   Instrument   |  |
     | (sound source) |  |
     +--------+-------+  |
              |          |
     sound    |          |
     waves    v          |
     +----------------+  |
     |   Microphone   |  |
     +--------+-------+  |
              |          |
              v          |
   +---------------------------+
   |        Tuner App          |
   |     (system boundary)     |
   +-------------+-------------+
                 |
                 v
        +------------------+
        |  Display / UI    |
        +------------------+
```

**Description of business interfaces:**

| Actor / Element | Direction | Purpose of interaction |
|---|---|---|
| **Musician** | Input | Starts the tuning process, selects settings (e.g., calibration). |
| **Musician** | Output | Receives visual feedback (note, cent deviation) to adjust the instrument. |
| **Musical instrument** | Input | Provides the acoustic signal (sound waves) as raw input for analysis. |

### 3.2 Technical Context

The technical context describes the app's connection to hardware and the Android operating system. It defines the technical interfaces the system must use to fulfill its function.

#### Technical Context Diagram

```text
+-----------------------------------------------------------------------+
|                        Android Operating System                       |
|                                                                       |
|   +-------------------+   +-------------------+   +---------------+   |
|   | Audio Manager     |   | OS Lifecycle &    |   | Permissions   |   |
|   | (Audio Focus)     |   | App State         |   | Manager       |   |
|   +-------------------+   +-------------------+   +---------------+   |
+-------------|-------------------------|---------------------|---------+
              |                         |                     |
              v                         v                     v
+-----------------------------------------------------------------------+
|                              Tuner App                                |
|                                                                       |
|  [ UI Layer ] <-----> [ Application Layer ] <-----> [ Audio Engine ]  |
|                                                                       |
+-------------|-------------------------|---------------------|---------+
              |                         |                     |
              v                         v                     v
+-----------------------------------------------------------------------+
|                          Device Hardware                              |
|   +-------------------+   +-------------------+   +-----------------+ |
|   | Display / Touch   |   | Local Storage     |   | Microphone      | |
|   | (Hardware)        |   | (Flash / RAM)     |   | (Hardware)      | |
|   +-------------------+   +-------------------+   +-----------------+ |
+-----------------------------------------------------------------------+
```

#### Technical Interfaces and Dependencies

| Interface / System | Direction | Protocol / API | Purpose |
|---|---|---|---|
| **Hardware microphone** | Input | Android `AudioRecord` API (or Oboe) | Capture of raw PCM audio data in real time. |
| **Display & touch hardware** | Input/Output | Android UI toolkit (Jetpack Compose / Views) | Rendering the UI, receiving touch events. |
| **Local storage** | Bidirectional | Android `DataStore` or `SharedPreferences` | Persisting the most recent settings (e.g., concert pitch A4 = 440 Hz or 442 Hz). |
| **Android Audio Manager** | Bidirectional | `AudioManager` API | **Audio focus** management. The app must request focus and react when, e.g., a call arrives or another app (such as Spotify) plays audio. |
| **Android Permission Manager** | Input | Android OS | Requesting and managing the `RECORD_AUDIO` runtime permission. |
| **OS Lifecycle Manager** | Input | Android `Lifecycle` API | Reacting to app states (e.g., pausing audio capture when the app goes to background to save battery). |

#### Important Technical Boundaries
- **No network:** There are no interfaces to REST APIs, WebSockets, or cloud databases.
- **No media file system access:** The app requires *no* access to the global file system or the user's media library, since no audio files are stored or loaded.
- **No external peripherals:** Version 1 provides no explicit support for MIDI controllers or external USB audio interfaces (built-in standard microphone only).

---

## 4. Solution Strategy

This chapter describes the fundamental solution approaches and architectural principles used to achieve the quality goals under the given constraints. The focus is on a clear separation of responsibilities to decouple complex audio processing from the user interface.

### 4.1 Fundamental Architectural Approaches

The app follows **Clean Architecture** principles combined with the **MVVM pattern (Model-View-ViewModel)**, the standard in the Android ecosystem. The system is divided into three main layers:

1. **Presentation Layer (UI)**
   - Responsible for visual representation (Jetpack Compose).
   - Stateless: the UI renders exclusively based on the state provided by the ViewModel.
   - Receives user interactions and forwards them as intents/events.

2. **Domain Layer (Business Logic)**
   - The heart of the app: rules for notes, tunings, cent calculation, and evaluation ("too sharp", "too flat", "in tune").
   - Fully platform-independent (pure Kotlin), which greatly simplifies unit testing.
   - Contains no Android-specific dependencies (no `android.*` imports).

3. **Data / Audio Layer (Infrastructure)**
   - Responsible for interacting with hardware (microphone via `AudioRecord` or `Oboe`).
   - Contains signal processing (DSP) and the pitch detection algorithm.
   - Provides abstract data streams to upper layers (e.g., as Kotlin `Flow<PitchResult>`).

### 4.2 Strategies for Achieving Quality Goals

#### Strategy for Low Latency and Smoothness
- **Asynchronous pipeline:** Audio capture and analysis run strictly on background threads (e.g., Kotlin coroutines with `Dispatchers.IO` or dedicated audio threads) so the UI thread (main thread) is never blocked.
- **Reactive data stream:** Pitch detection results are not polled synchronously but pushed as a continuous stream via **Kotlin StateFlow** to the UI. This enables smooth display updates (e.g., 30–60 FPS) without active polling by the UI.
- **UI optimization:** Use of **Jetpack Compose** with Canvas-based drawing for the needle/strobe visualization to minimize overdraw and maximize rendering performance.

#### Strategy for High Accuracy and Robustness
- **Encapsulation of pitch detection:** The pitch detection algorithm is hidden behind an interface (`PitchDetector`). This allows different algorithms (e.g., autocorrelation, YIN, FFT) to be tested and compared during development without changing calling logic.
- **Signal smoothing:** To avoid flickering with unstable signals, a smoothing component (e.g., median filter or hysteresis) is integrated into the pipeline before results are reported to the UI.

#### Strategy for Offline-First and Privacy
- **Local persistence:** All settings (e.g., reference frequency A4 = 442 Hz) are stored locally using **DataStore** (Protobuf or Preferences).
- **No network modules:** The architecture deliberately contains no networking modules (such as Retrofit/Ktor) in the core feature, ruling out accidental data leakage or dependency on an internet connection.

### 4.3 Structure and Patterns

#### Dependency Injection (DI)
To ensure maintainability and testability, **dependency injection** (e.g., Hilt or Dagger) is used. In test mode this allows replacing real audio hardware with a mock (`FakeAudioSource`) that feeds defined frequencies, enabling automated testing of domain logic.

#### Unidirectional Data Flow (UDF)
Data flow within the app is strictly unidirectional:
1. **Audio engine** generates `PitchResult` data.
2. **ViewModel** processes it into `TuningState` (note, cents, status).
3. **UI** renders the `TuningState`.
4. **User** interacts with the UI → event goes to ViewModel → ViewModel adjusts audio engine configuration.

### 4.4 Technology Stack (Recommendation)

| Area | Technology / Library | Rationale |
|---|---|---|
| **Language** | Kotlin | Standard, safe (null safety), coroutines. |
| **UI** | Jetpack Compose | Modern, declarative, performant for custom drawing (needle). |
| **Asynchrony** | Kotlin Coroutines & Flow | Ideal for reactive audio streams. |
| **Audio API** | `AudioRecord` (standard) or `Oboe` (C++ via JNI) | `Oboe` offers lower latency; `AudioRecord` is simpler to start with. For V1, `AudioRecord` with an optimized buffer size is often sufficient. |
| **DI** | Hilt | Official Google standard, well integrated. |
| **Persistence** | DataStore | Modern replacement for SharedPreferences. |

---

## 5. Building Block View

This chapter describes the static structure of the app. The architecture follows the layering model defined in Chapter 4.

### 5.1 Whitebox: Overall System (Level 1)

The overall system "Tuner App" is divided into five central building blocks reflecting the separation of UI, state management, business logic, audio processing, and persistence.

```text
+-----------------------------------------------------------------------+
|                        Android OS / Hardware                          |
+-----------------------------------------------------------------------+
        ^                                   |                   ^
        | User input                        | Audio stream      | Rendering
        v                                   v                   |
+-------+-------+                   +---------------+   +-------+-------+
| Presentation  |                   |  Audio Engine |   | Presentation  |
| (Input events)|                   |  (Capture &   |   | (Compose UI)  |
+-------+-------+                   |   Analysis)   |   +-------^-------+
        |                           +-------+-------+           |
        v                                   |                   |
+-------+-----------------------------------+-------------------+-------+
|                        ViewModel / App State                          |
+-------+---------------------------------------------+-----------------+
        |                                             |
        v                                             v
+-------------------+                       +-------------------+
|      Domain       |                       |     Settings      |
| (Tuning & Logic)  |                       |    Repository     |
|                   |                       |   (Persistence)   |
+-------------------+                       +-------------------+
```

#### Overview of Building Blocks (Level 1)

| Building block | Responsibility |
|---|---|
| **Presentation (UI)** | Displays tuning status (note, cents, needle) and accepts user input (e.g., changing the reference frequency). |
| **ViewModel / App State** | Holds the current UI state, orchestrates starting/stopping the audio engine, and maps domain results into UI data. |
| **Domain (Tuning & Logic)** | Pure Kotlin logic for computing the nearest note, cent deviation, and tuning status (sharp/flat/in tune). |
| **Audio Engine** | Captures audio frames from the microphone, performs DSP, and delivers detected frequencies (pitch). |
| **Settings Repository** | Saves and loads local user settings (e.g., A4 = 440 Hz) from DataStore. |

### 5.2 Detailing the Most Important Building Blocks (Level 2)

#### Building Block 1: Audio Engine

The audio engine is the technical heart of the app. It encapsulates the entire process from the raw hardware interface to the detected frequency.

**Internal view (whitebox):**

```text
+-------------------------------------------------------------------+
|                           Audio Engine                            |
|                                                                   |
|  +--------------+   +-------------+   +----------------------+    |
|  | AudioCapture |-->| AudioBuffer |-->| SignalPreprocessor   |    |
|  | (Hardware)   |   | (Ringbuffer)|   | (Filter, Windowing)  |    |
|  +--------------+   +-------------+   +----------+-----------+    |
|                                                  |                |
|                                                  v                |
|                                        +--------------------+     |
|                                        |   PitchDetector    |     |
|                                        | (Autocorr. / YIN)  |     |
|                                        +---------+----------+     |
|                                                  |                |
|                                                  v                |
|                                        +--------------------+     |
|                                        |   PitchSmoother    |     |
|                                        | (Median, Hysteresis)|    |
|                                        +---------+----------+     |
+--------------------------------------------------|----------------+
                                                   v
                       Flow<PitchResult(frequency, confidence)>
```

**Responsibilities of sub-components:**
1. **AudioCapture:** Configures the Android `AudioRecord` object. Queries the device's native sample rate and buffer size.
2. **AudioBuffer:** Manages the ring buffer to continuously receive audio data (e.g., short arrays) without dropouts.
3. **SignalPreprocessor:** Applies optional filters (e.g., a high-pass filter to remove low-frequency noise, or windowing functions such as a Hann window).
4. **PitchDetector:** Executes the actual frequency estimation algorithm (e.g., autocorrelation or YIN). Returns a raw frequency and a confidence value.
5. **PitchSmoother:** Smooths the raw data. A single outlier must not cause the needle to swing wildly. Uses, e.g., median filters or moving averages.

**Interfaces:**
- *Input:* Start/stop commands from the ViewModel; configuration (sample rate) from domain/hardware.
- *Output:* A reactive `Kotlin Flow` (or `Channel`) emitting `PitchResult` objects.

#### Building Block 2: Domain (Tuning & Logic)

The domain is entirely free of Android dependencies (`android.*` packages are forbidden here). This makes it extremely unit-testable.

**Contained concepts / classes:**
- `Note`: Represents a chromatic note (e.g., C, C#, D … B) and its octave.
- `TuningTarget`: Represents the target configuration (e.g., chromatic, reference A4 = 440 Hz).
- `CentCalculator`: Mathematical function computing the deviation in cents from a frequency (in Hz) and a target note.
  - *Formula:* `cents = 1200 · log2(f_actual / f_target)`
- `TuningEvaluator`: Evaluates the state. Is the deviation < X cents? → status = `IN_TUNE`. Negative? → `FLAT`. Positive? → `SHARP`.

**Interfaces:**
- *Input:* `PitchResult` (frequency in Hz) from the audio engine; `TuningTarget` from settings.
- *Output:* `TuningState` (object containing note, cents, status, and confidence).

#### Building Block 3: Presentation (UI)

The UI is built in a purely declarative, stateless manner.

**Contained elements:**
- `TunerScreen`: The main composable defining the layout.
- `TuningMeter` / `NeedleView`: A custom Canvas component drawing a pointer based on the cent value (−50 to +50).
- `NoteDisplay`: Large typography for the detected note (e.g., "A4").
- `SettingsDialog`: Overlay for adjusting the reference frequency.

**Interfaces:**
- *Input:* `TunerUiState` from the ViewModel.
- *Output:* `UserEvent` (e.g., `OnReferenceFrequencyChanged`) to the ViewModel.

---

## 6. Runtime View

This chapter describes the dynamic behavior of the system using concrete runtime scenarios, presented as sequence diagrams and numbered step sequences.

### 6.1 Scenario 1: App Start and Initialization

This scenario describes the path from opening the app to the first display, including permission checks and audio engine initialization.

```text
User        MainActivity     TunerViewModel    PermissionMgr    AudioEngine   SettingsRepo
 |               |                 |                 |               |             |
 |--launch app-->|                 |                 |               |             |
 |               |--onCreate()---->|                 |               |             |
 |               |                 |--checkPerms---->|               |             |
 |               |                 |<--GRANTED-------|               |             |
 |               |                 |                 |               |             |
 |               |                 |--loadSettings------------------------------>  |
 |               |                 |<--(A4 = 440 Hz)------------------------------ |
 |               |                 |                 |               |             |
 |               |                 |--requestAudioFocus----------->  |             |
 |               |                 |<--FOCUS_GRANTED---------------  |             |
 |               |                 |                 |               |             |
 |               |<--UiState:READY-|                 |               |             |
 |<--render UI---|                 |                 |               |             |
```

**Steps:**
1. The user taps the app icon.
2. `MainActivity` is created (`onCreate`).
3. `TunerViewModel` checks via `PermissionManager` whether `RECORD_AUDIO` has already been granted.
4. If not granted: an explanation dialog is shown, followed by the system permission request.
5. After granting, the ViewModel loads persisted settings (reference frequency) from `SettingsRepository`.
6. The ViewModel requests **audio focus** from the Android `AudioManager`.
7. The initial `UiState` (READY) is emitted to the Compose UI and rendered.

### 6.2 Scenario 2: The Tuning Process (Real-Time Audio Pipeline)

This is the **core scenario** of the app. It describes the continuous path of an audio signal from the microphone to the rendered needle. It runs dozens of times per second while tuning.

```text
Instrument  AudioEngine   Preprocessor  PitchDetector  Smoother   Domain    ViewModel   UI (Compose)
    |            |             |             |            |         |           |            |
    |--sound---->|             |             |            |         |           |            |
    |            |--frame----->|             |            |         |           |            |
    |            |             |--filtered-->|            |         |           |            |
    |            |             |             |--raw freq->|         |           |            |
    |            |             |             |            |--Pitch->|           |            |
    |            |             |             |            |         |--note/cents->|         |
    |            |             |             |            |         |<--TuningState-|         |
    |            |             |             |            |         |           |--StateFlow->|
    |            |             |             |            |         |           |            |--render()
```

**Steps:**
1. The instrument produces a sound wave digitized by the hardware microphone.
2. The audio frame (e.g., 2048 samples) is passed from the buffer to the `Preprocessor`.
3. The `Preprocessor` filters the signal (high-pass, noise reduction) and forwards it to the `PitchDetector`.
4. The `PitchDetector` estimates the raw frequency (e.g., 440.3 Hz) and returns a confidence value.
5. The `Smoother` smooths the value to avoid jumps (e.g., median filter over the last 5 frames).
6. The smoothed frequency is passed to the `Domain`.
7. The `Domain` computes the nearest note (e.g., A4) and the deviation in cents (e.g., +1.2 cents).
8. The `ViewModel` maps the result into an immutable `TuningState`.
9. The `TuningState` is emitted to the UI via `StateFlow`.
10. The UI renders the new needle position and note.

> **Important:** Steps 2–5 run on a dedicated **audio thread**. Steps 6–10 are dispatched to the main thread via Kotlin coroutines to trigger UI updates.

### 6.3 Scenario 3: Audio Interruption (Audio Focus Loss)

Android shares audio resources between apps. A classic example is an incoming phone call or another app playing audio.

```text
Android OS     AudioManager      TunerViewModel     AudioEngine      UI
    |               |                   |                |            |
    |--INCOMING CALL->|                 |                |            |
    |               |--FOCUS_LOSS_TRANS->|               |            |
    |               |                   |--stop()------->|            |
    |               |                   |<--STOPPED------|            |
    |               |                   |--State: PAUSED------------->|
    |               |                   |                |            |--show "Paused"
    |               |                   |                |            |
    |   ... call ends ...               |                |            |
    |               |--FOCUS_GAIN------>|                |            |
    |               |                   |--start()------>|            |
    |               |                   |<--RUNNING------|            |
    |               |                   |--State: ACTIVE------------->|
    |               |                   |                |            |--show live status
```

**Steps:**
1. The Android OS registers an audio interruption (e.g., incoming call).
2. `AudioManager` sends the `AUDIOFOCUS_LOSS_TRANSIENT` callback to `TunerViewModel`.
3. The ViewModel immediately stops the `AudioEngine`.
4. The UI state is set to `PAUSED`; the UI shows a notice.
5. After the interruption ends, `AudioManager` sends `AUDIOFOCUS_GAIN`.
6. The ViewModel restarts the `AudioEngine` automatically.
7. The UI returns to live tuning mode.

> **Architectural note:** This logic is mandatory for compliance with Android best practices for audio apps. Without it, the app would keep running in the background, drain battery, or interfere with other apps' audio.

### 6.4 Scenario 4: App in Background / Lifecycle

When the user minimizes the app (home button) or switches to another app, audio processing must stop.

```text
User          Activity          ViewModel          AudioEngine
 |               |                  |                   |
 |--home button->|                  |                   |
 |               |--onPause()------>|                   |
 |               |                  |--stop()---------->|
 |               |                  |<--STOPPED---------|
 |               |--onStop()------->|                   |
 |               |                  |--release()------->|
 |               |                  |                   |
 |   ... user returns ...           |                   |
 |               |--onStart()------>|                   |
 |               |                  |--init()---------->|
 |               |                  |<--READY-----------|
 |               |--onResume()----->|                   |
 |               |                  |--start()--------->|
 |               |                  |<--RUNNING---------|
```

**Steps:**
1. The user presses the home button.
2. The `Activity` goes through `onPause()` and `onStop()`.
3. The ViewModel stops audio capture and releases hardware resources (`release()`).
4. On return (`onStart()` / `onResume()`), the audio engine is re-initialized and started.

> **Important:** The microphone is an exclusive resource. If it is not released in the background, conflicts with other apps can occur and the battery is drained excessively.

### 6.5 Scenario 5: Changing the Reference Frequency

The user wants to change the tuning reference from A4 = 440 Hz to A4 = 442 Hz.

```text
User        UI (Settings)     ViewModel      SettingsRepo      Domain
 |               |                |               |              |
 |--open settings->|              |               |              |
 |               |--select 442 Hz->|              |              |
 |               |                |--save(442)--->|              |
 |               |                |<--OK----------|              |
 |               |                |--updateTarget--------------->|
 |               |                |               |              |--recompute
 |               |                |<--new cent values------------|
 |               |<--StateFlow----|               |              |
 |<--UI update---|                |               |              |
```

**Steps:**
1. The user opens the settings menu.
2. They select a new reference frequency (e.g., 442 Hz).
3. The ViewModel passes the value to `SettingsRepository`.
4. The repository persists the value (DataStore).
5. The ViewModel updates the `TuningTarget` in the domain.
6. All future frequency measurements are computed against the new reference (442 Hz).
7. The UI updates the cent deviation display immediately.

### 6.6 Summary of Runtime Characteristics

| Aspect | Description |
|---|---|
| **Concurrency** | Audio capture and DSP run on a background thread. UI updates are dispatched to the main thread. |
| **Reactivity** | Communication between audio engine and ViewModel uses Kotlin `Flow`. |
| **Fault tolerance** | On missing audio focus or permission problems, the app transitions into a defined `ERROR` state without crashing. |
| **Resource management** | The audio engine is explicitly stopped and restarted on every lifecycle transition to background/foreground. |

---

## 7. Deployment View

The deployment view describes how the software runs on hardware infrastructure and how it gets there. Because the tuner app is designed as a native, offline-capable Android app without a server backend, the runtime environment is limited entirely to the user's local device.

### 7.1 Infrastructure and Runtime Environment

The system requires no external infrastructure at runtime. The only "infrastructure" is the Android ecosystem and the physical device itself.

#### Deployment Diagram

```text
+-------------------------------------------------------------+
|                     Google Play Store                       |
|   (Distribution channel for updates and installation)       |
+-----------------------------+-------------------------------+
                              |
                        Download / Update
                              v
+-------------------------------------------------------------+
|              Android Device (Smartphone / Tablet)           |
|                                                             |
|  +-------------------------------------------------------+  |
|  |               Android Operating System                |  |
|  |  (Lifecycle management, audio focus, permissions)     |  |
|  +-------------------------------------------------------+  |
|                             |                               |
|                             v                               |
|  +-------------------------------------------------------+  |
|  |                  Tuner App (APK / AAB)                |  |
|  |                                                       |  |
|  |  [ UI Layer ]      [ ViewModel ]      [ Domain ]      |  |
|  |       |                  |                 |          |  |
|  |       v                  v                 v          |  |
|  |  [ Local RAM ]     [ Coroutines ]    [ DataStore ]    |  |
|  |                                                       |  |
|  |                   [ Audio Engine ]                    |  |
|  +-------------------------------------------------------+  |
|                             |                               |
|       +---------------------+---------------------+         |
|       v                     v                     v         |
|  +----------+         +-----------+         +-----------+   |
|  | Display  |         |  CPU /    |         | Microphone|   |
|  | & Touch  |         |  DSP      |         | (Sensor)  |   |
|  +----------+         +-----------+         +-----------+   |
+-------------------------------------------------------------+
```

### 7.2 Mapping Software to Hardware

| Software building block | Required hardware resource | Purpose / requirement |
|---|---|---|
| **Audio Engine** | Microphone | Capturing analog sound waves as digital PCM data. |
| **Audio Engine (DSP)** | CPU (possibly DSP core) | Real-time pitch detection computation (e.g., autocorrelation). Requires short computation times to keep latency low. |
| **Audio Buffer** | RAM | Temporary storage of audio frames (e.g., ring buffer of a few kilobytes). |
| **UI (Jetpack Compose)** | GPU & display | Smooth rendering of needle/strobe animation (Canvas drawing) at high frame rate (60 Hz). |
| **Settings / Domain** | Flash storage (internal) | Persistent, secure storage of configuration (A4 reference) via DataStore. |
| **Coroutines / threads** | CPU cores | Load distribution: audio thread on one core, UI thread on another, to avoid blocking (ANRs). |

### 7.3 Deployment Pipeline (CI/CD)

Even without a backend, the app must be built and delivered automatically. The continuous delivery process is:

1. **Source code:** Developers push code to the Git repository (e.g., GitHub or GitLab).
2. **CI server (e.g., GitHub Actions):**
   - Runs automated unit tests (domain logic) and instrumented tests (UI/audio mocks).
   - Runs static code analysis (e.g., Detekt, Lint).
3. **Build & signing:**
   - Gradle builds the Android App Bundle (`.aab`).
   - The artifact is signed with the official release key.
4. **Distribution:**
   - The signed bundle is uploaded automatically to the **Google Play Console** via the Google Play Developer API.
   - First to the internal test track, then to production (percentage-based rollout to catch errors early).
5. **Device:** The Google Play Store on the device downloads and installs the update in the background.

### 7.4 Rationale for the Architectural Decision (No Backend)

Deliberately omitting a backend in version 1 has major effects on the deployment view and yields these benefits:
- **No server costs:** No ongoing costs for cloud hosting, databases, or load balancers.
- **No downtime:** The app does not depend on external server availability. A server outage does not affect users.
- **Maximum privacy:** Since no data leaves the device, there is no need for complex server security, TLS certificate management, or GDPR-compliant server logs.

---

## 8. Cross-Cutting Concepts

Cross-cutting concepts are principles and rules that affect multiple or all building blocks of the architecture. For a native Android audio app focused on real-time processing and UX, the following concepts are essential.

### 8.1 Audio Signal Processing (DSP) and Pitch Detection

The heart of the app is converting analog sound waves into digital notes. This requires specific mathematical and signal-processing concepts.

- **Sampling and buffering:** The microphone delivers continuous PCM (Pulse Code Modulation) data. A ring buffer passes audio data to the algorithm in fixed blocks (frames, e.g., 2048 or 4096 samples) without dropouts.
- **Windowing:** Before frequency analysis, a window function (e.g., Hann or Hamming window) is applied to each audio frame. This prevents spectral leakage at the edges of audio blocks.
- **Algorithm choice:** For monophonic instruments (such as guitar strings or voice), time-domain algorithms such as **autocorrelation** or the **YIN algorithm** are better suited than pure FFT (Fast Fourier Transform) approaches, since they provide higher resolution at low frequencies.
- **Smoothing & tracking:** Raw pitch detection data often jitters. A moving median filter or hysteresis logic keeps the UI needle steady when the tone is stable, while still reacting quickly when the string is plucked again.

### 8.2 Concurrency and Threading

Audio processing is computationally intensive and time-critical. The UI thread must never be blocked, as this leads to "Application Not Responding" (ANR) errors and stuttering animations.

- **Dedicated audio thread:** The `AudioRecord` loop and the pitch detector run on their own background thread with high priority (`Thread.MAX_PRIORITY`) to minimize OS interruptions.
- **Kotlin coroutines & Flow:** Communication between the audio thread and the ViewModel (main thread) is reactive via **Kotlin Flows**.
- **Dispatchers:** Computationally intensive domain logic (e.g., complex cent calculations) is offloaded to `Dispatchers.Default` when needed, while UI updates render strictly on `Dispatchers.Main`.

### 8.3 Energy Efficiency and Resource Management

A tuner is often used for extended periods (e.g., during practice). High battery consumption would be a deal-breaker.

- **Lifecycle binding:** The audio engine is strictly bound to the app's `Lifecycle` (or the UI component). As soon as the app goes to background (`onStop`), the microphone is released immediately at hardware level (`AudioRecord.release()`).
- **Optional keep-screen-on:** By default the app does not force the display to stay on. Users can enable "Keep screen on" in the settings, which applies `FLAG_KEEP_SCREEN_ON` while the tuner screen is visible. No `WakeLock` is requested and the flag is cleared when the setting is disabled or the activity is not in the foreground.
- **Adaptive frame rate:** When the signal is quiet or no pitch is detected (silence), the UI update rate can be reduced to save CPU cycles.

### 8.4 Error Handling and UX Feedback

Because the app depends heavily on the physical environment, it must handle error states gracefully and understandably.

- **Permission management:** If `RECORD_AUDIO` is denied, the app does not crash. It transitions into a defined `PermissionDeniedState` and shows a clear call to action (e.g., "Please allow microphone access in settings").
- **Audio focus loss:** On interruptions (calls, other media apps), the app pauses silently and without an error message, since this is expected system behavior (see Chapter 6.3).
- **Signal quality (confidence):** When the algorithm is uncertain (e.g., strong background noise or polyphonic signals), the UI indicates this (e.g., by graying out the needle or showing a "Listening…" indicator) instead of displaying incorrect notes.

### 8.5 Test Strategy

Testing an audio app is challenging because a CI/CD server has no real microphone. The strategy has three tiers:

1. **Unit tests (domain & mathematics)**
   - *What:* Conversion of frequencies to notes and cent values.
   - *How:* Pure JVM tests with predefined inputs (e.g., `assertThat(calculateCents(440.0, 442.0)).isEqualTo(-7.8)`).

2. **Integration tests (audio pipeline with fake data)**
   - *What:* Pitch detection logic.
   - *How:* A `FakeAudioSource` generates synthetic sine waves (e.g., exactly 440 Hz) in code and feeds the algorithm. This allows automated verification that 440 Hz is actually recognized as "A4".

3. **Instrumented / UI tests**
   - *What:* The Compose UI and lifecycle.
   - *How:* Android emulator tests (e.g., with Maestro or Espresso) verifying that the UI reacts correctly to state changes and that the app pauses correctly in the background.

### 8.6 UI and State Management (Unidirectional Data Flow)

For a fluid, predictable user interface, the **Unidirectional Data Flow (UDF)** pattern is used.

- **State:** The entire app state (current note, cents, status, settings) is held in a single immutable data object (`TunerUiState`).
- **Events:** User input (e.g., "start tuning", "change A4 to 442 Hz") is sent as events to the ViewModel.
- **Rendering:** The UI (Jetpack Compose) is a pure function of state (`@Composable fun TunerScreen(state: TunerUiState)`). It knows nothing about audio or threads; it simply draws what the state prescribes.
- **Dark mode & accessibility:** UI components use Material Design 3 theming by default, automatically supporting dark/light mode. Important text has sufficient contrast and supports dynamic font sizes (sp).

---

## 9. Architecture Decisions

This chapter documents the most important architectural and technological decisions, in the style of ADRs (Architecture Decision Records), to make context, alternatives, and consequences traceable.

### ADR-001: Platform Strategy (Native Android vs. Cross-Platform)

**Status:** Accepted
**Context:** The app must perform highly precise real-time audio analysis. Latency is a critical factor for the user experience when tuning an instrument.
**Options:**
1. Native development (Kotlin)
2. Cross-platform (e.g., Flutter)
3. Cross-platform (e.g., React Native)

**Decision:** We develop the app **natively for Android** using Kotlin.
**Rationale:** Audio processing with extremely low latency requires direct access to hardware APIs. Cross-platform frameworks often need bridges or special plugins for audio, complicating debugging and introducing unpredictable latency (jitter). Since version 1 targets Android only, native development offers the best performance and control.
**Consequences:**
- Positive: Maximum control over the audio thread, best performance, full use of modern Android features.
- Negative: A later port to iOS requires complete re-development (e.g., in Swift).

### ADR-002: UI Framework (Jetpack Compose vs. XML Views)

**Status:** Accepted
**Context:** The UI must process high-frequency state changes (e.g., the tuning needle moving 30–60 times per second).
**Options:**
1. Classic Android View system (XML)
2. Jetpack Compose (declarative)

**Decision:** We use **Jetpack Compose**.
**Rationale:** Compose is purpose-built for state-driven UIs. Combined with Kotlin `StateFlow`, the needle animation can be realized smoothly without the overhead of the classic view invalidation process (`invalidate()`). Compose's `Canvas` API also enables performant drawing of custom shapes (such as a strobe view or needle).
**Consequences:**
- Positive: Significantly less boilerplate, simple animations, perfect integration with unidirectional data flow (UDF).
- Negative: Requires a shift from imperative to declarative programming.

### ADR-003: Audio API (`AudioRecord` vs. Oboe / NDK)

**Status:** Accepted
**Context:** There are different abstraction levels for reading audio data from the microphone on Android.
**Options:**
1. Native Java/Kotlin `android.media.AudioRecord`
2. `Oboe` (Google's C++ library, integrated via JNI)

**Decision:** We start with **`AudioRecord`** in version 1 and encapsulate access behind a Kotlin interface (`AudioSource`).
**Rationale:** `AudioRecord` is fast enough for most modern Android devices and can be developed and debugged purely in Kotlin without a C++/NDK toolchain. This saves substantial development time in V1. Encapsulation behind an interface (`interface AudioSource`) keeps the option open to switch to `Oboe` in version 2 if tests on older low-end devices show the Java API introduces too much latency.
**Consequences:**
- Positive: Faster start, simple debugging, no NDK dependencies.
- Negative: On very old or poorly optimized Android skins, latency may be slightly higher than with Oboe.

### ADR-004: Pitch Detection Algorithm (FFT vs. Time Domain)

**Status:** Accepted
**Context:** To determine the frequency of a note, the algorithm must extract the fundamental frequency from raw samples.
**Options:**
1. Frequency domain: Fast Fourier Transform (FFT)
2. Time domain: autocorrelation or the YIN algorithm

**Decision:** We use a time-domain algorithm, preferably a variant of **YIN** or **autocorrelation**.
**Rationale:** FFT-based approaches require very large buffer/window sizes to resolve low frequencies precisely (e.g., the low E string of a bass at ~41 Hz). Large buffers, however, mean high latency. Time-based algorithms such as YIN deliver excellent results for monophonic signals even with smaller buffer sizes.
**Consequences:**
- Positive: Very good detection of low notes combined with low latency.
- Negative: Higher CPU overhead per frame than a simple FFT, but easily compensated by the smoother and modern smartphone CPUs.

### ADR-005: Persistence (DataStore vs. Room Database)

**Status:** Accepted
**Context:** The app must permanently store a few settings (e.g., reference frequency A4 = 442 Hz, dark/light mode, possibly transposition).
**Options:**
1. SQLite / Room database
2. SharedPreferences / DataStore

**Decision:** We use **Jetpack DataStore (Preferences)**.
**Rationale:** The data to be stored consists of simple key-value pairs. A full relational database such as Room would be massive over-engineering and would unnecessarily inflate app size and complexity. `SharedPreferences` is deprecated, so `DataStore` is Google's modern, asynchronous (coroutine-based) standard.
**Consequences:**
- Positive: Minimal code, asynchronous read/write access, no DB migrations required.
- Negative: If complex data structures (e.g., hundreds of custom tunings) must be stored in the future, migration to Room or Proto DataStore is required.

### ADR-006: Architectural Pattern (MVVM + Clean Architecture)

**Status:** Accepted
**Context:** How do we structure the code to ensure testability and maintainability?
**Decision:** We use **MVVM (Model-View-ViewModel)** for the UI layer and **Clean Architecture** principles (separation into presentation, domain, data).
**Rationale:** MVVM is Google's recommended standard for Android with Jetpack Compose. Separating the domain (pure Kotlin, no Android imports) allows the entire mathematics (cent calculation, note mapping) to be tested on the JVM in milliseconds without an emulator.
**Consequences:**
- Positive: Excellent testability, clear responsibilities, easy onboarding for new Android developers.
- Negative: Initially requires more classes and interfaces (boilerplate) than a quick "everything in one Activity" script.

---

## 10. Quality Requirements

This chapter makes the quality goals from Chapter 1 measurable and verifiable, using a **quality tree** for overview and concrete **quality scenarios** that serve as blueprints for tests (unit tests, UI tests, manual tests).

### 10.1 Quality Tree

```text
Quality goals of the tuner app
├── 1. Functionality & correctness
│   ├── 1.1 Precise frequency detection (pitch detection)
│   └── 1.2 Correct mathematical mapping (note & cents)
├── 2. Performance & efficiency
│   ├── 2.1 Low audio latency (real-time feedback)
│   └── 2.2 Energy efficiency (battery preservation)
├── 3. Reliability & robustness
│   ├── 3.1 Stability under background noise
│   └── 3.2 Correct lifecycle & audio focus management
├── 4. Usability
│   └── 4.1 Intuitive readability of the tuning visualization
└── 5. Privacy & security
    └── 5.1 Strictly local data processing (privacy)
```

### 10.2 Quality Scenarios

#### Scenario 1: Detection Accuracy with an Ideal Signal
- **Trigger:** A musician plays a stable, monophonic concert pitch A4 (exactly 440.00 Hz) in a quiet environment about 30 cm from the device.
- **Condition:** The microphone is unobstructed; the signal is clear and loud enough (good signal-to-noise ratio).
- **Response:** The app detects the tone and displays the note "A4".
- **Measure / acceptance criteria:**
  - The displayed note is correct ("A4").
  - The cent deviation settles within **±2 cents**.
  - The visual needle is steady and does not flicker wildly.

#### Scenario 2: Audio Latency and Response Time
- **Trigger:** A string is newly plucked (transient impulse).
- **Condition:** The device is under normal load (no other heavyweight apps in the foreground).
- **Response:** The visual display (needle/note) adapts to the new tone.
- **Measure / acceptance criteria:**
  - The visual update occurs within **at most 150 ms** after the physical pluck.
  - The UI animation (needle movement) runs smoothly (at least 30 fps) without stuttering.

#### Scenario 3: Robustness with Background Noise (Signal-to-Noise Ratio)
- **Trigger:** A note is played while moderate ambient noise is present (e.g., quiet conversation, street noise, ~50–60 dB).
- **Condition:** The target signal (instrument) is clearly louder than the background noise.
- **Response:** The app filters the noise and focuses on the instrument's fundamental frequency.
- **Measure / acceptance criteria:**
  - The app does not incorrectly jump to frequencies from background noise.
  - If the signal becomes too weak, the app shows a "signal too weak / searching…" state instead of displaying incorrect notes.

#### Scenario 4: Audio Focus Interruption (Phone Call)
- **Trigger:** During active tuning, a phone call or VoIP call (e.g., WhatsApp) arrives on the device.
- **Condition:** The Android system withdraws audio focus from the app (`AUDIOFOCUS_LOSS_TRANSIENT`).
- **Response:** The app reacts immediately to the system callback.
- **Measure / acceptance criteria:**
  - Audio capture stops **within milliseconds**.
  - The hardware microphone is released so the phone app can use it.
  - The UI switches to a "Paused" state.
  - After the call ends (`AUDIOFOCUS_GAIN`), the app automatically resumes tuning mode.

#### Scenario 5: Energy Efficiency During Continuous Use
- **Trigger:** A musician uses the app continuously in the foreground for a 60-minute practice session.
- **Condition:** The display is active; the audio engine runs continuously.
- **Response:** The app processes audio efficiently and uses CPU resources only as needed.
- **Measure / acceptance criteria:**
  - App battery consumption is **at most 10–15 % per hour** on an average modern smartphone.
  - The device does not heat up noticeably from app usage (no thermal CPU throttling).

#### Scenario 6: Privacy (Offline-First)
- **Trigger:** The app is launched and used in airplane mode (no network connection at all).
- **Condition:** Wi-Fi and mobile data are disabled.
- **Response:** The app starts normally and performs its core functionality (tuning).
- **Measure / acceptance criteria:**
  - The app causes **0 bytes** of network traffic (Wi-Fi/cellular).
  - A network sniffer confirms that no silent telemetry or audio data is sent.

#### Scenario 7: Usability of the Visualization
- **Trigger:** A beginner wants to tune their guitar.
- **Condition:** The room is normally lit.
- **Response:** The app displays tuning status visually.
- **Measure / acceptance criteria:**
  - The user can determine **within 2 seconds** whether the note is "too sharp", "too flat", or "in tune", without reading the exact cent value (e.g., via color coding: red = out of tune, green = in tune).
  - The note's font size is legible from about 60 cm away (typical distance from guitar to floor/stand).

---

## 11. Risks and Technical Debt

This chapter documents known technical and domain risks as well as deliberate compromises (technical debt) accepted to bring version 1 to market quickly and with focus.

### 11.1 Risks

Risks are external factors or technical hurdles that could jeopardize the app's success or lead to unforeseen effort.

| Risk | Impact | Likelihood | Mitigation / strategy |
|---|---|---|---|
| **Android hardware fragmentation (audio)** | On certain devices (e.g., older or very cheap models) the app has noticeable latency or the microphone cannot be initialized. | High | Fallback mechanisms for buffer size. Testing on the top 10 Android devices in the target market. Migration to `Oboe` (NDK) in V2 if `AudioRecord` fails on some OEM skins. |
| **Detection of low frequencies (e.g., bass)** | The low E string of a bass (~41 Hz) physically requires large audio buffers (windowing), which conflicts with the targeted low latency. | Medium | Algorithm heuristics for subharmonics. In V1, possibly limit the officially supported frequency range in the store notes to avoid poor reviews. |
| **Polyphonic signals (chords)** | Users strum full chords instead of playing single notes. The algorithm jumps erratically between the frequencies of the different strings. | High | Strict checking of the confidence value (confidence threshold). The UI must clearly communicate for polyphonic signals (which the algorithm classifies as "noise" or "uncertain") that only single notes are recognized. |
| **Permission revocation at runtime** | The user revokes the app's microphone permission in Android settings while the app runs in the background. | Medium | Observe permission state. On loss of permission, gracefully transition to an error state and show a clear UI for re-granting on next open. |
| **Thermal throttling** | During long usage (e.g., 2 hours of practice) the phone throttles the CPU, causing audio dropouts. | Low | Keep the audio thread as resource-efficient as possible. No unnecessary background logging or UI recomputation when the cent value has not changed. |

### 11.2 Technical Debt

Technical debt consists of deliberate architectural or functional shortcuts accepted to accelerate time-to-market, which must be "repaid" (refactored) in later versions.

#### Debt 1: Simple Pitch Detection Algorithm (Autocorrelation Instead of YIN/pYIN)
- **What we do:** We start with classic autocorrelation, as it is simpler to implement in pure Kotlin.
- **Why:** Faster development; no complex C++/NDK setup required.
- **The debt:** Autocorrelation is prone to "octave errors" (the algorithm mistakenly detects double or half the frequency, e.g., A3 instead of A4) with instruments rich in overtones (e.g., ukulele or distorted guitars).
- **Repayment plan:** In version 2 the algorithm must be replaced with the more robust (but more computationally intensive) YIN algorithm or a hybrid solution.

> **Note:** This debt overlaps with ADR-004, which lists YIN or autocorrelation as accepted. Before implementation, ADR-004 should be sharpened to state explicitly which algorithm ships in V1 (see "Open points" below).

#### Debt 2: Key-Value Persistence Instead of a Database
- **What we do:** Settings are stored via `DataStore Preferences` (key-value).
- **Why:** A database is overkill for storing "A4 = 440 Hz" and "dark mode".
- **The debt:** As soon as we introduce features such as "save custom tunings" or "tuning accuracy history", the preferences system is insufficient.
- **Repayment plan:** Migration to `Proto DataStore` or a local `Room` SQLite database as soon as complex, structured user data arises.

#### Debt 3: No Onboarding / Tutorial for Beginners
- **What we do:** The app starts directly in chromatic tuning mode without explanation.
- **Why:** Keeps the app extremely lean and avoids annoying pop-ups for professionals.
- **The debt:** Absolute beginners may not know what "chromatic" means or that they should pluck only *one* string at a time. This can cause confusion and support requests.
- **Repayment plan:** An optional, non-intrusive onboarding overlay or tooltips shown on first launch or upon repeated "misuse" (e.g., chord playing).

#### Debt 4: No Support for External Audio Interfaces (USB/Bluetooth)
- **What we do:** The app uses only the phone's built-in microphone.
- **Why:** Android USB audio routing and Bluetooth latency are extremely complex and manufacturer-dependent.
- **The debt:** Studio musicians or users with high-quality external sound cards cannot use the app with their premium equipment.
- **Repayment plan:** Evaluation of Android USB Host APIs for audio interfaces in a later "Pro" version of the app.

### 11.3 Open Points

| # | Open point | Owner | Priority |
|---|---|---|---|
| 1 | Resolve the overlap between ADR-004 (YIN/autocorrelation) and Technical Debt 1: define the concrete V1 algorithm. | Development | High |
| 2 | Fix the concrete minimum Android version (API level). | Product / Development | Medium |
| 3 | Define the officially supported frequency range for V1 (bass support yes/no). | Product | Medium |
| 4 | Confirm whether an adjustable A4 reference frequency is in V1 scope or a later feature. | Product | Medium |
| 5 | Select the concrete test device matrix for fragmentation testing. | QA | Medium |

---

## 12. Glossary

This glossary defines the key terms used in this architecture documentation and in the context of the tuner app. Terms are sorted alphabetically.

| Term | Meaning in the context of the app |
|---|---|
| **A4 / concert pitch** | The international reference pitch for tuning instruments. Standard: 440 Hz. Adjustable in the app (e.g., to 442 Hz). |
| **AAB (Android App Bundle)** | The modern publishing format for Android apps on Google Play. Contains all code and resources; the store splits it into optimized APKs per device. |
| **ANR (Application Not Responding)** | An Android error state occurring when the main thread (UI thread) is blocked for more than 5 seconds. Must be avoided through asynchronous audio processing. |
| **Audio focus** | An Android mechanism governing which app may currently output or capture audio. Prevents multiple apps from playing or recording audio simultaneously. |
| **AudioRecord** | The native Android Java/Kotlin API for direct access to the hardware microphone. |
| **Autocorrelation** | A mathematical pitch detection method comparing an audio signal with a time-shifted version of itself to find periodicity (and thus frequency). |
| **Buffer / ring buffer** | A memory area in RAM that temporarily stores audio data between microphone and algorithm. As a ring buffer, it automatically overwrites old data with new. |
| **Cent** | The unit of pitch deviation. One semitone equals 100 cents. A value of +5 cents means the note is 5 hundredths of a semitone too sharp. |
| **Chromatic** | A tuning or detection covering all 12 semitones of Western music theory (C, C#, D, D#, E, F, F#, G, G#, A, A#, B), as opposed to diatonic scales. |
| **Clean Architecture** | An architectural principle dividing the application into layers (presentation, domain, data) where inner layers must not depend on outer layers. |
| **Confidence** | A value between 0 and 1 indicating how certain the pitch detection algorithm is about the detected frequency. |
| **DataStore** | The modern Android library for asynchronous storage of key-value pairs or typed objects (Protobuf). Replacement for SharedPreferences. |
| **DSP (Digital Signal Processing)** | Digital signal processing: mathematical manipulation of audio signals (e.g., filtering, windowing, frequency analysis). |
| **FFT (Fast Fourier Transform)** | An algorithm decomposing a time-based audio signal into its frequency components. Often less precise than time-domain methods for low notes. |
| **Frame** | A single block of audio samples (e.g., 2048 samples) passed as a unit to the pitch detection algorithm. |
| **Fundamental frequency** | The lowest frequency of a complex sound. It determines the perceived pitch of an instrument. |
| **Hardware fragmentation** | The fact that Android runs on thousands of different devices with differing hardware (microphones, CPUs, drivers), leading to inconsistent behavior. |
| **Harmonics / overtones** | Multiples of the fundamental frequency that naturally resonate in every instrument sound and determine timbre. |
| **Hysteresis** | A smoothing principle where a state change only occurs once a threshold is clearly exceeded. Prevents the display from jittering around a boundary. |
| **Jetpack Compose** | Google's modern, declarative UI toolkit for Android. Replaces the classic XML-based View system. |
| **Latency** | The time delay between playing a note and displaying the result on screen. |
| **Monophonic** | Single-voiced. A signal consisting of only one note (e.g., a single plucked string). |
| **MVVM (Model-View-ViewModel)** | An architectural pattern separating the View (UI) from the Model (data) via a ViewModel. Standard for modern Android apps. |
| **Needle view** | The classic visual representation of a tuner in the form of a needle or pointer deflecting left (too flat) or right (too sharp) according to cent deviation. |
| **Oboe** | A Google C++ library for high-performance audio processing on Android. Integrated via JNI; offers lower latency than AudioRecord. |
| **Octave error** | A pitch detection fault where the algorithm reports double or half the actual frequency (e.g., A3 instead of A4), typically caused by strong overtones. |
| **Offline-first** | A design principle where the app is fully functional without an internet connection. All data and logic reside locally on the device. |
| **PCM (Pulse Code Modulation)** | The uncompressed digital representation of an analog audio signal as a sequence of sample values. |
| **Pitch detection** | The process of detecting pitch: converting raw audio data into a frequency value in hertz. |
| **Pitch smoothing** | Smoothing detected frequency values over time to prevent display flickering from minor fluctuations. |
| **Polyphonic** | Multi-voiced. A signal consisting of several simultaneously played notes (e.g., a chord). |
| **Sample rate** | The sampling rate of the audio signal, measured in hertz (e.g., 44,100 Hz = 44,100 measurements per second). |
| **Thermal throttling** | Automatic reduction of CPU performance by the operating system when the device overheats. Can cause audio dropouts. |
| **UDF (Unidirectional Data Flow)** | A principle where data flows in only one direction: state → UI. User actions flow back as events to the state. |
| **Windowing** | A mathematical function (e.g., Hann window) applied to an audio frame to taper the signal edges smoothly to zero and avoid artifacts. |
| **YIN algorithm** | An improved time-domain pitch detection algorithm that is more robust against overtones than simple autocorrelation. |

---

*End of document — Version 0.1*

---

## Notes on the merge

Two things I adjusted or flagged rather than silently translating:

1. **Diagrams redrawn.** The business context diagram (Chapter 3) and the audio engine whitebox (Chapter 5) were structurally broken in the earlier drafts — arrows pointed in illogical directions and box borders did not close. Both are now logically consistent and render cleanly in monospace.

2. **One genuine contradiction flagged.** ADR-004 accepts "YIN or autocorrelation," while Technical Debt 1 states you are deliberately shipping autocorrelation *instead of* YIN. I kept both faithfully but added a cross-reference note and a new **Section 11.3 Open Points** table so the inconsistency is tracked rather than buried. You should decide which algorithm actually ships in V1 and then sharpen ADR-004 accordingly.

A few smaller consistency points worth checking before you call this v1.0: Chapter 1 lists ±1–3 cents as the target while Scenario 1 specifies ±2 cents (fine, but worth aligning), and the adjustable A4 reference appears throughout as a given even though your original brief said "tuning only" — I logged that as open point #4.

Want me to also produce this as a downloadable `.md` file, or add a proper arc42 title页 with revision history and a document-control table?